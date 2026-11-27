package com.woxloi.serverreplay.command.search

import com.woxloi.serverreplay.command.CommandEnvironment
import com.woxloi.serverreplay.command.Permissions
import com.woxloi.serverreplay.command.Subcommand
import com.woxloi.serverreplay.command.UsageFormatter
import com.woxloi.serverreplay.command.stats.AnalyticsSessionResult
import com.woxloi.serverreplay.command.stats.AnalyticsSessionSource
import com.woxloi.serverreplay.core.message.Messages
import com.woxloi.serverreplay.search.ReplaySearchEngine
import com.woxloi.serverreplay.search.ReplaySearchQuery
import com.woxloi.serverreplay.search.SearchLimits
import java.util.concurrent.TimeUnit
import org.bukkit.command.CommandSender

/** `/sr search <file> <text> [limit]` を処理する。 */
class SearchSubcommand(private val source: AnalyticsSessionSource?) : Subcommand {

    override val name = "search"
    override val permission: String? = null
    override val description = "記録済みイベントを検索します"
    override val usage = "search <file> <text> [limit]"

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
            sender.sendMessage(Messages.searchUnavailable())
            return
        }
        if (args.size < 2 || args.size > 3) {
            sendUsage(sender, label)
            return
        }

        val text = args[1]
        if (!SearchLimits.isValidText(text, SearchLimits.MAX_TEXT_LENGTH) || text.contains(FORMAT_CHARACTER)) {
            sender.sendMessage(Messages.searchInvalidArgument("検索文字列"))
            return
        }
        val limit = args.getOrNull(2)?.let { argument ->
            val parsed = argument.toIntOrNull()
            if (parsed == null || parsed !in 1..SearchLimits.MAX_RESULTS) {
                sender.sendMessage(Messages.searchInvalidArgument("結果数"))
                return
            }
            parsed
        } ?: SearchLimits.DEFAULT_LIMIT

        val session = when (val result = analyticsSource.load(args[0])) {
            is AnalyticsSessionResult.Success -> result.session
            AnalyticsSessionResult.PathRejected -> {
                sender.sendMessage(Messages.searchPathRejected())
                return
            }
            AnalyticsSessionResult.ReadFailed -> {
                sender.sendMessage(Messages.searchLoadFailed())
                return
            }
        }

        val query = try {
            ReplaySearchQuery(text = text, limit = limit)
        } catch (_: IllegalArgumentException) {
            sender.sendMessage(Messages.searchFailed())
            return
        }
        val result = try {
            ReplaySearchEngine().search(session, query)
        } catch (_: IllegalArgumentException) {
            sender.sendMessage(Messages.searchFailed())
            return
        }

        sender.sendMessage(
            Messages.searchHeader(
                args[0],
                text,
                result.scanned,
                result.hits.size,
                result.truncated,
            ),
        )
        if (result.hits.isEmpty()) {
            sender.sendMessage(Messages.searchNoHits())
            return
        }

        val displayed = result.hits.take(MAX_DISPLAY_LINES)
        displayed.forEach { hit ->
            sender.sendMessage(
                Messages.searchHit(
                    TimeUnit.NANOSECONDS.toMillis(hit.elapsedNanos),
                    hit.sequence,
                    hit.type,
                    hit.world,
                    hit.player,
                ),
            )
        }
        val omitted = result.hits.size - displayed.size
        if (omitted > 0) {
            sender.sendMessage(Messages.searchOmitted(omitted))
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
        const val FORMAT_CHARACTER = '\u00A7'
    }
}
