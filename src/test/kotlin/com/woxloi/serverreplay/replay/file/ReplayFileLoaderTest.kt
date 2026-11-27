package com.woxloi.serverreplay.replay.file

import com.woxloi.serverreplay.recording.format.RecordingFileWriter
import com.woxloi.serverreplay.recording.format.RecordingFormatException
import com.woxloi.serverreplay.recording.session.RecordingEvent
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** ReplayFileLoader の読み込みとエラー伝播を確認する。 */
class ReplayFileLoaderTest {

    @Test
    fun `保存ファイルからタイムラインを読み込む`() {
        val bytes = write(
            sessionId = "server",
            createdAtNanos = 100L,
            events = listOf(
                RecordingEvent(0, 110L, "PLAYER_JOIN", "smoke"),
                RecordingEvent(1, 160L, "PLAYER_QUIT", "smoke"),
            ),
        )

        val timeline = ReplayFileLoader.load(ByteArrayInputStream(bytes))

        assertEquals("server", timeline.sessionId)
        assertEquals(110L, timeline.startNanos)
        assertEquals(160L, timeline.endNanos)
        assertEquals(50L, timeline.durationNanos)
        assertEquals(2, timeline.eventCount)
    }

    @Test
    fun `破損したファイルは形式例外として拒否する`() {
        val bytes = write("server", 0L, listOf(RecordingEvent(0, 10L, "TICK")))
        bytes[0] = 'X'.code.toByte()

        assertFailsWith<RecordingFormatException> {
            ReplayFileLoader.load(ByteArrayInputStream(bytes))
        }
    }

    private fun write(
        sessionId: String,
        createdAtNanos: Long,
        events: List<RecordingEvent>,
    ): ByteArray {
        val output = ByteArrayOutputStream()
        RecordingFileWriter(output, sessionId, createdAtNanos).use { writer ->
            events.forEach(writer::write)
        }
        return output.toByteArray()
    }
}
