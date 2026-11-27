package com.woxloi.serverreplay.recording.format

import com.woxloi.serverreplay.recording.session.RecordingEvent
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** RecordingFileReader の検証とラウンドトリップを確認する。 */
class RecordingFileReaderTest {

    @Test
    fun `書き出したファイルを読み戻せる`() {
        val events = listOf(
            RecordingEvent(0, 100L, "PLAYER_JOIN", "world", mapOf("player" to "alex")),
            RecordingEvent(1, 200L, "BLOCK_BREAK", null),
            RecordingEvent(2, 300L, "SERVER_TICK", "ワールド", mapOf("tick" to "42")),
        )
        val bytes = write("session-1", 50L, events)

        val file = RecordingFileReader.read(ByteArrayInputStream(bytes))

        assertEquals("session-1", file.sessionId)
        assertEquals(50L, file.createdAtNanos)
        assertEquals(events, file.events)
    }

    @Test
    fun `識別子が不正なら拒否する`() {
        val bytes = write("session", 0L, emptyList())
        bytes[0] = 'X'.code.toByte()

        assertFailsWith<RecordingFormatException> {
            RecordingFileReader.read(ByteArrayInputStream(bytes))
        }
    }

    @Test
    fun `未対応バージョンなら拒否する`() {
        val bytes = write("session", 0L, emptyList())
        val versionOffset = RecordingFormat.MAGIC.length
        bytes[versionOffset + 3] = 2

        assertFailsWith<RecordingFormatException> {
            RecordingFileReader.read(ByteArrayInputStream(bytes))
        }
    }

    @Test
    fun `内容が破損していれば拒否する`() {
        val bytes = write("session", 0L, listOf(RecordingEvent(0, 1L, "TICK")))
        bytes[RecordingFormat.MAGIC.length + 12] = 0

        assertFailsWith<RecordingFormatException> {
            RecordingFileReader.read(ByteArrayInputStream(bytes))
        }
    }

    @Test
    fun `空の入力は拒否する`() {
        assertFailsWith<RecordingFormatException> {
            RecordingFileReader.read(ByteArrayInputStream(ByteArray(0)))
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
