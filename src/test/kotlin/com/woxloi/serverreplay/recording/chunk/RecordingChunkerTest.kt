package com.woxloi.serverreplay.recording.chunk

import com.woxloi.serverreplay.recording.format.RecordingFileReader
import com.woxloi.serverreplay.recording.format.RecordingFileWriter
import com.woxloi.serverreplay.recording.session.RecordingEvent
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** 記録のチャンク分割、一覧検証、再結合を確認する。 */
class RecordingChunkerTest {

    private lateinit var root: Path
    private lateinit var sourceDir: Path
    private lateinit var targetDir: Path

    @BeforeTest
    fun setUp() {
        root = Files.createTempDirectory("serverreplay-chunker-")
        sourceDir = Files.createDirectory(root.resolve("source"))
        targetDir = Files.createDirectory(root.resolve("target"))
    }

    @AfterTest
    fun tearDown() {
        Files.walk(root).use { paths ->
            paths.sorted(Comparator.reverseOrder()).forEach { Files.deleteIfExists(it) }
        }
    }

    @Test
    fun `イベント数で分割し各チャンクを形式v1として読み込める`() {
        val source = writeSource("server.srr", 7)

        val result = RecordingChunker.split(sourceDir, source.fileName.toString(), targetDir, 3)

        assertTrue(result is ChunkSplitResult.Success)
        val manifest = result.manifest
        assertEquals(7, manifest.totalEvents)
        assertEquals(listOf(3, 3, 1), manifest.chunks.map { it.eventCount })
        assertEquals(
            listOf("server.chunk-0001.srr", "server.chunk-0002.srr", "server.chunk-0003.srr"),
            manifest.chunks.map { it.fileName },
        )
        assertEquals((0L..6L).toList(), manifest.chunks.flatMap { chunk ->
            RecordingFileReader.read(Files.newInputStream(targetDir.resolve(chunk.fileName))).events.map { it.sequence }
        })
    }

    @Test
    fun `一覧に元ファイル名とセッション情報だけを保持する`() {
        writeSource("server.srr", 4)

        val result = RecordingChunker.split(sourceDir, "server.srr", targetDir, 2)

        assertTrue(result is ChunkSplitResult.Success)
        val manifest = result.manifest
        assertEquals("server.srr", manifest.sourceFileName)
        assertEquals("session-1", manifest.sessionId)
        assertEquals("server.chunks.txt", manifest.manifestFileName)
        assertFalse(manifest.toString().contains(root.toString()))
        val text = String(Files.readAllBytes(targetDir.resolve(manifest.manifestFileName)), StandardCharsets.UTF_8)
        assertTrue(text.startsWith("version=1\nsource=server.srr\nsession=session-1\n"))
        assertEquals(6 + manifest.chunks.size, text.dropLast(1).lines().size)
    }

    @Test
    fun `正しいチャンク一覧を検証できる`() {
        writeSource("server.srr", 5)

        val split = RecordingChunker.split(sourceDir, "server.srr", targetDir, 2)
        assertTrue(split is ChunkSplitResult.Success)

        val verified = RecordingChunker.verify(targetDir, "server.chunks.txt")

        assertEquals(ChunkVerification.Verified(split.manifest), verified)
    }

    @Test
    fun `改ざんしたチャンクはダイジェスト不一致として拒否する`() {
        writeSource("server.srr", 3)
        val split = RecordingChunker.split(sourceDir, "server.srr", targetDir, 2)
        assertTrue(split is ChunkSplitResult.Success)

        val chunk = targetDir.resolve(split.manifest.chunks.first().fileName)
        val bytes = Files.readAllBytes(chunk)
        bytes[bytes.lastIndex] = (bytes[bytes.lastIndex].toInt() xor 0x01).toByte()
        Files.write(chunk, bytes)

        assertEquals(ChunkVerification.DigestMismatch(split.manifest.chunks.first().fileName), RecordingChunker.verify(targetDir, "server.chunks.txt"))
    }

    @Test
    fun `チャンクの欠落を拒否する`() {
        writeSource("server.srr", 3)
        val split = RecordingChunker.split(sourceDir, "server.srr", targetDir, 2)
        assertTrue(split is ChunkSplitResult.Success)

        Files.delete(targetDir.resolve(split.manifest.chunks.first().fileName))

        assertEquals(ChunkVerification.ChunkMissing, RecordingChunker.verify(targetDir, "server.chunks.txt"))
    }

    @Test
    fun `一覧ファイルの改ざんを拒否する`() {
        writeSource("server.srr", 3)
        assertTrue(RecordingChunker.split(sourceDir, "server.srr", targetDir, 2) is ChunkSplitResult.Success)
        val manifest = targetDir.resolve("server.chunks.txt")
        val text = String(Files.readAllBytes(manifest), StandardCharsets.UTF_8)
        Files.write(manifest, text.replace("events=3", "events=4").toByteArray(StandardCharsets.UTF_8))

        assertEquals(ChunkVerification.InvalidManifest, RecordingChunker.verify(targetDir, "server.chunks.txt"))
    }

