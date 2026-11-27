package com.woxloi.serverreplay.debugger.model

import com.woxloi.serverreplay.replay.model.ReplayFrame
import com.woxloi.serverreplay.replay.file.ReplayTimeline

/**
 * 再生タイムラインを経過時刻付きの不変トレースへ変換したもの。
 *
 * `ReplayFrame.events` はその時刻に新たに発生した事件だけであり、
 * 過去の事件を調べるにはこの完全なトレースを使う。
 */
class ReplayEventTrace(entries: List<ReplayTraceEntry>) {

    /** 経過時刻と連番の昇順に並んだトレース。 */
    val entries: List<ReplayTraceEntry> = entries.toList()

    init {
        require(entries.size <= DebuggerLimits.MAX_TRACE_ENTRIES) {
            "デバッガートレースが上限を超えています: ${entries.size}"
        }
        for (index in 1 until this.entries.size) {
            val previous = this.entries[index - 1]
            val current = this.entries[index]
            val ordered = current.elapsedNanos > previous.elapsedNanos ||
                (current.elapsedNanos == previous.elapsedNanos && current.sequence > previous.sequence)
            require(ordered) {
                "デバッガートレースの順序が不正です: ${previous.sequence} -> ${current.sequence}"
            }
        }
    }

    /** 指定時刻以前で最後に発生したイベントを返す。 */
    fun lastAtOrBefore(elapsedNanos: Long): ReplayTraceEntry? {
        require(elapsedNanos >= 0) { "デバッガーの参照時刻が不正です: $elapsedNanos" }
        return entries.lastOrNull { it.elapsedNanos <= elapsedNanos }
    }

    /** 指定範囲（両端含む）のイベントを返す。上限超過は失敗として扱う。 */
    fun between(fromNanos: Long, toNanos: Long): List<ReplayTraceEntry> {
        require(fromNanos >= 0) { "デバッガーの開始時刻が不正です: $fromNanos" }
        require(toNanos >= fromNanos) {
            "デバッガーの期間が不正です: $fromNanos -> $toNanos"
        }
        val result = entries.filter { it.elapsedNanos in fromNanos..toNanos }
        require(result.size <= DebuggerLimits.MAX_QUERY_ENTRIES) {
            "デバッガーの照会結果が上限を超えています: ${result.size}"
        }
        return result
    }

    companion object {
        /** タイムラインからトレースを生成する。 */
        fun from(timeline: ReplayTimeline): ReplayEventTrace = ReplayEventTrace(
            timeline.events.map { event ->
                ReplayTraceEntry(
                    sequence = event.sequence,
                    elapsedNanos = timeline.relativeNanos(event),
                    type = event.type,
                    world = event.world,
                    fields = event.fields,
                )
            },
        )
    }
}
