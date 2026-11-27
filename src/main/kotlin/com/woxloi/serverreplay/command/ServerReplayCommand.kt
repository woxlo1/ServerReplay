package com.woxloi.serverreplay.command

import com.woxloi.serverreplay.command.debug.DebugSessionSource
import com.woxloi.serverreplay.command.debug.DebugSubcommand
import com.woxloi.serverreplay.command.export.CameraSessionSource
import com.woxloi.serverreplay.command.export.CinematicExportTarget
import com.woxloi.serverreplay.command.export.ExportSubcommand
import com.woxloi.serverreplay.command.help.HelpSubcommand
import com.woxloi.serverreplay.command.list.ListSubcommand
import com.woxloi.serverreplay.command.list.RecordingCatalogSource
import com.woxloi.serverreplay.command.reload.ReloadSubcommand
import com.woxloi.serverreplay.command.replay.ReplaySubcommand
import com.woxloi.serverreplay.command.search.SearchSubcommand
import com.woxloi.serverreplay.command.stats.AnalyticsSessionSource
import com.woxloi.serverreplay.command.stats.StatsSubcommand
import com.woxloi.serverreplay.command.status.StatusSubcommand
import com.woxloi.serverreplay.core.config.ConfigManager
import com.woxloi.serverreplay.core.message.Messages
import com.woxloi.serverreplay.core.module.ModuleManager
import com.woxloi.serverreplay.core.module.PluginLogger
import com.woxloi.serverreplay.replay.runtime.ReplayOperations
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.command.TabCompleter

/** /serverreplay（別名 /sr）の入力をサブコマンドへ振り分ける。 */
class ServerReplayCommand(
    configManager: ConfigManager,
    moduleManager: ModuleManager,
    replayService: ReplayOperations?,
    logger: PluginLogger,
    version: String,
    debugSource: DebugSessionSource? = null,
    cameraSessionSource: CameraSessionSource? = null,
    cinematicExportTarget: CinematicExportTarget? = null,
    analyticsSource: AnalyticsSessionSource? = null,
    catalogSource: RecordingCatalogSource? = null,
) : CommandExecutor, TabCompleter {

    private val environment = CommandEnvironment(version, configManager, moduleManager, replayService)
    private lateinit var registry: SubcommandRegistry

    init {
        val reload = ReloadSubcommand(logger)
        val status = StatusSubcommand()
        val list = ListSubcommand(catalogSource)
        val replay = ReplaySubcommand(replayService)
        val debug = DebugSubcommand(debugSource)
        val export = ExportSubcommand(cameraSessionSource, cinematicExportTarget)
        val stats = StatsSubcommand(analyticsSource)
        val search = SearchSubcommand(analyticsSource)
        // Help は registry の構築結果を参照するため、遅延取得で循環を解消する。
        registry = SubcommandRegistry(
            listOf(HelpSubcommand { registry }, reload, status, list, replay, debug, export, stats, search),
        )
    }

    override fun onCommand(
        sender: CommandSender,
        command: Command,
        label: String,
        args: Array<out String>,
    ): Boolean {
        val input = args.firstOrNull()
        val subcommand = registry.find(input ?: "help")
        if (subcommand == null) {
            sender.sendMessage(Messages.unknownCommand(input.orEmpty()))
            return false
        }

        val permission = subcommand.permission
        if (permission != null && !sender.hasPermission(permission)) {
            sender.sendMessage(Messages.noPermission())
            return true
        }

        // Bukkit は /serverreplay 単体では空配列を渡すため、範囲外のコピーを避ける。
        val subcommandArgs = if (args.isEmpty()) emptyArray<String>() else args.copyOfRange(1, args.size)
        subcommand.execute(sender, label, subcommandArgs, environment)
        return true
    }

    override fun onTabComplete(
        sender: CommandSender,
        command: Command,
        alias: String,
        args: Array<out String>,
    ): List<String> {
        if (args.size != 1) {
            return emptyList()
        }
        val prefix = args[0].lowercase()
        return registry.names().filter { it.startsWith(prefix) }.sorted()
    }
}
