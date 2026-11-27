package com.woxloi.serverreplay.recording.snapshot

import com.woxloi.serverreplay.recording.session.RecordingSession
import com.woxloi.serverreplay.recording.session.RecordingSnapshot

/** [RecordingSnapshot] を `SNAPSHOT` イベントとして記録セッションへ渡す。 */
class SnapshotRecorder(private val session: RecordingSession) {

    fun capture(snapshot: RecordingSnapshot) {
        session.record(
            type = TYPE_SNAPSHOT,
            world = snapshot.world,
            fields = snapshot.toFields(),
        )
    }

    companion object {
        const val TYPE_SNAPSHOT = "SNAPSHOT"
    }
}
