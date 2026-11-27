package com.woxloi.serverreplay.command.export

import com.woxloi.serverreplay.recording.format.RecordingFileWriter
import com.woxloi.serverreplay.recording.session.RecordingEvent
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

/** カメラエクスポート用ファイル読み込み境界の検証。 */
class ReplayFileCameraSessionSourceTest {

    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `記録ディレクトリ内のファイルからエクスポート用セッションを読み込む`() {
        val records = Files.createDirectories(tempDir.resolve("records"))
        writeValidFile(records, "server.srr")

        val result = ReplayFileCameraSessionSource(records).load("server.srr")

        assertTrue(result is CameraSessionResult.Success)
        assertEquals(2, result.session.timeline.eventCount)
    }

    @Test
    fun `不正なファイル名とディレクトリ外の名前は拒否する`() {
        val records = Files.createDirectories(tempDir.resolve("records"))
        writeValidFile(records, "server.srr")
        val source = ReplayFileCameraSessionSource(records)

        assertEquals(CameraSessionResult.PathRejected, source.load("../server.srr"))
        assertEquals(CameraSessionResult.PathRejected, source.load("server.txt"))
        assertEquals(CameraSessionResult.PathRejected, source.load("a/b.srr"))
    }

    @Test
    fun `存在しないファイルと破損ファイルは読み込み失敗として分類する`() {
        val records = Files.createDirectories(tempDir.resolve("records"))
        writeValidFile(records, "server.srr")
        val broken = records.resolve("broken.srr")
        val bytes = Files.readAllBytes(records.resolve("server.srr"))
        bytes[0] = 'X'.code.toByte()
        Files.write(broken, bytes)
        val source = ReplayFileCameraSessionSource(records)

        assertEquals(CameraSessionResult.ReadFailed, source.load("missing.srr"))
        assertEquals(CameraSessionResult.ReadFailed, source.load("broken.srr"))
    }

    private fun writeValidFile(records: Path, name: String) {
        records.resolve(name).toFile().outputStream().use { output ->
            RecordingFileWriter(output, "server", 100L).use { writer ->
                writer.write(RecordingEvent(0L, 110L, "PLAYER_JOIN", "smoke"))
                writer.write(RecordingEvent(1L, 160L, "PLAYER_QUIT", "smoke"))
            }
        }
    }
}
