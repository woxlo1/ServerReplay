package com.woxloi.serverreplay.command

import com.woxloi.serverreplay.command.debug.DebugSessionSource
import com.woxloi.serverreplay.command.export.CameraSessionSource
import com.woxloi.serverreplay.command.export.CinematicExportTarget
import com.woxloi.serverreplay.command.list.RecordingCatalogSource
import com.woxloi.serverreplay.command.stats.AnalyticsSessionSource
import com.woxloi.serverreplay.core.config.ConfigManager
import com.woxloi.serverreplay.core.message.ConsoleMessages
import com.woxloi.serverreplay.core.module.ModuleInitializationException
import com.woxloi.serverreplay.core.module.ModuleManager
import com.woxloi.serverreplay.core.module.PluginLogger
import com.woxloi.serverreplay.core.module.ServerReplayModule
import com.woxloi.serverreplay.replay.runtime.ReplayOperations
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
    private val catalogSource: RecordingCatalogSource? = null,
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
            catalogSource,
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