    @Test
    fun `固定形式でない一覧ファイル名と欠落を拒否する`() {
        assertEquals(
            ChunkVerification.InvalidManifestFileName,
            RecordingChunker.verify(targetDir, "../outside.txt"),
        )
        assertEquals(
            ChunkVerification.ManifestMissing,
            RecordingChunker.verify(targetDir, "server.chunks.txt"),
        )
    }

    @Test
    fun `検証済みチャンクを元のファイル名で再結合できる`() {
        val source = writeSource("server.srr", 7)
        assertTrue(RecordingChunker.split(sourceDir, "server.srr", targetDir, 3) is ChunkSplitResult.Success)

        val result = RecordingChunker.join(targetDir, "server.chunks.txt")

        assertTrue(result is ChunkJoinResult.Success)
        assertEquals("server.srr", result.fileName)
        assertEquals(7, result.eventCount)
        assertEquals(Files.size(targetDir.resolve("server.srr")), result.sizeBytes)
        val original = RecordingFileReader.read(Files.newInputStream(source))
        val rejoined = RecordingFileReader.read(Files.newInputStream(targetDir.resolve("server.srr")))
        assertEquals(original.sessionId, rejoined.sessionId)
        assertEquals(original.createdAtNanos, rejoined.createdAtNanos)
        assertEquals(original.events, rejoined.events)
    }

    @Test
    fun `明示したターゲット名で再結合できる`() {
        writeSource("server.srr", 5)
        assertTrue(RecordingChunker.split(sourceDir, "server.srr", targetDir, 2) is ChunkSplitResult.Success)

        val result = RecordingChunker.join(targetDir, "server.chunks.txt", "restored.srr")

        assertTrue(result is ChunkJoinResult.Success)
        assertEquals("restored.srr", result.fileName)
        assertEquals(5, result.eventCount)
        assertEquals(5, RecordingFileReader.read(Files.newInputStream(targetDir.resolve("restored.srr"))).events.size)
        assertFalse(Files.exists(targetDir.resolve("server.srr")))
    }

    @Test
    fun `改ざんチャンクと欠落一覧は再結合でも拒否する`() {
        writeSource("server.srr", 3)
        val split = RecordingChunker.split(sourceDir, "server.srr", targetDir, 2)
        assertTrue(split is ChunkSplitResult.Success)
        val chunk = targetDir.resolve(split.manifest.chunks.first().fileName)
        val bytes = Files.readAllBytes(chunk)
        bytes[bytes.lastIndex] = (bytes[bytes.lastIndex].toInt() xor 0x01).toByte()
        Files.write(chunk, bytes)

        assertEquals(
            ChunkJoinResult.DigestMismatch(split.manifest.chunks.first().fileName),
            RecordingChunker.join(targetDir, "server.chunks.txt"),
        )
        assertEquals(
            ChunkJoinResult.ManifestMissing,
            RecordingChunker.join(targetDir, "missing.chunks.txt"),
        )
    }

    @Test
    fun `不正な出力名、入力との衝突、既存ファイルを拒否する`() {
        writeSource("server.srr", 3)
        val split = RecordingChunker.split(sourceDir, "server.srr", targetDir, 2)
        assertTrue(split is ChunkSplitResult.Success)
        Files.write(targetDir.resolve("server.srr"), "occupied".toByteArray(StandardCharsets.UTF_8))

        assertEquals(
            ChunkJoinResult.InvalidTargetFileName,
            RecordingChunker.join(targetDir, "server.chunks.txt", "../bad.srr"),
        )
        assertEquals(
            ChunkJoinResult.InvalidTargetFileName,
            RecordingChunker.join(targetDir, "server.chunks.txt", split.manifest.chunks.first().fileName),
        )
        assertEquals(
            ChunkJoinResult.TargetExists,
            RecordingChunker.join(targetDir, "server.chunks.txt"),
        )
    }

    @Test
    fun `一覧と一致しないチャンク内容は再結合で拒否する`() {
        writeSource("server.srr", 3)
        val split = RecordingChunker.split(sourceDir, "server.srr", targetDir, 2)
        assertTrue(split is ChunkSplitResult.Success)
        assertEquals(
            ChunkVerification.Verified(split.manifest),
            RecordingChunker.verify(targetDir, "server.chunks.txt"),
        )

        rewriteChunk(split.manifest.chunks.first().fileName, "other-session", listOf(0L, 1L))

        assertEquals(
            ChunkJoinResult.ChunkMetadataMismatch(split.manifest.chunks.first().fileName),
            RecordingChunker.join(targetDir, "server.chunks.txt"),
        )
    }

