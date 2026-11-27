package com.woxloi.serverreplay.replay.file

import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

/** ReplayPaths のファイル名検証と解決先を確認する。 */
class ReplayPathsTest {

    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `有効なファイル名を記録ディレクトリ直下へ解決する`() {
        val records = Files.createDirectories(tempDir.resolve("records"))

        val path = successPath(ReplayPaths.resolve(records, "server_01-a.srr"))

        assertEquals(records.resolve("server_01-a.srr"), path)
    }

    @Test
    fun `記録ディレクトリが存在しなくても解決できる`() {
        val records = tempDir.resolve("missing").resolve("records")

        val path = successPath(ReplayPaths.resolve(records, "server.srr"))

        assertEquals(records.toAbsolutePath().normalize().resolve("server.srr"), path)
    }

    @Test
    fun `不正なファイル名は日本語の理由で拒否する`() {
        val records = Files.createDirectories(tempDir.resolve("records"))
        val invalidNames = listOf(
            "",
            "server",
            "server.txt",
            ".srr",
            "日本語.srr",
            "../server.srr",
            "sub/server.srr",
            "sub\\server.srr",
            "/tmp/server.srr",
        )

        invalidNames.forEach { name ->
            val result = ReplayPaths.resolve(records, name)
            assertTrue(result is ReplayPathResult.Failure, "拒否されませんでした: $name")
            assertTrue(result.reason.isNotBlank(), "理由がありません: $name")
        }
    }

    private fun successPath(result: ReplayPathResult): Path {
        assertTrue(result is ReplayPathResult.Success, result.toString())
        return result.path
    }
}
