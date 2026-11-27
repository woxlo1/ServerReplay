package com.woxloi.serverreplay.replay.file

import com.woxloi.serverreplay.recording.format.RecordingFile
import com.woxloi.serverreplay.recording.format.RecordingFileReader
import com.woxloi.serverreplay.recording.format.RecordingFileWriter
import com.woxloi.serverreplay.recording.session.RecordingEvent
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** ReplayTimeline の時刻導出と検証を確認する。 */
class ReplayTimelineTest {

    @Test
    fun `書き出したファイルから期間を導出する`() {
        val events = listOf(
            RecordingEvent(0, 100L, "PLAYER_JOIN", "smoke"),
            RecordingEvent(1, 150L, "BLOCK_BREAK", "smoke"),
            RecordingEvent(2, 300L, "PLAYER_QUIT", "smoke"),
        )

        val timeline = ReplayTimeline.from(file("session-1", 50L, events))

        assertEquals("session-1", timeline.sessionId)
        assertEquals(50L, timeline.createdAtNanos)
        assertEquals(events, timeline.events)
        assertEquals(100L, timeline.startNanos)
        assertEquals(300L, timeline.endNanos)
        assertEquals(200L, timeline.durationNanos)
        assertEquals(3, timeline.eventCount)
        assertEquals(50L, timeline.relativeNanos(events[1]))
    }

    @Test
    fun `イベントが空なら作成時刻を期間として扱う`() {
        val timeline = ReplayTimeline.from(file("empty", 42L, emptyList()))

        assertEquals(42L, timeline.startNanos)
        assertEquals(42L, timeline.endNanos)
        assertEquals(0L, timeline.durationNanos)
        assertEquals(0, timeline.eventCount)
    }

    @Test
    fun `連番の欠損を保持する`() {
        val events = listOf(
            RecordingEvent(0, 10L, "FIRST"),
            RecordingEvent(2, 20L, "THIRD"),
            RecordingEvent(5, 30L, "SIXTH"),
        )

        val timeline = ReplayTimeline.from(file("gaps", 0L, events))

        assertEquals(listOf(0L, 2L, 5L), timeline.events.map { it.sequence })
    }

    @Test
    fun `時刻が逆順なら拒否する`() {
        val events = listOf(
            RecordingEvent(0, 200L, "LATER"),
            RecordingEvent(1, 100L, "EARLIER"),
        )

        assertFailsWith<IllegalArgumentException> {
            ReplayTimeline.from(file("bad-time", 0L, events))
        }
    }

    @Test
    fun `連番が逆順なら拒否する`() {
        val events = listOf(
            RecordingEvent(1, 100L, "FIRST"),
            RecordingEvent(0, 200L, "SECOND"),
        )

        assertFailsWith<IllegalArgumentException> {
            ReplayTimeline.from(file("bad-sequence", 0L, events))
        }
    }

    @Test
    fun `元のリストを変更してもタイムラインは変わらない`() {
        val events = mutableListOf(RecordingEvent(0, 10L, "FIRST"))

        val timeline = ReplayTimeline("copy", 0L, events)
        events.clear()

        assertEquals(1, timeline.eventCount)
    }

    private fun file(sessionId: String, createdAtNanos: Long, events: List<RecordingEvent>): RecordingFile {
        val output = ByteArrayOutputStream()
        RecordingFileWriter(output, sessionId, createdAtNanos).use { writer ->
            events.forEach(writer::write)
        }
        return RecordingFileReader.read(ByteArrayInputStream(output.toByteArray()))
    }
}