    @Test
    fun `チャンク内の連番が単調増加でない場合は拒否する`() {
        writeSource("server.srr", 3)
        val split = RecordingChunker.split(sourceDir, "server.srr", targetDir, 2)
        assertTrue(split is ChunkSplitResult.Success)

        rewriteChunk(split.manifest.chunks.first().fileName, "session-1", listOf(0L, 0L))

        assertEquals(
            ChunkJoinResult.ChunkMetadataMismatch(split.manifest.chunks.first().fileName),
            RecordingChunker.join(targetDir, "server.chunks.txt"),
        )
    }

    @Test
    fun `形式v1として読めないチャンクは拒否する`() {
        writeSource("server.srr", 3)
        val split = RecordingChunker.split(sourceDir, "server.srr", targetDir, 2)
        assertTrue(split is ChunkSplitResult.Success)
        val fileName = split.manifest.chunks.first().fileName

        Files.write(targetDir.resolve(fileName), "not a recording".toByteArray(StandardCharsets.UTF_8))
        refreshManifestEntry(fileName)

        assertEquals(
            ChunkJoinResult.InvalidChunkFormat(fileName),
            RecordingChunker.join(targetDir, "server.chunks.txt"),
        )
    }

    @Test
    fun `不正な引数と存在しない元ファイルを拒否する`() {
        writeSource("server.srr", 2)

        assertEquals(ChunkSplitResult.InvalidArgument, RecordingChunker.split(sourceDir, "server.srr", targetDir, 0))
        assertEquals(ChunkSplitResult.InvalidSourceFileName, RecordingChunker.split(sourceDir, "../bad.srr", targetDir))
        assertEquals(ChunkSplitResult.SourceMissing, RecordingChunker.split(sourceDir, "missing.srr", targetDir))
    }

    @Test
    fun `最大チャンク数を超える分割を拒否する`() {
        writeSource("server.srr", 257)

        assertEquals(ChunkSplitResult.LimitExceeded, RecordingChunker.split(sourceDir, "server.srr", targetDir, 1))
    }

    @Test
    fun `固定形式でないセッションIDの記録を拒否する`() {
        writeSource("server.srr", 2, "bad session")

        assertEquals(ChunkSplitResult.InvalidSourceFormat, RecordingChunker.split(sourceDir, "server.srr", targetDir, 1))
    }

    @Test
    fun `分割しても元ファイルは変更されない`() {
        val source = writeSource("server.srr", 4)
        val before = sha256(source)

        assertTrue(RecordingChunker.split(sourceDir, "server.srr", targetDir, 2) is ChunkSplitResult.Success)

        assertEquals(before, sha256(source))
    }

    private fun writeSource(fileName: String, count: Int, sessionId: String = "session-1"): Path {
        val target = sourceDir.resolve(fileName)
        Files.newOutputStream(target).use { output ->
            RecordingFileWriter(output, sessionId, 1_000L).use { writer ->
                repeat(count) { index ->
                    writer.write(
                        RecordingEvent(
                            sequence = index.toLong(),
                            timestampNanos = 1_000L + index,
                            type = "TEST",
                            world = "world",
                            fields = mapOf("index" to index.toString()),
                        ),
                    )
                }
            }
        }
        return target
    }

    private fun rewriteChunk(fileName: String, sessionId: String, sequences: List<Long>) {
        Files.newOutputStream(targetDir.resolve(fileName)).use { output ->
            RecordingFileWriter(output, sessionId, 1_000L).use { writer ->
                sequences.forEach { sequence ->
                    writer.write(
                        RecordingEvent(
                            sequence = sequence,
                            timestampNanos = 1_000L + sequence,
                            type = "TEST",
                            world = "world",
                            fields = mapOf("index" to sequence.toString()),
                        ),
                    )
                }
            }
        }
        refreshManifestEntry(fileName)
    }

    private fun refreshManifestEntry(fileName: String) {
        val manifest = targetDir.resolve("server.chunks.txt")
        val lines = String(Files.readAllBytes(manifest), StandardCharsets.UTF_8).dropLast(1).split('\n').toMutableList()
        val index = lines.indexOfFirst { it.startsWith("chunk=") && it.split('|')[1] == fileName }
        check(index >= 0) { "対象チャンクが一覧にありません: $fileName" }
        val fields = lines[index].split('|').toMutableList()
        fields[5] = Files.size(targetDir.resolve(fileName)).toString()
        fields[6] = sha256(targetDir.resolve(fileName))
        lines[index] = fields.joinToString("|")
        Files.write(manifest, (lines.joinToString("\n") + "\n").toByteArray(StandardCharsets.UTF_8))
    }

    private fun sha256(path: Path): String {
        val digest = MessageDigest.getInstance("SHA-256")
        java.security.DigestInputStream(Files.newInputStream(path), digest).use { input ->
            val buffer = ByteArray(8192)
            while (input.read(buffer) >= 0) {
                // 更新はストリームが行う。
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }
}
