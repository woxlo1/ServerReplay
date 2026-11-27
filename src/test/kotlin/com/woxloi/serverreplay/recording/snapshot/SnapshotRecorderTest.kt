package com.woxloi.serverreplay.recording.snapshot

import com.woxloi.serverreplay.recording.session.RecordingBuffer
import com.woxloi.serverreplay.recording.session.RecordingSession
import com.woxloi.serverreplay.recording.session.RecordingSnapshot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** スナップショットの平坦化と記録を確認する。Bukkit は使用しない。 */
class SnapshotRecorderTest {

    @Test
    fun `スナップショットを平坦なフィールドとして記録する`() {
        val session = RecordingSession("test", RecordingBuffer(8), clock = { 7L }).also { it.start() }
        val recorder = SnapshotRecorder(session)

        recorder.capture(
            RecordingSnapshot(
                timestampNanos = 1_000L,
                world = "world",
                timeTicks = 6_000L,
                raining = true,
                thundering = false,
                players = listOf(
                    PlayerSnapshot("uuid-1", "Alice", 1.5, 64.0, -2.5, 90f, -10f),
                    PlayerSnapshot("uuid-2", "Bob", 0.0, 70.0, 0.0, 0f, 0f),
                ),
                entities = listOf(
                    EntitySnapshot("uuid-cow", "COW", 2.0, 65.0, 3.0, 45f, 5f),
                ),
            )
        )

        val event = session.drain(1).single()
        assertEquals(SnapshotRecorder.TYPE_SNAPSHOT, event.type)
        assertEquals("world", event.world)
        assertEquals(7L, event.timestampNanos)
        assertEquals("1000", event.fields["timestamp_nanos"])
        assertEquals("6000", event.fields["time_ticks"])
        assertEquals("true", event.fields["raining"])
        assertEquals("false", event.fields["thundering"])
        assertEquals("2", event.fields["player_count"])
        assertEquals("uuid-1", event.fields["players[0].uuid"])
        assertEquals("Alice", event.fields["players[0].name"])
        assertEquals("1.5", event.fields["players[0].x"])
        assertEquals("90.0", event.fields["players[0].yaw"])
        assertEquals("uuid-2", event.fields["players[1].uuid"])
        assertEquals("1", event.fields["entity_count"])
        assertEquals("uuid-cow", event.fields["entities[0].uuid"])
        assertEquals("COW", event.fields["entities[0].type"])
        assertEquals("65.0", event.fields["entities[0].y"])
    }

    @Test
    fun `空のワールド名とプレイヤー情報は拒否する`() {
        assertFailsWith<IllegalArgumentException> {
            RecordingSnapshot(0L, "", 0L, false, false, emptyList())
        }
        assertFailsWith<IllegalArgumentException> {
            PlayerSnapshot("", "Alice", 0.0, 0.0, 0.0, 0f, 0f)
        }
    }
}
