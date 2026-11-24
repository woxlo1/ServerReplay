package com.woxloi.serverreplay.recording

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
