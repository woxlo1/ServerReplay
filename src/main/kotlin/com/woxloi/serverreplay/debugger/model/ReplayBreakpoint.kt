package com.woxloi.serverreplay.debugger.model

/**
 * デバッガーのブレークポイント条件。
 *
 * 指定した条件がすべて一致したイベントだけを検出する。
 * 条件が 1 つもなければ生成できない。
 */
data class ReplayBreakpoint(
    val type: String? = null,
    val world: String? = null,
    val sequence: Long? = null,
) {
    init {
        require(type != null || world != null || sequence != null) {
            "ブレークポイントには 1 つ以上の条件が必要です。"
        }
        type?.let { DebuggerLimits.requireSafeText(it, "ブレークポイントの種別") }
        world?.let { DebuggerLimits.requireSafeText(it, "ブレークポイントのワールド名") }
        require(sequence == null || sequence >= 0) {
            "ブレークポイントの連番が不正です: $sequence"
        }
    }

    /** 指定イベントがすべての条件に一致するかを返す。 */
    fun matches(entry: ReplayTraceEntry): Boolean =
        (type == null || type == entry.type) &&
            (world == null || world == entry.world) &&
            (sequence == null || sequence == entry.sequence)
}
