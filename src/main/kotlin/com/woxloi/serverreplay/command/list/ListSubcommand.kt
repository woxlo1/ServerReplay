package com.woxloi.serverreplay.command.list

import com.woxloi.serverreplay.command.CommandEnvironment
import com.woxloi.serverreplay.command.Permissions
import com.woxloi.serverreplay.command.Subcommand
import com.woxloi.serverreplay.command.UsageFormatter
import com.woxloi.serverreplay.core.message.Messages
import com.woxloi.serverreplay.recording.catalog.RecordingCatalogResult
import org.bukkit.command.CommandSender

/** `/sr list` を処理する。最初のスライスでは引数を受け取らない。 */
class ListSubcommand(private val source: RecordingCatalogSource?) : Subcommand {

    override val name = "list"
    override val permission: String? = null
    override val description = "保存済みの記録を一覧表示します"
    override val usage = "list"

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
        if (args.isNotEmpty()) {
            sendUsage(sender, label)
            return
        }

        when (val result = catalogSource.list()) {
            is RecordingCatalogResult.Success -> sendEntries(sender, result)
            RecordingCatalogResult.DirectoryMissing -> sender.sendMessage(Messages.listMissing())
            RecordingCatalogResult.InvalidServerId -> sender.sendMessage(Messages.listInvalidServerId())
            RecordingCatalogResult.PathRejected -> sender.sendMessage(Messages.listPathRejected())
            RecordingCatalogResult.IoError -> sender.sendMessage(Messages.listFailed())
        }
    }

    private fun sendEntries(sender: CommandSender, result: RecordingCatalogResult.Success) {
        if (result.entries.isEmpty()) {
            sender.sendMessage(Messages.listEmpty())
            return
        }

        sender.sendMessage(Messages.listHeader(result.entries.size, result.truncated))
        val displayed = result.entries.take(MAX_DISPLAY_LINES)
        displayed.forEach { entry ->
            sender.sendMessage(Messages.listEntry(entry.fileName, entry.sizeBytes, entry.manifestPresent))
        }
        val omitted = result.entries.size - displayed.size
        if (omitted > 0) {
            sender.sendMessage(Messages.listOmitted(omitted))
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
        const val MAX_DISPLAY_LINES = 20
    }
}
