package com.woxloi.serverreplay

import com.woxloi.serverreplay.command.CommandModule
import com.woxloi.serverreplay.core.ConfigManager
import com.woxloi.serverreplay.core.ConsoleMessages
import com.woxloi.serverreplay.core.ConfigurationModule
import com.woxloi.serverreplay.core.ModuleManager
import com.woxloi.serverreplay.core.PluginLogger
import org.bukkit.plugin.java.JavaPlugin

/**
 * ServerReplay のエントリーポイント。
 *
 * Phase 0 ではライフサイクル・モジュール・設定・コマンドの土台のみを提供する。
 * 記録エンジンと再生エンジンは Phase 1 以降で追加する。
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
