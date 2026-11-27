package com.woxloi.serverreplay.debugger.runtime

import com.woxloi.serverreplay.debugger.model.DebuggerLimits
import com.woxloi.serverreplay.debugger.model.ReplayBreakpoint
import com.woxloi.serverreplay.debugger.model.ReplayEventTrace
import com.woxloi.serverreplay.debugger.model.ReplayInspection
import com.woxloi.serverreplay.replay.file.ReplaySession

/**
 * 任意の経過時刻から、現在イベント・投影状態・一致ブレークポイントを導く server-free 処理。
 *
 * `ReplaySession.stateAt` と同じくカーソルを変更しないため、
 * 再生位置を壊さずに過去や未来の時点を検査できる。
 */
object ReplayInspector {

    /** [elapsedNanos] 時点を検査する。必要なら [trace] を渡して再計算を避けられる。 */
    fun inspect(
        session: ReplaySession,
        elapsedNanos: Long,
        breakpoints: List<ReplayBreakpoint> = emptyList(),
        trace: ReplayEventTrace? = null,
    ): ReplayInspection {
        require(elapsedNanos >= 0) { "デバッガーの検査時刻が不正です: $elapsedNanos" }
        require(breakpoints.size <= DebuggerLimits.MAX_BREAKPOINTS) {
            "ブレークポイントが上限を超えています: ${breakpoints.size}"
        }

        val resolvedTrace = trace ?: ReplayEventTrace.from(session.timeline)
        val current = resolvedTrace.lastAtOrBefore(elapsedNanos)
        val matched = if (current == null) {
            emptyList()
        } else {
            breakpoints.filter { breakpoint -> breakpoint.matches(current) }
        }
        val state = session.stateAt(elapsedNanos)

        return ReplayInspection(
            elapsedNanos = elapsedNanos,
            currentEntry = current,
            snapshotTimestampNanos = state?.snapshotTimestampNanos,
            state = state,
            matchedBreakpoints = matched,
        )
    }
}
