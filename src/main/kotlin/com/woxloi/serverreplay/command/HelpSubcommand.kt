package com.woxloi.serverreplay.command

import com.woxloi.serverreplay.core.Messages
import org.bukkit.command.CommandSender

/** 利用可能なサブコマンドを、区切り線付きのヘルプとして表示する。 */
class HelpSubcommand(private val registryProvider: () -> SubcommandRegistry) : Subcommand {

    override val name = "help"
    override val permission: String? = null
    override val description = "ヘルプを表示します"
    override val usage = "help"

    override fun execute(sender: CommandSender, label: String, args: Array<out String>, environment: CommandEnvironment) {
        val registry = registryProvider()
        sender.sendMessage(Messages.helpHeader())
        registry.names().sorted().forEach { name ->
            val subcommand = registry.find(name) ?: return@forEach
            UsageFormatter.expand(subcommand.usage).forEach { usage ->
                sender.sendMessage(Messages.helpLine(label, usage))
            }
        }
        sender.sendMessage(Messages.helpFooter())
    }
}
