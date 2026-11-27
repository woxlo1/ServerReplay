package com.woxloi.serverreplay.replay.model

import com.woxloi.serverreplay.recording.session.RecordingSnapshot

/**
 * 再生タイムライン上のスナップショット 1 件。
 *
 * 時刻はタイムライン開始からの経過時間で保持し、連番は元のイベントを特定するために使う。
 */
data class ReplaySnapshotEntry(
    /** タイムライン開始からの経過時刻（ナノ秒）。 */
    val elapsedNanos: Long,

    /** スナップショットイベントの連番。 */
    val sequence: Long,

    /** 復元済みの不変スナップショット。 */
    val snapshot: RecordingSnapshot,
) {
    init {
        require(elapsedNanos >= 0) { "スナップショットの経過時刻は 0 以上でなければなりません。" }
        require(sequence >= 0) { "スナップショットの連番は 0 以上でなければなりません。" }
    }
}
