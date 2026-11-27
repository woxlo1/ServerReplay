package com.woxloi.serverreplay.command.stats

import com.woxloi.serverreplay.command.CommandEnvironment
import com.woxloi.serverreplay.command.Permissions
import com.woxloi.serverreplay.command.Subcommand
import com.woxloi.serverreplay.command.UsageFormatter
import com.woxloi.serverreplay.analytics.AnalyticsLimits
import com.woxloi.serverreplay.analytics.ReplayAnalyticsAnalyzer
import com.woxloi.serverreplay.combat.ReplayCombatAnalyzer
import com.woxloi.serverreplay.combat.ReplayCombatResult
import com.woxloi.serverreplay.core.message.Messages
import org.bukkit.command.CommandSender

/** `/sr stats <file> [cell-size]` を処理する。 */
class StatsSubcommand(private val source: AnalyticsSessionSource?) : Subcommand {

    override val name = "stats"
    override val permission: String? = null
    override val description = "記録から統計とヒートマップを表示します"
    override val usage = "stats <file> [cell-size]"

    override fun execute(
        sender: CommandSender,
        label: String,
        args: Array<out String>,
        environment: CommandEnvironment,
    ) {
        if (!sender.hasPermission(Permissions.STATUS)) {
            sender.sendMessage(Messages.noPermission())
            return
        }

        val analyticsSource = source
        if (analyticsSource == null) {
            sender.sendMessage(Messages.statsUnavailable())
            return
        }
        if (args.isEmpty() || args.size > 2) {
            sendUsage(sender, label)
            return
        }

        val cellSize = args.getOrNull(1)?.let { argument ->
            val parsed = argument.toIntOrNull()
            if (parsed == null || parsed !in AnalyticsLimits.MIN_CELL_SIZE..AnalyticsLimits.MAX_CELL_SIZE) {
                sender.sendMessage(Messages.statsInvalidArgument("セルサイズ"))
                return
            }
            parsed
        } ?: AnalyticsLimits.DEFAULT_CELL_SIZE

        val session = when (val result = analyticsSource.load(args[0])) {
            is AnalyticsSessionResult.Success -> result.session
            AnalyticsSessionResult.PathRejected -> {
                sender.sendMessage(Messages.statsPathRejected())
                return
            }
            AnalyticsSessionResult.ReadFailed -> {
                sender.sendMessage(Messages.statsLoadFailed())
                return
            }
        }

        val report = try {
            ReplayAnalyticsAnalyzer(cellSize).analyze(session)
        } catch (_: IllegalArgumentException) {
            sender.sendMessage(Messages.statsFailed())
            return
        }

        sender.sendMessage(
            Messages.statsHeader(
                args[0],
                cellSize,
                report.sourceEventCount,
                report.recognizedEventCount,
            ),
        )

        val participants = report.participants.take(MAX_DISPLAY_LINES)
        sender.sendMessage(Messages.statsParticipantSummary(participants.size, report.participantOverflow))
        if (participants.isEmpty()) {
            sender.sendMessage(Messages.statsNoParticipants())
        } else {
            participants.forEach { entry ->
                sender.sendMessage(
                    Messages.statsParticipant(
                        entry.player,
                        entry.joins,
                        entry.quits,
                        entry.chats,
                        entry.blocksBroken,
                        entry.blocksPlaced,
                        entry.containerChanges,
                        entry.total,
                    ),
                )
            }
        }

        val blocks = report.blocks.take(MAX_DISPLAY_LINES)
        sender.sendMessage(Messages.statsBlockSummary(blocks.size, report.blockTypeOverflow))
        if (blocks.isEmpty()) {
            sender.sendMessage(Messages.statsNoBlocks())
        } else {
            blocks.forEach { entry ->
                sender.sendMessage(Messages.statsBlock(entry.blockType, entry.broken, entry.placed))
            }
        }

        val cells = report.heatmap.take(MAX_DISPLAY_LINES)
        sender.sendMessage(Messages.statsHeatmapSummary(cells.size, report.heatmapCellOverflow))
        if (cells.isEmpty()) {
            sender.sendMessage(Messages.statsNoHeatmap())
        } else {
            cells.forEach { entry ->
                sender.sendMessage(
                    Messages.statsHeatmapCell(
                        entry.world,
                        entry.cellX,
                        entry.cellY,
                        entry.cellZ,
                        entry.broken,
                        entry.placed,
                    ),
                )
            }
        }

        sender.sendMessage(Messages.statsInvalidFields(report.invalidEventFields))
        when (val combat = ReplayCombatAnalyzer().analyze(session)) {
            is ReplayCombatResult.Available -> sender.sendMessage(
                Messages.statsCombatSummary(
                    combat.summary.damageEvents,
                    combat.summary.deathEvents,
                    combat.summary.participants.size,
                ),
            )

            is ReplayCombatResult.Unavailable -> sender.sendMessage(Messages.statsCombatUnavailable())
        }
    }

    private fun sendUsage(sender: CommandSender, label: String) {
        sender.sendMessage(Messages.helpHeader())
        UsageFormatter.expand(usage).forEach { expanded ->
            sender.sendMessage(Messages.helpLine(label, expanded))
        }
        sender.sendMessage(Messages.helpFooter())
    }

    private companion object {
        const val MAX_DISPLAY_LINES = 5
    }
}
