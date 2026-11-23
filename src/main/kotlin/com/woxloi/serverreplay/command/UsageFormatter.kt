package com.woxloi.serverreplay.command

/**
 * ヘルプの使用法に含まれる選択肢を、1 行ずつのコマンド例へ展開する。
 *
 * `test <a|b>` と `test a|b` の両方を `test a` / `test b` に展開する。
 */
object UsageFormatter {

    private val BRACKETED = Regex("<([^>]+)>")

    fun expand(usage: String): List<String> {
        val bracket = BRACKETED.find(usage)
        if (bracket != null && bracket.groupValues[1].contains("|")) {
            return bracket.groupValues[1].split("|").map { usage.replaceRange(bracket.range, it) }
        }

        if (usage.contains("|")) {
            val lastSpace = usage.lastIndexOf(' ')
            val prefix = if (lastSpace >= 0) usage.substring(0, lastSpace + 1) else ""
            return usage.substring(lastSpace + 1).split("|").map { prefix + it }
        }

        return listOf(usage)
    }
}
