package com.woxloi.serverreplay.command

import com.woxloi.serverreplay.camera.ReplayCameraFrame
import com.woxloi.serverreplay.camera.ReplayCameraPath
import com.woxloi.serverreplay.camera.ReplayCinematicScript
import com.woxloi.serverreplay.camera.ReplayExportResult
import org.junit.jupiter.api.io.TempDir
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** シネマティック書き込み境界が検証済みパスだけへ書くことを確認する。 */
class ReplayFileCinematicExportTargetTest {

    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `記録ディレクトリ直下へテキストを書き出す`() {
        val records = Files.createDirectories(tempDir.resolve("records"))
        val target = ReplayFileCinematicExportTarget(records)

        val result = target.export(script(), "cinema.camera.txt")

        assertTrue(result is ReplayExportResult.Success, result.toString())
        val text = String(Files.readAllBytes(result.path), StandardCharsets.UTF_8)
        assertTrue(text.startsWith("SRREPLAY-CAMERA 1\n"))
        assertTrue(text.endsWith("END\n"))
    }

    @Test
    fun `不正なファイル名は拒否してファイルを作らない`() {
        val records = Files.createDirectories(tempDir.resolve("records"))
        val target = ReplayFileCinematicExportTarget(records)

        val result = target.export(script(), "../escape.camera.txt")

        assertTrue(result is ReplayExportResult.Failure, result.toString())
        assertTrue(result.reason.isNotBlank())
        assertEquals(0L, Files.list(records).use { it.count() })
    }

    private fun script(): ReplayCinematicScript {
        val path = ReplayCameraPath(
            listOf(
                ReplayCameraFrame(
                    0L,
                    0L,
                    1.0,
                    64.0,
                    -2.0,
                    0f,
                    0f,
                    "uuid-alice",
                    "Alice",
                    null,
                    "world",
                ),
            ),
        )
        return ReplayCinematicScript("server", "world", 1_000_000L, path)
    }
}
