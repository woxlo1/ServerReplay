package com.woxloi.serverreplay.recording.storage

import com.woxloi.serverreplay.recording.format.RecordingFileReader
import com.woxloi.serverreplay.recording.session.RecordingEvent
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

/** RecordingStorage のファイル公開と検証を確認する。 */
class RecordingStorageTest {

    @field:TempDir
    lateinit var directory: File

    @Test
    fun `書き出したイベントを完成ファイルから読み戻せる`() {
        val events = listOf(
            RecordingEvent(0, 10L, "PLAYER_JOIN", "world", mapOf("player" to "alex")),
            RecordingEvent(1, 20L, "BLOCK_BREAK", null),
        )
        val storage = RecordingStorage(directory, "session-1")

        storage.start(5L)
        storage.append(events)
        storage.close()

        val completed = storage.completedFile()
        assertTrue(Files.exists(completed))
        assertFalse(Files.exists(temporaryPath("session-1")))
        val file = RecordingFileReader.read(Files.newInputStream(completed))
        assertEquals("session-1", file.sessionId)
        assertEquals(5L, file.createdAtNanos)
        assertEquals(events, file.events)
    }

    @Test
    fun `不正なセッション ID は拒否する`() {
        assertFailsWith<IllegalArgumentException> { RecordingStorage(directory, "../evil") }
        assertFailsWith<IllegalArgumentException> { RecordingStorage(directory, "a/b") }
    }

    @Test
    fun `開始せずに閉じてもファイルを作らない`() {
        val storage = RecordingStorage(directory, "session-2")
        storage.close()

        assertFalse(Files.exists(storage.completedFile()))
    }

    @Test
    fun `閉じた後は追加できない`() {
        val storage = RecordingStorage(directory, "session-3")
        storage.start(0L)
        storage.close()

        assertFailsWith<IllegalStateException> {
            storage.append(listOf(RecordingEvent(0, 0L, "TICK")))
        }
    }

    private fun temporaryPath(sessionId: String): Path =
        directory.toPath().resolve(".$sessionId.srr.tmp")
}
