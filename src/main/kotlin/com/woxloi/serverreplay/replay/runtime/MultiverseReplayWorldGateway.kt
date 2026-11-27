package com.woxloi.serverreplay.replay.runtime

import com.woxloi.serverreplay.replay.model.ReplayWorldId
import java.util.UUID
import org.bukkit.Location
import org.bukkit.plugin.PluginManager
import org.bukkit.plugin.java.JavaPlugin
import org.mvplugins.multiverse.core.MultiverseCoreApi
import org.mvplugins.multiverse.core.utils.result.Attempt
import org.mvplugins.multiverse.core.utils.result.FailureReason
import org.mvplugins.multiverse.core.world.options.CreateWorldOptions
import org.mvplugins.multiverse.core.world.options.DeleteWorldOptions

/**
 * Multiverse-Core の公開 API を使う [ReplayWorldGateway]。
 *
 * Multiverse-Core は `softdepend` の任意依存であり、JAR へ同梱しない。
 * すべてのワールド操作はメインスレッドから呼び出す前提とする。
 */
class MultiverseReplayWorldGateway(
    private val plugin: JavaPlugin,
    private val pluginManager: PluginManager,
) : ReplayWorldGateway {

    private val savedLocations = mutableMapOf<String, MutableMap<UUID, Location>>()

    override fun isAvailable(): Boolean = try {
        val multiverse = pluginManager.getPlugin(MULTIVERSE_PLUGIN)
        multiverse != null && multiverse.isEnabled && MultiverseCoreApi.isLoaded()
    } catch (_: LinkageError) {
        false
    } catch (_: RuntimeException) {
        false
    }

    override fun create(id: ReplayWorldId): ReplayWorldResult {
        val manager = coreApi()?.worldManager ?: return ReplayWorldResult.Failure(UNAVAILABLE)
        return try {
            if (manager.isWorld(id.worldName) || manager.getWorld(id.worldName).isDefined) {
                return ReplayWorldResult.Failure(ALREADY_EXISTS)
            }
            val attempt = manager.createWorld(
                CreateWorldOptions.worldName(id.worldName)
                    .doFolderCheck(true)
                    .generateStructures(false)
                    .useSpawnAdjust(true),
            )
            attemptResult(attempt, CREATE_FAILED)
        } catch (_: LinkageError) {
            ReplayWorldResult.Failure(CREATE_FAILED)
        } catch (_: RuntimeException) {
            ReplayWorldResult.Failure(CREATE_FAILED)
        }
    }

    override fun enter(id: ReplayWorldId, participants: List<UUID>): ReplayWorldResult {
        val api = coreApi() ?: return ReplayWorldResult.Failure(UNAVAILABLE)
        return try {
            val loaded = api.worldManager.getLoadedWorld(id.worldName)
            if (loaded.isEmpty) return ReplayWorldResult.Failure(WORLD_NOT_LOADED)
            val bukkitWorld = loaded.get().bukkitWorld
            if (bukkitWorld.isEmpty) return ReplayWorldResult.Failure(WORLD_NOT_LOADED)
            val spawn = bukkitWorld.get().spawnLocation.clone()

            val originals = mutableMapOf<UUID, Location>()
            participants.forEach { uuid ->
                plugin.server.getPlayer(uuid)?.let { player ->
                    originals[uuid] = player.location.clone()
                }
            }

            for (uuid in participants) {
                val player = plugin.server.getPlayer(uuid) ?: continue
                try {
                    player.teleport(spawn.clone())
                } catch (_: RuntimeException) {
                    restore(originals)
                    return ReplayWorldResult.Failure(TELEPORT_FAILED)
                }
            }

            savedLocations[id.worldName] = originals
            ReplayWorldResult.Success
        } catch (_: LinkageError) {
            ReplayWorldResult.Failure(TELEPORT_FAILED)
        } catch (_: RuntimeException) {
            ReplayWorldResult.Failure(TELEPORT_FAILED)
        }
    }

    override fun exit(id: ReplayWorldId): ReplayWorldResult {
        val originals = savedLocations.remove(id.worldName) ?: return ReplayWorldResult.Success
        var failed = false
        originals.forEach { (uuid, location) ->
            try {
                plugin.server.getPlayer(uuid)?.teleport(location.clone())
            } catch (_: RuntimeException) {
                failed = true
            }
        }
        return if (failed) ReplayWorldResult.Failure(RESTORE_FAILED) else ReplayWorldResult.Success
    }

    override fun delete(id: ReplayWorldId): ReplayWorldResult {
        val manager = coreApi()?.worldManager ?: return ReplayWorldResult.Failure(UNAVAILABLE)
        return try {
            val world = manager.getWorld(id.worldName).getOrNull()
                ?: return ReplayWorldResult.Failure(WORLD_NOT_FOUND)
            val loaded = manager.getLoadedWorld(id.worldName)
            if (loaded.isDefined) {
                val bukkitWorld = loaded.get().bukkitWorld.getOrNull()
                if (bukkitWorld != null && bukkitWorld.players.isNotEmpty()) {
                    return ReplayWorldResult.Failure(PLAYERS_INSIDE)
                }
            }
            val attempt = manager.deleteWorld(DeleteWorldOptions.world(world))
            when {
                attempt.isSuccess() -> {
                    savedLocations.remove(id.worldName)
                    ReplayWorldResult.Success
                }
                else -> ReplayWorldResult.Failure(reason(attempt))
            }
        } catch (_: LinkageError) {
            ReplayWorldResult.Failure(DELETE_FAILED)
        } catch (_: RuntimeException) {
            ReplayWorldResult.Failure(DELETE_FAILED)
        }
    }

    private fun coreApi(): MultiverseCoreApi? = try {
        if (isAvailable()) MultiverseCoreApi.get() else null
    } catch (_: IllegalStateException) {
        null
    } catch (_: LinkageError) {
        null
    }

    private fun restore(originals: Map<UUID, Location>) {
        originals.forEach { (uuid, location) ->
            try {
                plugin.server.getPlayer(uuid)?.teleport(location.clone())
            } catch (_: RuntimeException) {
                // 復元できない参加者がいても、作成失敗時の状態破棄は続行する。
            }
        }
    }

    private fun attemptResult(
        attempt: Attempt<*, out FailureReason>,
        fallback: String,
    ): ReplayWorldResult = if (attempt.isSuccess()) {
        ReplayWorldResult.Success
    } else {
        ReplayWorldResult.Failure(reason(attempt, fallback))
    }

    private fun reason(attempt: Attempt<*, out FailureReason>, fallback: String = DELETE_FAILED): String =
        attempt.getFailureReason()?.toString()?.take(120) ?: fallback

    private companion object {
        const val MULTIVERSE_PLUGIN = "Multiverse-Core"
        const val UNAVAILABLE = "Multiverse-Core が利用できません。"
        const val ALREADY_EXISTS = "同名のワールドが既に存在します。"
        const val CREATE_FAILED = "ワールドを作成できませんでした。"
        const val WORLD_NOT_LOADED = "ワールドが読み込まれていません。"
        const val WORLD_NOT_FOUND = "ワールドが見つかりません。"
        const val PLAYERS_INSIDE = "ワールド内にプレイヤーが残っています。"
        const val TELEPORT_FAILED = "プレイヤーを移動できませんでした。"
        const val RESTORE_FAILED = "元の位置へ戻せませんでした。"
        const val DELETE_FAILED = "ワールドを削除できませんでした。"
    }
}
