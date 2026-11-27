package com.woxloi.serverreplay.command.replay

import com.woxloi.serverreplay.command.CommandEnvironment
import com.woxloi.serverreplay.command.Permissions
import com.woxloi.serverreplay.command.Subcommand
import com.woxloi.serverreplay.command.UsageFormatter
import com.woxloi.serverreplay.core.message.Messages
import com.woxloi.serverreplay.replay.runtime.ReplayActionResult
import com.woxloi.serverreplay.replay.runtime.ReplayInitiator
import com.woxloi.serverreplay.replay.runtime.ReplayOperations
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

/** `/sr replay <status|start|pause|stop|seek>` を処理する。 */
class ReplaySubcommand(private val service: ReplayOperations?) : Subcommand {

    override val name = "replay"
    override val permission: String? = null
    override val description = "リプレイを操作します"
    override val usage = "replay <status|start|pause|stop|seek>"

    override fun execute(sender: CommandSender, label: String, args: Array<out String>, environment: CommandEnvironment) {
        val replay = service
        if (replay == null) {
            sender.sendMessage(Messages.replayDisabled())
            return
        }

        val action = args.firstOrNull()?.lowercase()
        if (action == null) {
            sendUsage(sender, label)
            return
        }

        when (action) {
            "status" -> {
                if (!sender.hasPermission(Permissions.STATUS)) {
                    sender.sendMessage(Messages.noPermission())
                    return
                }
                sender.sendMessage(replay.statusMessage())
            }

            "start", "pause", "stop", "seek" -> {
                if (!sender.hasPermission(Permissions.REPLAY)) {
                    sender.sendMessage(Messages.noPermission())
                    return
                }
                sendResult(sender, when (action) {
                    "start" -> replay.start(
                        args.getOrNull(1),
                        ReplayInitiator(playerId = (sender as? Player)?.uniqueId),
                    )
                    "pause" -> replay.pause()
                    "stop" -> replay.stop()
                    else -> {
                        val millis = args.getOrNull(1)?.toLongOrNull()
                        if (millis == null) {
                            sender.sendMessage(Messages.replaySeekArgument())
                            return
                        }
                        replay.seek(millis)
                    }
                })
            }

            else -> sendUsage(sender, label)
        }
    }

    override fun tabComplete(args: Array<out String>): List<String> =
        if (args.size == 1) {
            ACTIONS.filter { it.startsWith(args[0].lowercase()) }.sorted()
        } else {
            emptyList()
        }

    private fun sendResult(sender: CommandSender, result: ReplayActionResult) {
        sender.sendMessage(result.message)
    }

    private fun sendUsage(sender: CommandSender, label: String) {
        sender.sendMessage(Messages.helpHeader())
        UsageFormatter.expand(usage).forEach { expanded ->
            sender.sendMessage(Messages.helpLine(label, expanded))
        }
        sender.sendMessage(Messages.helpFooter())
    }

    private companion object {
        val ACTIONS = listOf("status", "start", "pause", "stop", "seek")
    }
}
