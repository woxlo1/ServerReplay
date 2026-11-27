package com.woxloi.serverreplay.debugger.model

import com.woxloi.serverreplay.replay.model.ReplayProjectedState

/** 任意の時刻からカーソルを動かさずに得たデバッガー検査結果。 */
class ReplayInspection(
    val elapsedNanos: Long,
    val currentEntry: ReplayTraceEntry?,
    val snapshotTimestampNanos: Long?,
    val state: ReplayProjectedState?,
    matchedBreakpoints: List<ReplayBreakpoint> = emptyList(),
) {
    /** この時刻に一致したブレークポイント。 */
    val matchedBreakpoints: List<ReplayBreakpoint> = matchedBreakpoints.toList()

    init {
        require(elapsedNanos >= 0) { "デバッガーの検査時刻が不正です: $elapsedNanos" }
    }
}
