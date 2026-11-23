package com.woxloi.serverreplay

import com.woxloi.serverreplay.command.CommandModule
import com.woxloi.serverreplay.core.ConfigManager
import com.woxloi.serverreplay.core.ConsoleMessages
import com.woxloi.serverreplay.core.ConfigurationModule
import com.woxloi.serverreplay.core.ModuleManager
import com.woxloi.serverreplay.core.PluginLogger
import com.woxloi.serverreplay.recording.RecordingModule
import org.bukkit.plugin.java.JavaPlugin

/**
 * ServerReplay のエントリーポイント。
 *
 * ライフサイクル・モジュール・設定・コマンドの土台に加え、
 * 設定で有効な場合は記録セッションとイベントリスナーを開始する。
 * 再生エンジンはまだ実装していない。
 */
class ServerReplay : JavaPlugin() {

    private var modules: ModuleManager? = null

    override fun onEnable() {
        val logger = PluginLogger(logger)
        val configManager = ConfigManager(this)
        val manager = ModuleManager(logger)
        modules = manager

        manager.register(ConfigurationModule(configManager, logger))
        manager.register(CommandModule(this, configManager, manager, logger))
        manager.register(RecordingModule(this, configManager, logger))

        logger.info(ConsoleMessages.enabling())
        if (!manager.initializeAll()) {
            // 部分的な初期化のまま動作させず、fail closed でプラグインを停止する。
            server.pluginManager.disablePlugin(this)
            return
        }
        logger.info(ConsoleMessages.enabled())
    }

    override fun onDisable() {
        modules?.shutdownAll()
        logger.info(ConsoleMessages.disabled())
    }
}
