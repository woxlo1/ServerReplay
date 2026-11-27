package com.woxloi.serverreplay.recording.format

import com.woxloi.serverreplay.recording.session.RecordingEvent
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.util.zip.CRC32
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** RecordingFileWriter のバイト列を確認する。 */
class RecordingFileWriterTest {

    @Test
    fun `ヘッダーとレコードを書き出す`() {
        val output = ByteArrayOutputStream()
        val event = RecordingEvent(
            sequence = 1,
            timestampNanos = 123456789L,
            type = "PLAYER_JOIN",
            world = "world",
            fields = mapOf("player" to "alex"),
        )

        RecordingFileWriter(output, "session-1", 987654321L).use { it.write(event) }
        val input = DataInputStream(ByteArrayInputStream(output.toByteArray()))

        val magic = ByteArray(RecordingFormat.MAGIC.length)
        input.readFully(magic)
        assertEquals(RecordingFormat.MAGIC, String(magic, Charsets.UTF_8))
        assertEquals(RecordingFormat.VERSION, input.readInt())
        assertEquals("session-1", FormatCodec.readString(input))
        assertEquals(987654321L, input.readLong())
        assertEquals(1L, input.readLong())
        assertEquals(123456789L, input.readLong())
        assertEquals("PLAYER_JOIN", FormatCodec.readString(input))
        assertEquals("world", FormatCodec.readNullableString(input))
        assertEquals(1, input.readInt())
        assertEquals("player", FormatCodec.readString(input))
        assertEquals("alex", FormatCodec.readString(input))
        assertEquals(1L, input.readLong())
    }

    @Test
    fun `チェックサムはヘッダーとレコードを対象にする`() {
        val output = ByteArrayOutputStream()
        val event = RecordingEvent(0, 10L, "TICK")

        RecordingFileWriter(output, "session-2", 20L).use { it.write(event) }
        val bytes = output.toByteArray()
        val checksumLength = Int.SIZE_BYTES
        val footerLength = Long.SIZE_BYTES + checksumLength
        val input = DataInputStream(ByteArrayInputStream(bytes))

        input.skipBytes(bytes.size - footerLength)
        assertEquals(1L, input.readLong())
        val storedChecksum = input.readInt()

        val crc = CRC32()
        crc.update(bytes, 0, bytes.size - footerLength)
        assertEquals(crc.value.toInt(), storedChecksum)
    }

    @Test
    fun `閉じた後は書き出せない`() {
        val writer = RecordingFileWriter(ByteArrayOutputStream(), "session-3", 0L)
        writer.close()

        assertFailsWith<IllegalStateException> {
            writer.write(RecordingEvent(0, 0L, "TICK"))
        }
    }
}
