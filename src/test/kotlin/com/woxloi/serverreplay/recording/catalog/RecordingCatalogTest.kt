package com.woxloi.serverreplay.recording.catalog

import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

/** RecordingCatalog の上限付き一覧と安全な絞り込みを確認する。 */
class RecordingCatalogTest {

    @field:TempDir
    lateinit var directory: File

    private val records: Path get() = directory.toPath().resolve("records")

    @Test
    fun `空のディレクトリは空の一覧を返す`() {
        Files.createDirectories(records)

        val result = RecordingCatalog.list(records)

        assertTrue(result is RecordingCatalogResult.Success)
        assertTrue(result.entries.isEmpty())
        assertFalse(result.truncated)
    }

    @Test
    fun `存在しないディレクトリは欠落を返す`() {
        assertEquals(RecordingCatalogResult.DirectoryMissing, RecordingCatalog.list(records))
    }

    @Test
    fun `固定形式のファイルだけをファイル名順に返す`() {
        Files.createDirectories(records)
        write("zeta.srr", "123")
        write("alpha.srr", "1")
        write("notes.txt", "ignored")
        write("alpha.srr.sha256", "manifest")
        Files.createDirectories(records.resolve("folder.srr"))

        val result = RecordingCatalog.list(records)

        assertTrue(result is RecordingCatalogResult.Success)
        assertEquals(listOf("alpha.srr", "zeta.srr"), result.entries.map { it.fileName })
        assertFalse(result.truncated)
    }

    @Test
    fun `ファイルサイズをバイト数で返す`() {
        Files.createDirectories(records)
        write("server.srr", "abcde")

        val result = RecordingCatalog.list(records)

        assertTrue(result is RecordingCatalogResult.Success)
        assertEquals(5L, result.entries.single().sizeBytes)
    }

    @Test
    fun `マニフェストの有無だけを返す`() {
        Files.createDirectories(records)
        write("with.srr", "a")
        write("with.srr.sha256", "invalid manifest is still present")
        write("without.srr", "b")

        val result = RecordingCatalog.list(records)

        assertTrue(result is RecordingCatalogResult.Success)
        val byName = result.entries.associateBy { it.fileName }
        assertTrue(byName.getValue("with.srr").manifestPresent)
        assertFalse(byName.getValue("without.srr").manifestPresent)
    }

    @Test
    fun `上限を超える場合は辞書順の先頭部分だけを返す`() {
        Files.createDirectories(records)
        for (index in 0..RecordingCatalogLimits.MAX_ENTRIES) {
            write("f%04d.srr".format(index), "x")
        }

        val result = RecordingCatalog.list(records)

        assertTrue(result is RecordingCatalogResult.Success)
        assertTrue(result.truncated)
        assertEquals(RecordingCatalogLimits.MAX_ENTRIES, result.entries.size)
        assertEquals("f0000.srr", result.entries.first().fileName)
        assertEquals("f1023.srr", result.entries.last().fileName)
    }

    @Test
    fun `上限ちょうどでは切り詰めない`() {
        Files.createDirectories(records)
        repeat(RecordingCatalogLimits.MAX_ENTRIES) { index ->
            write("f%04d.srr".format(index), "x")
        }

        val result = RecordingCatalog.list(records)

        assertTrue(result is RecordingCatalogResult.Success)
        assertFalse(result.truncated)
        assertEquals(RecordingCatalogLimits.MAX_ENTRIES, result.entries.size)
    }

    @Test
    fun `返す情報に絶対パスを含まない`() {
        Files.createDirectories(records)
        write("server.srr", "x")

        val result = RecordingCatalog.list(records)

        assertTrue(result is RecordingCatalogResult.Success)
        val fileName = result.entries.single().fileName
        assertFalse(fileName.contains('/'))
        assertFalse(fileName.contains('\\'))
        assertFalse(fileName.startsWith(records.toString()))
    }

    @Test
    fun `ルート配下のサブディレクトリは再帰探索しない`() {
        Files.createDirectories(records)
        Files.createDirectories(records.resolve("nested"))
        write("nested/hidden.srr", "x")
        write("visible.srr", "y")

        val result = RecordingCatalog.list(records)

        assertTrue(result is RecordingCatalogResult.Success)
        assertEquals(listOf("visible.srr"), result.entries.map { it.fileName })
    }

    @Test
    fun `サーバーIDを指定するとその配下だけを一覧する`() {
        Files.createDirectories(records.resolve("paper-1"))
        Files.createDirectories(records.resolve("velocity-1"))
        write("paper-1/b.srr", "x")
        write("paper-1/a.srr", "yy")
        write("velocity-1/c.srr", "z")
        write("root.srr", "r")

        val result = RecordingCatalog.list(records, "paper-1")

        assertTrue(result is RecordingCatalogResult.Success)
        assertEquals(listOf("a.srr", "b.srr"), result.entries.map { it.fileName })
        assertEquals(2L, result.entries.first { it.fileName == "a.srr" }.sizeBytes)
        assertFalse(result.truncated)
    }

    @Test
    fun `存在しないサーバーディレクトリは欠落を返す`() {
        Files.createDirectories(records)

        assertEquals(
            RecordingCatalogResult.DirectoryMissing,
            RecordingCatalog.list(records, "missing-server"),
        )
    }

    @Test
    fun `不正なサーバーIDは一覧を拒否する`() {
        Files.createDirectories(records)
        write("server.srr", "x")

        for (serverId in listOf("", "../outside", "a/b", "a.b", "サーバー")) {
            assertEquals(
                RecordingCatalogResult.InvalidServerId,
                RecordingCatalog.list(records, serverId),
                "受け付けてはいけないサーバー ID: $serverId",
            )
        }
    }

    @Test
    fun `サーバーIDと同名の通常ファイルはパス拒否を返す`() {
        Files.createDirectories(records)
        write("paper-1", "not a directory")

        assertEquals(
            RecordingCatalogResult.PathRejected,
            RecordingCatalog.list(records, "paper-1"),
        )
    }

    private fun write(relative: String, content: String) {
        Files.write(records.resolve(relative), content.toByteArray(StandardCharsets.UTF_8))
    }
}
