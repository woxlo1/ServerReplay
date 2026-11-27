package com.woxloi.serverreplay.replay.model

import com.woxloi.serverreplay.recording.session.RecordingEvent
import com.woxloi.serverreplay.recording.session.RecordingSnapshot

/**
 * ある再生時刻までに発生したイベントと、その時点のスナップショット。
 *
 * サーバー状態は保持せず、再生コアが返す不変な結果だけを保持する。
 */
class ReplayFrame(
    elapsedNanos: Long,
    events: List<RecordingEvent>,
    snapshot: RecordingSnapshot?,
) {
    /** フレームに対応するタイムライン開始からの経過時刻（ナノ秒）。 */
    val elapsedNanos: Long = elapsedNanos

    /** この時刻までに新たに再生すべきイベント。 */
    val events: List<RecordingEvent> = events.toList()

    /** この時点以前で最新のスナップショット。存在しない場合は null。 */
    val snapshot: RecordingSnapshot? = snapshot

    init {
        require(elapsedNanos >= 0) { "フレームの経過時刻は 0 以上でなければなりません。" }
    }
}
