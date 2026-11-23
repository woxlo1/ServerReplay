package com.woxloi.serverreplay.core

/**
 * 設定マップを型付き設定へ変換する。
 *
 * Bukkit に依存しないため、単体テストで値の検証と失敗理由を確認できる。
 */
object ConfigParser {
    private const val DEBUG_KEY = "general.debug"

    fun parse(values: Map<String, Any?>): ConfigLoadResult {
        val raw = values[DEBUG_KEY] ?: return ConfigLoadResult.Success(ServerReplayConfig(debug = false))

        // 文字列 "true" などは意図しない挙動を生むため、明示的に拒否する。
        if (raw !is Boolean) {
            return ConfigLoadResult.Failure("$DEBUG_KEY は true または false で指定してください。")
        }

        return ConfigLoadResult.Success(ServerReplayConfig(debug = raw))
    }
}
