package com.woxloi.serverreplay.core.config

import org.bukkit.configuration.file.FileConfiguration
import org.bukkit.plugin.java.JavaPlugin

/** config.yml の読み込み・再読み込みと、最新の設定値の保持を担当する。 */
class ConfigManager(private val plugin: JavaPlugin) {

    private var currentConfig: ServerReplayConfig? = null

    /** 初回起動時にデフォルト設定を保存してから読み込む。 */
    fun load(): ConfigLoadResult {
        plugin.saveDefaultConfig()
        plugin.reloadConfig()
        return read(plugin.config)
    }

    fun reload(): ConfigLoadResult {
        plugin.reloadConfig()
        return read(plugin.config)
    }

    fun current(): ServerReplayConfig? = currentConfig

    private fun read(config: FileConfiguration): ConfigLoadResult {
        val result = ConfigParser.parse(valuesFrom(config))
        if (result is ConfigLoadResult.Success) {
            currentConfig = result.config
        }
        return result
    }

    companion object {
        private const val DEBUG_KEY = "general.debug"
        private const val RECORDING_ENABLED_KEY = "recording.enabled"
        private const val RECORDING_BUFFER_CAPACITY_KEY = "recording.buffer-capacity"
        private const val SNAPSHOT_INTERVAL_KEY = "recording.snapshot-interval-ticks"
        private const val STORAGE_ENABLED_KEY = "recording.storage-enabled"
        private const val CHAT_RECORDING_ENABLED_KEY = "recording.chat-enabled"
        private const val MOVEMENT_RECORDING_ENABLED_KEY = "recording.movement-enabled"
        private const val MOVEMENT_INTERVAL_TICKS_KEY = "recording.movement-interval-ticks"
        private const val TERRAIN_RECORDING_ENABLED_KEY = "recording.terrain-enabled"
        private const val TERRAIN_RADIUS_KEY = "recording.terrain-radius"
        private const val ENTITY_MOVEMENT_ENABLED_KEY = "recording.entity-movement-enabled"
        private const val ENTITY_MOVEMENT_INTERVAL_TICKS_KEY = "recording.entity-movement-interval-ticks"
        private const val REPLAY_ENABLED_KEY = "replay.enabled"
        private const val REPLAY_TICK_INTERVAL_KEY = "replay.tick-interval-ticks"
        private const val REPLAY_DEFAULT_FILE_KEY = "replay.default-file"
        private const val REPLAY_MAX_FILE_SIZE_KEY = "replay.max-file-size-mib"
        private const val REPLAY_WORLD_ENABLED_KEY = "replay.world.enabled"

        /** FileConfiguration から型付きパーサーへ渡す値だけを取り出す。テストからも呼べる。 */
        internal fun valuesFrom(config: FileConfiguration): Map<String, Any?> = mapOf(
            DEBUG_KEY to config.get(DEBUG_KEY),
            RECORDING_ENABLED_KEY to config.get(RECORDING_ENABLED_KEY),
            RECORDING_BUFFER_CAPACITY_KEY to config.get(RECORDING_BUFFER_CAPACITY_KEY),
            SNAPSHOT_INTERVAL_KEY to config.get(SNAPSHOT_INTERVAL_KEY),
            STORAGE_ENABLED_KEY to config.get(STORAGE_ENABLED_KEY),
            CHAT_RECORDING_ENABLED_KEY to config.get(CHAT_RECORDING_ENABLED_KEY),
            MOVEMENT_RECORDING_ENABLED_KEY to config.get(MOVEMENT_RECORDING_ENABLED_KEY),
            MOVEMENT_INTERVAL_TICKS_KEY to config.get(MOVEMENT_INTERVAL_TICKS_KEY),
            TERRAIN_RECORDING_ENABLED_KEY to config.get(TERRAIN_RECORDING_ENABLED_KEY),
            TERRAIN_RADIUS_KEY to config.get(TERRAIN_RADIUS_KEY),
            ENTITY_MOVEMENT_ENABLED_KEY to config.get(ENTITY_MOVEMENT_ENABLED_KEY),
            ENTITY_MOVEMENT_INTERVAL_TICKS_KEY to config.get(ENTITY_MOVEMENT_INTERVAL_TICKS_KEY),
            REPLAY_ENABLED_KEY to config.get(REPLAY_ENABLED_KEY),
            REPLAY_TICK_INTERVAL_KEY to config.get(REPLAY_TICK_INTERVAL_KEY),
            REPLAY_DEFAULT_FILE_KEY to config.get(REPLAY_DEFAULT_FILE_KEY),
            REPLAY_MAX_FILE_SIZE_KEY to config.get(REPLAY_MAX_FILE_SIZE_KEY),
            REPLAY_WORLD_ENABLED_KEY to config.get(REPLAY_WORLD_ENABLED_KEY),
        )
    }
}
