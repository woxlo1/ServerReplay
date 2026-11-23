package com.woxloi.serverreplay.core

/**
 * プレイヤー向けの日本語メッセージを集約する。
 *
 * 通常メッセージには共通 Prefix を付ける。ヘルプは専用の区切り線を使用するため、
 * 各行に Prefix を付けない。
 */
object Messages {
    fun configReloaded(): String = withPrefix("設定を再読み込みしました。")

    fun configReloadFailed(reason: String): String = withPrefix("設定の再読み込みに失敗しました: $reason")

    fun helpHeader(): String = ServerReplayPrefix.HELP_SEPARATOR

    fun helpFooter(): String = ServerReplayPrefix.HELP_SEPARATOR

    fun helpLine(label: String, usage: String): String =
        if (usage.isBlank()) "/$label" else "/$label $usage"

    fun noPermission(): String = withPrefix("このコマンドを実行する権限がありません。")

    fun unknownCommand(input: String): String = withPrefix("不明なコマンドです: $input")

    fun status(version: String, modules: String, debug: String): String =
        withPrefix("バージョン: $version / 有効なモジュール: $modules / デバッグログ: $debug")

    private fun withPrefix(body: String): String = ServerReplayPrefix.LEGACY + body
}
