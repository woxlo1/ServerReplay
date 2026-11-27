package com.woxloi.serverreplay.command.list

import com.woxloi.serverreplay.recording.catalog.RecordingCatalogResult
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** `DirectoryRecordingCatalogSource` がコアのサーバー別一覧へ委譲することを確認する。 */
class DirectoryRecordingCatalogSourceTest {

    private lateinit var records: Path

    @BeforeTest
    fun setUp() {
        records = Files.createTempDirectory("serverreplay-catalog-source-")
    }

    @AfterTest
    fun tearDown() {
        Files.walk(records).use { paths ->
            paths.sorted(Comparator.reverseOrder()).forEach { Files.deleteIfExists(it) }
        }
    }

    @Test
    fun `サーバーIDを指定するとそのディレクトリだけを一覧する`() {
        Files.createDirectories(records.resolve("paper-1"))
        Files.createDirectories(records.resolve("velocity-1"))
        write("paper-1/a.srr", "x")
        write("velocity-1/b.srr", "y")
        write("root.srr", "z")

        val result = DirectoryRecordingCatalogSource(records).list("paper-1")

        assertTrue(result is RecordingCatalogResult.Success)
        assertEquals(listOf("a.srr"), result.entries.map { it.fileName })
    }

    @Test
    fun `サーバーIDを省略するとルート直下を一覧する`() {
        Files.createDirectories(records.resolve("paper-1"))
        write("paper-1/a.srr", "x")
        write("root.srr", "z")

        val result = DirectoryRecordingCatalogSource(records).list(null)

        assertTrue(result is RecordingCatalogResult.Success)
        assertEquals(listOf("root.srr"), result.entries.map { it.fileName })
    }

    private fun write(relative: String, content: String) {
        val target = records.resolve(relative)
        Files.createDirectories(target.parent)
        Files.write(target, content.toByteArray(Charsets.UTF_8))
    }
}
