package com.woxloi.serverreplay.replay.file

import com.woxloi.serverreplay.replay.model.ReplayState
import com.woxloi.serverreplay.recording.session.RecordingEvent

/**
 * タイムライン上の再生位置を管理する決定論的なカーソル。
 *
 * 時刻は保持せず、呼び出し側が [advanceTo] へ渡した経過時刻だけを根拠に進む。
 * このクラスはスケジューラや Bukkit API に依存しない。
 */
class ReplayCursor(val timeline: ReplayTimeline) {

    private var currentIndex = -1
    private var currentState = ReplayState.IDLE

    /** 現在の再生状態。 */
    val state: ReplayState
        get() = currentState

    /** 現在指しているイベント。先頭より前の場合は null。 */
    fun current(): RecordingEvent? = timeline.events.getOrNull(currentIndex)

    /** 次に再生されるイベント。末尾にいる場合は null。 */
    fun next(): RecordingEvent? = timeline.events.getOrNull(currentIndex + 1)

    /** 現在のイベント位置。-1 は先頭より前を表す。 */
    fun currentIndex(): Int = currentIndex

    /** 現在のイベントのタイムライン開始からの経過時刻。先頭より前の場合は 0。 */
    fun elapsedNanos(): Long =
        if (currentIndex < 0) 0L else timeline.relativeNanos(timeline.events[currentIndex])

    /** 再生を開始する。終了済みの場合は明示的なリセットまたはシークを要求する。 */
    fun play() {
        check(currentState != ReplayState.ENDED) {
            "終了した再生は再開できません。最初にシークしてください。"
        }
        currentState = ReplayState.PLAYING
    }

    /** 再生中であれば停止して位置を保持する。それ以外の状態は変更しない。 */
    fun pause() {
        if (currentState == ReplayState.PLAYING) {
            currentState = ReplayState.PAUSED
        }
    }

    /** 先頭より前へ戻し、未再生状態にする。 */
    fun reset() {
        currentIndex = -1
        currentState = ReplayState.IDLE
    }

    /** イベント位置へ直接移動する。 */
    fun seek(index: Int) {
        require(index >= -1 && index < timeline.eventCount) { "再生位置が範囲外です: $index" }
        moveTo(index)
    }

    /** タイムライン開始からの経過時刻へ移動する。 */
    fun seekElapsed(elapsedNanos: Long) {
        require(elapsedNanos >= 0) { "再生時刻は 0 以上でなければなりません。" }
        moveTo(indexAt(elapsedNanos))
    }

    /**
     * 指定時刻までに再生すべきイベントを順に返し、位置を進める。
     *
     * 再生中でない場合、または指定時刻が現在位置より前の場合は空列表を返す。
     */
    fun advanceTo(elapsedNanos: Long): List<RecordingEvent> {
        require(elapsedNanos >= 0) { "再生時刻は 0 以上でなければなりません。" }
        if (currentState != ReplayState.PLAYING) return emptyList()
        if (timeline.eventCount == 0) {
            currentState = ReplayState.ENDED
            return emptyList()
        }

        val target = indexAt(elapsedNanos)
        if (target <= currentIndex) return emptyList()

        val emitted = timeline.events.subList(currentIndex + 1, target + 1).toList()
        currentIndex = target
        currentState = if (isAtEnd()) ReplayState.ENDED else ReplayState.PLAYING
        return emitted
    }

    private fun moveTo(index: Int) {
        currentIndex = index
        currentState = if (isAtEnd()) ReplayState.ENDED else ReplayState.PAUSED
    }

    private fun isAtEnd(): Boolean =
        timeline.eventCount == 0 || currentIndex == timeline.eventCount - 1

    /** 指定時刻以前の最後のイベント位置を二分探索で求める。 */
    private fun indexAt(elapsedNanos: Long): Int {
        var low = 0
        var high = timeline.eventCount - 1
        var found = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (timeline.relativeNanos(timeline.events[mid]) <= elapsedNanos) {
                found = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return found
    }
}
