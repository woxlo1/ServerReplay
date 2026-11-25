package com.woxloi.serverreplay.replay

import com.woxloi.serverreplay.core.ConsoleMessages
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.plugin.java.JavaPlugin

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
