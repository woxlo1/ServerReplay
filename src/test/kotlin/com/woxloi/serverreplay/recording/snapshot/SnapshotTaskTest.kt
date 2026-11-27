package com.woxloi.serverreplay.recording.snapshot

import com.woxloi.serverreplay.recording.session.RecordingBuffer
import com.woxloi.serverreplay.recording.session.RecordingSession
import com.woxloi.serverreplay.recording.session.RecordingSnapshot
import kotlin.test.Test
import kotlin.test.assertEquals

/** SnapshotTask が取得元の結果を記録へ渡すことを確認する。Bukkit サーバーは使用しない。 */
class SnapshotTaskTest {

    @Test
    fun `取得できない場合は何も記録しない`() {
        val session = startedSession()
        val task = SnapshotTask({ null }, SnapshotRecorder(session))

        task.run()

        assertEquals(0, session.bufferedCount())
    }

    @Test
    fun `取得したスナップショットを記録する`() {
        val session = startedSession()
        val snapshot = RecordingSnapshot(
            timestampNanos = 1L,
            world = "world",
            timeTicks = 100L,
            raining = false,
            thundering = false,
            players = emptyList(),
        )
        val task = SnapshotTask({ snapshot }, SnapshotRecorder(session))

        task.run()

        assertEquals(SnapshotRecorder.TYPE_SNAPSHOT, session.drain(1).single().type)
    }

    private fun startedSession() =
        RecordingSession("test", RecordingBuffer(4), clock = { 5L }).also { it.start() }
}
