package com.woxloi.serverreplay.command

import com.woxloi.serverreplay.core.ConfigManager
import com.woxloi.serverreplay.core.ConsoleMessages
import com.woxloi.serverreplay.core.ModuleInitializationException
import com.woxloi.serverreplay.core.ModuleManager
import com.woxloi.serverreplay.core.PluginLogger
import com.woxloi.serverreplay.core.ServerReplayModule
import com.woxloi.serverreplay.replay.ReplayOperations
import org.bukkit.command.PluginCommand
import org.bukkit.plugin.java.JavaPlugin

/** コマンドの登録と解除を担当するモジュール。 */
class CommandModule(
    private val plugin: JavaPlugin,
    private val configManager: ConfigManager,
    private val moduleManager: ModuleManager,
    private val replayService: ReplayOperations?,
    private val logger: PluginLogger,
    private val debugSource: DebugSessionSource? = null,
    private val cameraSessionSource: CameraSessionSource? = null,
    private val cinematicExportTarget: CinematicExportTarget? = null,
    private val analyticsSource: AnalyticsSessionSource? = null,
) : ServerReplayModule {

    override val name = "command"

    private var command: PluginCommand? = null

    override fun initialize() {
        val registered = plugin.getCommand("serverreplay")
            ?: throw ModuleInitializationException("plugin.yml に serverreplay コマンドが定義されていません。")

        // getDescription() は非推奨のため、Paper の PluginMeta からバージョンを取得する。
        val handler = ServerReplayCommand(
            configManager,
            moduleManager,
            replayService,
            logger,
            plugin.pluginMeta.version,
            debugSource,
            cameraSessionSource,
            cinematicExportTarget,
            analyticsSource,
        )
        registered.setExecutor(handler)
        registered.tabCompleter = handler
        command = registered
        logger.info(ConsoleMessages.commandRegistered())
    }

    override fun shutdown() {
        // プラグイン停止後は executor を参照しないよう、保持参照を切る。
        command?.tabCompleter = null
        command = null
    }
}
