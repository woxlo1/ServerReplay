package com.woxloi.serverreplay.command

import org.bukkit.command.CommandSender

/** サブコマンドの契約。permission が null の場合は追加権限を要求しない。 */
interface Subcommand {
    val name: String
    val permission: String?
    val description: String

    /** ヘルプに表示する使用法。`a|b` や `<a|b>` で選択肢を表せる。 */
    val usage: String get() = name

    fun execute(sender: CommandSender, label: String, args: Array<out String>, environment: CommandEnvironment)

    fun tabComplete(args: Array<out String>): List<String> = emptyList()
}
