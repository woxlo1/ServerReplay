package com.woxloi.serverreplay.core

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
        val result = ConfigParser.parse(
            mapOf(
                DEBUG_KEY to config.get(DEBUG_KEY),
                RECORDING_ENABLED_KEY to config.get(RECORDING_ENABLED_KEY),
                RECORDING_BUFFER_CAPACITY_KEY to config.get(RECORDING_BUFFER_CAPACITY_KEY),
                SNAPSHOT_INTERVAL_KEY to config.get(SNAPSHOT_INTERVAL_KEY),
            )
        )
        if (result is ConfigLoadResult.Success) {
            currentConfig = result.config
        }
        return result
    }

    private companion object {
        const val DEBUG_KEY = "general.debug"
        const val RECORDING_ENABLED_KEY = "recording.enabled"
        const val RECORDING_BUFFER_CAPACITY_KEY = "recording.buffer-capacity"
        const val SNAPSHOT_INTERVAL_KEY = "recording.snapshot-interval-ticks"
    }
}
