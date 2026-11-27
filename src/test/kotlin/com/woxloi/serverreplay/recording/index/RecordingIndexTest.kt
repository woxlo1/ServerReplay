package com.woxloi.serverreplay.recording.index

import com.woxloi.serverreplay.recording.format.RecordingFileWriter
import com.woxloi.serverreplay.recording.session.RecordingEvent
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.sql.DriverManager
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** SQLite 記録インデックスの再構築と検索を確認する。 */
class RecordingIndexTest {

    private lateinit var root: Path

    @BeforeTest
    fun setUp() {
        root = Files.createTempDirectory("serverreplay-index-")
    }

    @AfterTest
    fun tearDown() {
        Files.walk(root).use { paths ->
            paths.sorted(Comparator.reverseOrder()).forEach { Files.deleteIfExists(it) }
        }
    }

    @Test
    fun `再構築後に対象の種別とフィールドを検索できる`() {
        val records = directory("records")
        writeRecording(
            records,
            "server.srr",
            listOf(
                event(1, "PLAYER_JOIN", "world", mapOf("player" to "Alex", "note" to "こんにちは")),
                event(2, "BLOCK_BREAK", "world", mapOf("player" to "Steve", "block" to "STONE")),
            ),
        )

        val rebuild = RecordingIndex.rebuild(records)
        assertTrue(rebuild is RecordingIndexRebuildResult.Success)
        assertEquals(1, rebuild.indexedFiles)
        assertEquals(2, rebuild.indexedEvents)

        val byPlayer = RecordingIndex.search(records, "alex")
        assertTrue(byPlayer is RecordingIndexSearchResult.Success)
        assertEquals(1, byPlayer.hits.size)
        val hit = byPlayer.hits.single()
        assertEquals("server.srr", hit.fileName)
        assertEquals(1L, hit.sequence)
        assertEquals("PLAYER_JOIN", hit.type)
        assertEquals("world", hit.world)
        assertEquals("Alex", hit.matchedText)
        assertFalse(hit.toString().contains(root.toString()))

        val byType = RecordingIndex.search(records, "block_break")
        assertTrue(byType is RecordingIndexSearchResult.Success)
        assertEquals(2L, byType.hits.single().sequence)

        val byJapanese = RecordingIndex.search(records, "にち")
        assertTrue(byJapanese is RecordingIndexSearchResult.Success)
        assertEquals("こんにちは", byJapanese.hits.single().matchedText)
    }

    @Test
    fun `検索結果は上限を超えた場合に先頭部分と切り詰めを返す`() {
        val records = directory("records")
        writeRecording(
            records,
            "server.srr",
            (1..3).map { event(it.toLong(), "HIT", "world", mapOf("index" to it.toString())) },
        )
        assertTrue(RecordingIndex.rebuild(records) is RecordingIndexRebuildResult.Success)

        val result = RecordingIndex.search(records, "hit", 2)
        assertTrue(result is RecordingIndexSearchResult.Success)
        assertEquals(2, result.hits.size)
        assertTrue(result.truncated)
        assertEquals(listOf(1L, 2L), result.hits.map { it.sequence })

        val exact = RecordingIndex.search(records, "hit", 3)
        assertTrue(exact is RecordingIndexSearchResult.Success)
        assertFalse(exact.truncated)
        assertEquals(listOf(1L, 2L, 3L), exact.hits.map { it.sequence })
    }

    @Test
    fun `サーバー別のインデックスは対象ディレクトリだけを読む`() {
        val records = directory("records")
        val alpha = Files.createDirectory(records.resolve("alpha"))
        val beta = Files.createDirectory(records.resolve("beta"))
        writeRecording(alpha, "alpha.srr", listOf(event(1, "TEST", "world", mapOf("value" to "alpha-only"))))
        writeRecording(beta, "beta.srr", listOf(event(1, "TEST", "world", mapOf("value" to "beta-only"))))

        val rebuild = RecordingIndex.rebuild(records, "alpha")
        assertTrue(rebuild is RecordingIndexRebuildResult.Success)
        assertEquals(1, rebuild.indexedFiles)

        val alphaHit = RecordingIndex.search(records, "alpha-only", serverId = "alpha")
        assertTrue(alphaHit is RecordingIndexSearchResult.Success)
        assertEquals("alpha.srr", alphaHit.hits.single().fileName)

        val betaHit = RecordingIndex.search(records, "beta-only", serverId = "alpha")
        assertTrue(betaHit is RecordingIndexSearchResult.Success)
        assertTrue(betaHit.hits.isEmpty())

        assertTrue(Files.exists(alpha.resolve(RecordingIndexLimits.INDEX_FILE_NAME)))
        assertFalse(Files.exists(beta.resolve(RecordingIndexLimits.INDEX_FILE_NAME)))
        assertFalse(Files.exists(records.resolve(RecordingIndexLimits.INDEX_FILE_NAME)))
    }

    @Test
    fun `不正な検索語とサーバーIDを拒否する`() {
        val records = directory("records")

        assertEquals(RecordingIndexSearchResult.InvalidQuery, RecordingIndex.search(records, " "))
        assertEquals(
            RecordingIndexSearchResult.InvalidQuery,
            RecordingIndex.search(records, "a".repeat(RecordingIndexLimits.MAX_QUERY_LENGTH + 1)),
        )
        assertEquals(RecordingIndexSearchResult.InvalidQuery, RecordingIndex.search(records, "a", 0))
        assertEquals(
            RecordingIndexSearchResult.InvalidQuery,
            RecordingIndex.search(records, "a", RecordingIndexLimits.MAX_RESULT_LIMIT + 1),
        )
        assertEquals(
            RecordingIndexRebuildResult.InvalidServerId,
            RecordingIndex.rebuild(records, "../bad"),
        )
        assertEquals(
            RecordingIndexSearchResult.InvalidServerId,
            RecordingIndex.search(records, "a", serverId = "../bad"),
        )
    }

