package com.woxloi.serverreplay.command.list

import com.woxloi.serverreplay.command.CommandEnvironment
import com.woxloi.serverreplay.command.Permissions
import com.woxloi.serverreplay.command.Subcommand
import com.woxloi.serverreplay.command.UsageFormatter
import com.woxloi.serverreplay.core.message.Messages
import com.woxloi.serverreplay.integration.ServerId
import com.woxloi.serverreplay.integration.ServerIdResult
import com.woxloi.serverreplay.recording.catalog.RecordingCatalogLimits
import com.woxloi.serverreplay.recording.catalog.RecordingCatalogResult
import org.bukkit.command.CommandSender

/** `/sr list [server-id] [page]` を処理する。 */
class ListSubcommand(private val source: RecordingCatalogSource?) : Subcommand {

    override val name = "list"
    override val permission: String? = null
    override val description = "保存済みの記録を一覧表示します"
    override val usage = "list [server-id] [page]"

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

        val catalogSource = source
        if (catalogSource == null) {
            sender.sendMessage(Messages.listUnavailable())
            return
        }
        if (args.size > MAX_ARGUMENTS) {
            sendUsage(sender, label)
            return
        }

        // 単一の数値引数はページ番号と解釈する。数値のサーバー ID はページを明示する。
        val pageOnly = args.size == 1 && isDecimal(args[0])
        val serverId = if (pageOnly) null else args.getOrNull(0)
        if (serverId != null && ServerId.parse(serverId) !is ServerIdResult.Valid) {
            sender.sendMessage(Messages.listInvalidServerId())
            return
        }
        val pageArgument = if (pageOnly) args[0] else args.getOrNull(1)
        val page = when (val parsed = parsePage(pageArgument)) {
            is PageResult.Valid -> parsed.page
            PageResult.Invalid -> {
                sender.sendMessage(Messages.listInvalidArgument(PAGE_REASON))
                return
            }
        }

        when (val result = catalogSource.list(serverId)) {
            is RecordingCatalogResult.Success -> sendEntries(sender, result, serverId, page)
            RecordingCatalogResult.DirectoryMissing -> sender.sendMessage(Messages.listMissing())
            RecordingCatalogResult.InvalidServerId -> sender.sendMessage(Messages.listInvalidServerId())
            RecordingCatalogResult.PathRejected -> sender.sendMessage(Messages.listPathRejected())
            RecordingCatalogResult.IoError -> sender.sendMessage(Messages.listFailed())
        }
    }

    private fun sendEntries(
        sender: CommandSender,
        result: RecordingCatalogResult.Success,
        serverId: String?,
        page: Int,
    ) {
        if (result.entries.isEmpty()) {
            sender.sendMessage(Messages.listEmpty(serverId))
            return
        }

        val fromIndex = (page - 1) * PAGE_SIZE
        if (fromIndex >= result.entries.size) {
            sender.sendMessage(Messages.listEmptyPage(page, serverId))
            return
        }
        val displayed = result.entries.drop(fromIndex).take(PAGE_SIZE)

        sender.sendMessage(Messages.listHeader(displayed.size, result.truncated, serverId, page))
        displayed.forEach { entry ->
            sender.sendMessage(Messages.listEntry(entry.fileName, entry.sizeBytes, entry.manifestPresent))
        }
    }

    private fun isDecimal(raw: String): Boolean = raw.isNotEmpty() && raw.all { it in '0'..'9' }

    private fun parsePage(raw: String?): PageResult {
        if (raw == null) return PageResult.Valid(1)
        if (!isDecimal(raw) || raw.length > MAX_PAGE_DIGITS) {
            return PageResult.Invalid
        }
        val page = raw.toIntOrNull() ?: return PageResult.Invalid
        if (page !in 1..maxPages()) return PageResult.Invalid
        return PageResult.Valid(page)
    }

    private fun sendUsage(sender: CommandSender, label: String) {
        sender.sendMessage(Messages.helpHeader())
        UsageFormatter.expand(usage).forEach { expanded ->
            sender.sendMessage(Messages.helpLine(label, expanded))
        }
        sender.sendMessage(Messages.helpFooter())
    }

    private sealed class PageResult {
        data class Valid(val page: Int) : PageResult()
        object Invalid : PageResult()
    }

    private companion object {
        const val MAX_ARGUMENTS = 2
        const val PAGE_SIZE = 20
        const val MAX_PAGE_DIGITS = 2
        const val PAGE_REASON = "ページ番号"

        fun maxPages(): Int = (RecordingCatalogLimits.MAX_ENTRIES + PAGE_SIZE - 1) / PAGE_SIZE
    }
}
