package com.woxloi.serverreplay.camera.export

import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

/** エクスポート先解決が記録ディレクトリ外と不正拡張子を拒否することを確認する。 */
class ReplayExportPathsTest {

    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `有効なファイル名を記録ディレクトリ直下へ解決する`() {
        val records = Files.createDirectories(tempDir.resolve("records"))

        val result = ReplayExportPaths.resolve(records, "cinema_01-a.camera.txt")

        assertTrue(result is ReplayExportPathResult.Success, result.toString())
        assertEquals(records.resolve("cinema_01-a.camera.txt"), result.path)
    }

    @Test
    fun `記録ディレクトリが存在しなくても解決できる`() {
        val records = tempDir.resolve("missing").resolve("records")

        val result = ReplayExportPaths.resolve(records, "cinema.camera.txt")

        assertTrue(result is ReplayExportPathResult.Success, result.toString())
        assertEquals(
            records.toAbsolutePath().normalize().resolve("cinema.camera.txt"),
            result.path,
        )
    }

    @Test
    fun `不正な名前は日本語の理由で拒否する`() {
        val records = Files.createDirectories(tempDir.resolve("records"))
        val invalidNames = listOf(
            "",
            "cinema",
            "cinema.txt",
            "cinema.camera.txt.bak",
            ".camera.txt",
            "日本語.camera.txt",
            "../cinema.camera.txt",
            "sub/cinema.camera.txt",
            "sub\\cinema.camera.txt",
            "/tmp/cinema.camera.txt",
        )

        invalidNames.forEach { name ->
            val result = ReplayExportPaths.resolve(records, name)
            assertTrue(result is ReplayExportPathResult.Failure, "拒否されませんでした: $name")
            assertTrue(result.reason.isNotBlank(), "理由がありません: $name")
        }
    }
}
