package com.woxloi.serverreplay.debugger.model

/** デバッガーコアの上限と入力検証。Bukkit やサーバー状態に依存しない。 */
object DebuggerLimits {

    /** イベント種別、ワールド名、ブレークポイント条件の最大長。 */
    const val MAX_TEXT_LENGTH = 128

    /** 1 トレースが保持する最大イベント数。 */
    const val MAX_TRACE_ENTRIES = 10_000

    /** 1 クエリが返す最大イベント数。 */
    const val MAX_QUERY_ENTRIES = 256

    /** 1 回の検査に渡せる最大ブレークポイント数。 */
    const val MAX_BREAKPOINTS = 32

    private val CONTROL_CHARACTERS = Regex("[\\u0000-\\u001F\\u007F]")

    /** 空、上限超過、制御文字を含む文字列を拒否する。 */
    fun requireSafeText(value: String, label: String) {
        require(
            value.isNotBlank() &&
                value.length <= MAX_TEXT_LENGTH &&
                !CONTROL_CHARACTERS.containsMatchIn(value),
        ) {
            "$label が不正です: $value"
        }
    }
}
