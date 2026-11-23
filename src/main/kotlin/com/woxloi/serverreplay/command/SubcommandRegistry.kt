package com.woxloi.serverreplay.command

/** サブコマンド名から実装を引く。Bukkit 非依存のため単体テストが可能。 */
class SubcommandRegistry(subcommands: List<Subcommand>) {

    private val byName = subcommands.associateBy { it.name.lowercase() }

    fun find(name: String): Subcommand? = byName[name.lowercase()]

    fun names(): List<String> = byName.keys.toList()
}