    @Test
    fun `存在しないディレクトリと未構築のインデックスを拒否する`() {
        val missing = root.resolve("missing")
        assertEquals(RecordingIndexRebuildResult.DirectoryMissing, RecordingIndex.rebuild(missing))
        assertEquals(RecordingIndexSearchResult.DirectoryMissing, RecordingIndex.search(missing, "a"))

        val empty = directory("empty")
        assertEquals(RecordingIndexSearchResult.IndexMissing, RecordingIndex.search(empty, "a"))
    }

    @Test
    fun `破損した記録ファイルがある場合はインデックスを公開しない`() {
        val records = directory("records")
        Files.write(records.resolve("bad.srr"), "not a recording".toByteArray(StandardCharsets.UTF_8))

        assertEquals(RecordingIndexRebuildResult.InvalidRecordingFormat, RecordingIndex.rebuild(records))
        assertFalse(Files.exists(records.resolve(RecordingIndexLimits.INDEX_FILE_NAME)))
        assertTrue(temporaryFiles(records).isEmpty())
    }

    @Test
    fun `再構築は古いインデックスの項目を残さない`() {
        val records = directory("records")
        writeRecording(records, "old.srr", listOf(event(1, "TEST", "world", mapOf("value" to "oldvalue"))))
        assertTrue(RecordingIndex.rebuild(records) is RecordingIndexRebuildResult.Success)

        Files.delete(records.resolve("old.srr"))
        writeRecording(records, "new.srr", listOf(event(1, "TEST", "world", mapOf("value" to "newvalue"))))
        assertTrue(RecordingIndex.rebuild(records) is RecordingIndexRebuildResult.Success)

        val stale = RecordingIndex.search(records, "oldvalue")
        assertTrue(stale is RecordingIndexSearchResult.Success)
        assertTrue(stale.hits.isEmpty())

        val fresh = RecordingIndex.search(records, "newvalue")
        assertTrue(fresh is RecordingIndexSearchResult.Success)
        assertEquals("new.srr", fresh.hits.single().fileName)
        assertTrue(temporaryFiles(records).isEmpty())
    }

    @Test
    fun `スキーマが不一致のインデックスを拒否する`() {
        val records = directory("records")
        Class.forName("org.sqlite.JDBC")
        DriverManager.getConnection("jdbc:sqlite:${records.resolve(RecordingIndexLimits.INDEX_FILE_NAME)}").use { connection ->
            connection.createStatement().use { statement ->
                statement.execute("CREATE TABLE meta (key TEXT PRIMARY KEY, value TEXT NOT NULL)")
                statement.execute("INSERT INTO meta (key, value) VALUES ('schema_version', '2')")
            }
        }

        assertEquals(
            RecordingIndexSearchResult.SchemaMismatch,
            RecordingIndex.search(records, "a"),
        )
    }

    @Test
    fun `検索語のワイルドカードは文字として扱う`() {
        val records = directory("records")
        writeRecording(
            records,
            "server.srr",
            listOf(
                event(1, "TEST", "world", mapOf("percent" to "100%")),
                event(2, "TEST", "world", mapOf("underscore" to "a_b")),
            ),
        )
        assertTrue(RecordingIndex.rebuild(records) is RecordingIndexRebuildResult.Success)

        val percent = RecordingIndex.search(records, "%")
        assertTrue(percent is RecordingIndexSearchResult.Success)
        assertEquals(1L, percent.hits.single().sequence)

        val underscore = RecordingIndex.search(records, "_")
        assertTrue(underscore is RecordingIndexSearchResult.Success)
        assertEquals(2L, underscore.hits.single().sequence)
    }

    @Test
    fun `長いテキストは先頭だけを索引する`() {
        val records = directory("records")
        val longValue = "A".repeat(RecordingIndexLimits.MAX_TEXT_LENGTH) + "NEEDLE"
        writeRecording(records, "server.srr", listOf(event(1, "TEST", "world", mapOf("value" to longValue))))

        assertTrue(RecordingIndex.rebuild(records) is RecordingIndexRebuildResult.Success)

        val prefix = RecordingIndex.search(records, "AAA")
        assertTrue(prefix is RecordingIndexSearchResult.Success)
        assertEquals(RecordingIndexLimits.MAX_TEXT_LENGTH, prefix.hits.single().matchedText.length)

        val suffix = RecordingIndex.search(records, "needle")
        assertTrue(suffix is RecordingIndexSearchResult.Success)
        assertTrue(suffix.hits.isEmpty())
    }

    private fun directory(name: String): Path = Files.createDirectory(root.resolve(name))

    private fun temporaryFiles(directory: Path): List<String> = Files.list(directory).use { stream ->
        stream.filter { it.fileName.toString().startsWith(".recordings-") }
            .map { it.fileName.toString() }
            .toList()
    }

    private fun writeRecording(
        directory: Path,
        fileName: String,
        events: List<RecordingEvent>,
    ) {
        Files.newOutputStream(directory.resolve(fileName)).use { output ->
            RecordingFileWriter(output, "session-1", 1_000L).use { writer ->
                events.forEach { writer.write(it) }
            }
        }
    }

    private fun event(
        sequence: Long,
        type: String,
        world: String,
        fields: Map<String, String>,
    ) = RecordingEvent(
        sequence = sequence,
        timestampNanos = 1_000L + sequence,
        type = type,
        world = world,
        fields = fields,
    )
}
