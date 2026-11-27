package com.woxloi.serverreplay.camera.export

import com.woxloi.serverreplay.camera.plan.ReplayCameraFrame
import com.woxloi.serverreplay.camera.plan.ReplayCameraPath
import com.woxloi.serverreplay.recording.session.RecordingSnapshot
import com.woxloi.serverreplay.replay.model.ReplaySnapshotEntry
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

/** シネマティックのテキスト表現とファイル公開を確認する。 */
class ReplayCinematicExporterTest {

    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `同一入力から決定論的なテキストを生成する`() {
        val expected = buildString {
            append("SRREPLAY-CAMERA 1\n")
            append("session session_01\n")
            append("world world\n")
            append("duration-ns 1000000\n")
            append("frames 2\n")
            append("frame 0 0 1.000000 64.000000 -2.000000 0.000000 0.000000 uuid-alice Alice - world\n")
            append(
                "frame 1000000 2 3.500000 65.500000 4.250000 90.000000 -45.000000 " +
                    "uuid-entity - ZOMBIE world\n",
            )
            append("markers 2\n")
            append("marker 0 0 world\n")
            append("marker 1000000 2 world\n")
            append("END\n")
        }

        assertEquals(expected, ReplayCinematicExporter.toText(script()))
        assertEquals(expected, ReplayCinematicExporter.toText(script()))
    }

    @Test
    fun `空白とバックスラッシュをエスケープする`() {
        val escaped = script(sessionId = "a b\\c")

        val text = ReplayCinematicExporter.toText(escaped)

        assertTrue(text.contains("session a\\sb\\\\c\n"), text)
    }

    @Test
    fun `不正な文書は生成できない`() {
        val path = path()

        assertFailsWith<IllegalArgumentException> {
            ReplayCinematicScript(" ", "world", 0L, path)
        }
        assertFailsWith<IllegalArgumentException> {
            ReplayCinematicScript("a\nb", "world", 0L, path)
        }
        assertFailsWith<IllegalArgumentException> {
            ReplayCinematicScript("session", "world", -1L, path)
        }
        assertFailsWith<IllegalArgumentException> {
            ReplayCinematicScript("session", "world", 0L, path, schemaVersion = 2)
        }
    }

    @Test
    fun `エクスポートは検証済みファイルへ決定論的に書き出す`() {
        val records = Files.createDirectories(tempDir.resolve("records"))

        val first = ReplayCinematicExporter.export(script(), records, "cinema_01.camera.txt")

        assertTrue(first is ReplayExportResult.Success, first.toString())
        assertEquals("cinema_01.camera.txt", first.path.fileName.toString())
        val expected = ReplayCinematicExporter.toText(script())
        assertEquals(expected, String(Files.readAllBytes(first.path), StandardCharsets.UTF_8))

        val second = ReplayCinematicExporter.export(script(), records, "cinema_01.camera.txt")
        assertTrue(second is ReplayExportResult.Success, second.toString())
        assertEquals(expected, String(Files.readAllBytes(second.path), StandardCharsets.UTF_8))
    }

    @Test
    fun `不正なエクスポート先は拒否してファイルを作らない`() {
        val records = Files.createDirectories(tempDir.resolve("records"))

        listOf("../escape.camera.txt", "escape.txt", "sub/escape.camera.txt", "）.camera.txt")
            .forEach { name ->
                val result = ReplayCinematicExporter.export(script(), records, name)
                assertTrue(result is ReplayExportResult.Failure, "拒否されませんでした: $name")
                assertTrue(result.reason.isNotBlank())
            }
        assertEquals(0L, Files.list(records).use { it.count() })
    }

    private fun script(sessionId: String = "session_01"): ReplayCinematicScript = ReplayCinematicScript(
        sessionId = sessionId,
        world = "world",
        durationNanos = MILLIS,
        path = path(),
        markers = listOf(
            marker(0L, 0L),
            marker(MILLIS, 2L),
        ),
    )

    private fun path(): ReplayCameraPath = ReplayCameraPath(
        listOf(
            ReplayCameraFrame(
                0L, 0L, 1.0, 64.0, -2.0, 0f, 0f,
                "uuid-alice", "Alice", null, "world",
            ),
            ReplayCameraFrame(
                MILLIS, 2L, 3.5, 65.5, 4.25, 90f, -45f,
                "uuid-entity", null, "ZOMBIE", "world",
            ),
        ),
    )

    private fun marker(elapsedNanos: Long, sequence: Long): ReplaySnapshotEntry = ReplaySnapshotEntry(
        elapsedNanos,
        sequence,
        RecordingSnapshot(elapsedNanos, "world", elapsedNanos / MILLIS, false, false, emptyList()),
    )

    private companion object {
        const val MILLIS = 1_000_000L
    }
}
