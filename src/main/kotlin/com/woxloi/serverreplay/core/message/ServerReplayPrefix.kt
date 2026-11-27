package com.woxloi.serverreplay.core.message

/**
 * プレイヤー向けメッセージで共通して使用する Prefix。
 *
 * 色コードを各所に直接埋め込まないため、定義をこのオブジェクトに集約する。
 * コンソールログにはプラグイン名が既に付くため、そちらでは使用しない。
 */
object ServerReplayPrefix {
    const val LEGACY = "§6[§bServerReplay§6] §r"

    /** ヘルプ画面の上下に表示する区切り線。 */
    const val HELP_SEPARATOR = "§7================§6[§bServerReplay§6]§7================"
}
