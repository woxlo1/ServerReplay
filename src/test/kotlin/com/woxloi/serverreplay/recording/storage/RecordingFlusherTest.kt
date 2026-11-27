package com.woxloi.serverreplay.recording.storage

import com.woxloi.serverreplay.recording.format.RecordingFileReader
import com.woxloi.serverreplay.recording.session.RecordingBuffer
import com.woxloi.serverreplay.recording.session.RecordingEvent
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

/** RecordingFlusher の排水と保存を確認する。 */
class RecordingFlusherTest {

    @field:TempDir
    lateinit var directory: File

    @Test
    fun `バッファを排水してファイルへ書き出す`() {
        val events = (0..5L).map {
            RecordingEvent(it, it * 10, "TICK", null, mapOf("index" to "$it"))
        }
        val buffer = RecordingBuffer(16)
        events.forEach(buffer::offer)
        val storage = RecordingStorage(directory, "flush-session")
        storage.start(1L)
        val flusher = RecordingFlusher(buffer, storage, batchSize = 2)

        val written = flusher.flush()
        storage.close()

        assertEquals(events.size, written)
        assertTrue(buffer.isEmpty())
        val file = RecordingFileReader.read(Files.newInputStream(storage.completedFile()))
        assertEquals(events, file.events)
    }

    @Test
    fun `空のバッファでは何も書かない`() {
        val storage = RecordingStorage(directory, "empty-session")
        storage.start(0L)

        assertEquals(0, RecordingFlusher(RecordingBuffer(4), storage).flush())
        storage.close()

        val file = RecordingFileReader.read(Files.newInputStream(storage.completedFile()))
        assertTrue(file.events.isEmpty())
    }

    @Test
    fun `不正な排水件数は拒否する`() {
        assertFailsWith<IllegalArgumentException> {
            RecordingFlusher(RecordingBuffer(4), RecordingStorage(directory, "invalid"), 0)
        }
    }
}
