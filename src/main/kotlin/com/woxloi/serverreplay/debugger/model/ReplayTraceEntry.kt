package com.woxloi.serverreplay.debugger.model

/**
 * タイムライン開始からの経過時刻を付けたデバッガー用イベント 1 件。
 *
 * 記録済みの文字列だけを保持し、Bukkit オブジェクトやライブな状態は持たない。
 */
class ReplayTraceEntry(
    val sequence: Long,
    val elapsedNanos: Long,
    val type: String,
    val world: String? = null,
    fields: Map<String, String> = emptyMap(),
) {
    /** 種別ごとの追加情報。外部から渡された map はコピーして保持する。 */
    val fields: Map<String, String> = fields.toMap()

    init {
        require(sequence >= 0) { "トレースイベントの連番が不正です: $sequence" }
        require(elapsedNanos >= 0) { "トレースイベントの経過時刻が不正です: $elapsedNanos" }
        DebuggerLimits.requireSafeText(type, "トレースイベントの種別")
        if (world != null) {
            DebuggerLimits.requireSafeText(world, "トレースイベントのワールド名")
        }
    }
}
