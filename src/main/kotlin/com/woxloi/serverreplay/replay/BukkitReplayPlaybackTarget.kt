package com.woxloi.serverreplay.replay

import com.woxloi.serverreplay.core.ConsoleMessages
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin
import java.util.UUID

/**
 * リプレイ専用ワールドへブロック変更を適用する Bukkit adapter。
 *
 * Multiverse-Core の型には依存せず、Bukkit の公開 API だけを使う。
 * メインスレッドでの呼び出しを前提とし、NMS やサーバー内部へアクセスしない。
 */
class BukkitReplayPlaybackTarget(
    private val plugin: JavaPlugin,
) : ReplayPlaybackTarget {

    override fun apply(world: ReplayWorldId, changes: List<ReplayBlockChange>): ReplayPlaybackResult {
        if (!isPrimaryThread()) {
            return ReplayPlaybackResult.Failure(ConsoleMessages.replayPlaybackWrongThread())
        }

        val targetWorld = findWorld(world)
            ?: return ReplayPlaybackResult.Failure(
                ConsoleMessages.replayPlaybackWorldMissing(world.worldName),
            )

        val resolved = ArrayList<Pair<ReplayBlockChange, Material>>(changes.size)
        for (change in changes) {
            val position = change.position
            if (!isWithinHorizontalBounds(position) || !isWithinWorldBounds(targetWorld, position)) {
                return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replayPlaybackCoordinateInvalid(
                        position.x,
                        position.y,
                        position.z,
                    ),
                )
            }

            val material = if (change.blockType == null) {
                Material.AIR
            } else {
                resolveExact(change.blockType)
                    ?: return ReplayPlaybackResult.Failure(
                        ConsoleMessages.replayPlaybackMaterialInvalid(change.blockType),
                    )
            }
            if (change.blockType != null && !material.isBlock) {
                return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replayPlaybackMaterialNotBlock(change.blockType),
                )
            }
            resolved += change to material
        }

        val written = ArrayList<PendingWrite>(resolved.size)
        for ((change, material) in resolved) {
            try {
                val position = change.position
                val block = targetWorld.getBlockAt(position.x, position.y, position.z)
                written += PendingWrite(block, block.type)
                block.setType(material, false)
            } catch (_: RuntimeException) {
                rollback(written)
                return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replayPlaybackWriteFailed(world.worldName),
                )
            } catch (_: LinkageError) {
                rollback(written)
                return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replayPlaybackWriteFailed(world.worldName),
                )
            }
        }
        return ReplayPlaybackResult.Success(resolved.size)
    }

    override fun applyPlayers(
        world: ReplayWorldId,
        poses: List<ReplayPlayerPose>,
    ): ReplayPlaybackResult {
        if (!isPrimaryThread()) {
            return ReplayPlaybackResult.Failure(ConsoleMessages.replayPlayerPlaybackWrongThread())
        }

        val targetWorld = findWorld(world)
            ?: return ReplayPlaybackResult.Failure(
                ConsoleMessages.replayPlaybackWorldMissing(world.worldName),
            )

        for (pose in poses) {
            if (!ReplayPlayerPlaybackPlanner.isValidUuid(pose.uuid)) {
                return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replayPlayerPoseUuidInvalid(pose.name),
                )
            }
            if (!ReplayPlayerPlaybackPlanner.isFinite(pose.x) ||
                !ReplayPlayerPlaybackPlanner.isFinite(pose.y) ||
                !ReplayPlayerPlaybackPlanner.isFinite(pose.z) ||
                !ReplayPlayerPlaybackPlanner.isFinite(pose.yaw) ||
                !ReplayPlayerPlaybackPlanner.isFinite(pose.pitch)
            ) {
                return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replayPlayerPoseValueInvalid(pose.name),
                )
            }
            if (!isWithinHorizontalBounds(pose.x, pose.z) ||
                !isWithinWorldBounds(targetWorld, pose.y)
            ) {
                return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replayPlayerPoseCoordinateInvalid(pose.name),
                )
            }
            if (pose.pitch < ReplayPlayerPlaybackPlanner.MIN_PITCH ||
                pose.pitch > ReplayPlayerPlaybackPlanner.MAX_PITCH
            ) {
                return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replayPlayerPosePitchInvalid(pose.name),
                )
            }
        }

        val moved = ArrayList<PendingTeleport>(poses.size)
        for (pose in poses) {
            val player = findParticipant(UUID.fromString(pose.uuid))
                ?.takeIf { it.world.name == targetWorld.name }
                ?: continue

            val previous = try {
                player.location.clone()
            } catch (_: RuntimeException) {
                rollbackTeleports(moved)
                return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replayPlayerPlaybackTeleportFailed(world.worldName),
                )
            } catch (_: LinkageError) {
                rollbackTeleports(moved)
                return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replayPlayerPlaybackTeleportFailed(world.worldName),
                )
            }
            moved += PendingTeleport(player, previous)

            val location = Location(
                targetWorld,
                pose.x,
                pose.y,
                pose.z,
                pose.yaw,
                pose.pitch,
            )
            val succeeded = try {
                player.teleport(location)
            } catch (_: RuntimeException) {
                false
            } catch (_: LinkageError) {
                false
            }
            if (!succeeded) {
                rollbackTeleports(moved)
                return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replayPlayerPlaybackTeleportFailed(world.worldName),
                )
            }
        }
        return ReplayPlaybackResult.Success(moved.size)
    }

    /** ブロックを元に戻さない。専用ワールドの削除が最終的な片付けである。 */
    override fun reset(world: ReplayWorldId): ReplayPlaybackResult = ReplayPlaybackResult.Success(0)

    private fun findWorld(world: ReplayWorldId): World? = try {
        plugin.server.getWorld(world.worldName)
            ?.takeIf { it.name == world.worldName }
    } catch (_: RuntimeException) {
        null
    } catch (_: LinkageError) {
        null
    }

    private fun findParticipant(uuid: UUID): Player? = try {
        plugin.server.getPlayer(uuid)
    } catch (_: RuntimeException) {
        null
    } catch (_: LinkageError) {
        null
    }

    private fun rollbackTeleports(moves: List<PendingTeleport>) {
        for (move in moves.asReversed()) {
            try {
                move.player.teleport(move.previous)
            } catch (_: RuntimeException) {
                // 専用ワールドは失敗時に削除されるため、ここでは復元失敗を更に伝播させない。
            } catch (_: LinkageError) {
                Unit
            }
        }
    }

    private data class PendingTeleport(
        val player: Player,
        val previous: Location,
    )

    private fun rollback(writes: List<PendingWrite>) {
        for (write in writes.asReversed()) {
            try {
                write.block.setType(write.previous, false)
            } catch (_: RuntimeException) {
                // 専用ワールドは失敗時に削除されるため、ここでは復元失敗を更に伝播させない。
            } catch (_: LinkageError) {
                Unit
            }
        }
    }

    private data class PendingWrite(
        val block: Block,
        val previous: Material,
    )

    companion object {
        /**
         * 記録された Material.name と完全一致する場合だけ解決する。
         * 大文字小文字の違いやレガシー名の曖昧一致は受け付けない。
         */
        fun resolveExact(name: String): Material? = try {
            Material.getMaterial(name)?.takeIf { it.name == name }
        } catch (_: RuntimeException) {
            null
        } catch (_: LinkageError) {
            null
        }

        fun isWithinHorizontalBounds(position: ReplayBlockPosition): Boolean =
            position.x in ReplayBlockPlaybackPlanner.MIN_COORDINATE..ReplayBlockPlaybackPlanner.MAX_COORDINATE &&
                position.z in ReplayBlockPlaybackPlanner.MIN_COORDINATE..ReplayBlockPlaybackPlanner.MAX_COORDINATE

        fun isWithinHorizontalBounds(x: Double, z: Double): Boolean =
            x in -ReplayPlayerPlaybackPlanner.MAX_COORDINATE..ReplayPlayerPlaybackPlanner.MAX_COORDINATE &&
                z in -ReplayPlayerPlaybackPlanner.MAX_COORDINATE..ReplayPlayerPlaybackPlanner.MAX_COORDINATE

        /** 実ワールドの高さ範囲で再検証する。境界値は含む。 */
        fun isWithinWorldBounds(world: World, y: Double): Boolean = try {
            y in world.minHeight.toDouble()..(world.maxHeight - 1).toDouble()
        } catch (_: RuntimeException) {
            false
        } catch (_: LinkageError) {
            false
        }

        /** 実ワールドの高さ範囲で再検証する。境界値は含む。 */
        fun isWithinWorldBounds(world: World, position: ReplayBlockPosition): Boolean = try {
            position.y in world.minHeight..(world.maxHeight - 1)
        } catch (_: RuntimeException) {
            false
        } catch (_: LinkageError) {
            false
        }

        private fun isPrimaryThread(): Boolean = try {
            Bukkit.isPrimaryThread()
        } catch (_: RuntimeException) {
            false
        } catch (_: LinkageError) {
            false
        }
    }
}
