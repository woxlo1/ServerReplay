package com.woxloi.serverreplay.command

import com.woxloi.serverreplay.core.Messages
import org.bukkit.command.CommandSender

/** 現在のバージョン、有効なモジュール、設定状態を表示する。 */
class StatusSubcommand : Subcommand {

    override val name = "status"
    override val permission = Permissions.STATUS
    override val description = "プラグインの状態を表示します"
    override val usage = "status"

    override fun execute(sender: CommandSender, label: String, args: Array<out String>, environment: CommandEnvironment) {
        val modules = environment.moduleManager.initializedNames().joinToString(", ").ifEmpty { "なし" }
        val debug = environment.configManager.current()?.debug?.let { if (it) "有効" else "無効" } ?: "未読み込み"
        sender.sendMessage(Messages.status(environment.version, modules, debug))
    }
}
