package com.woxloi.serverreplay.recording.compression

import com.github.luben.zstd.ZstdOutputStream
import com.woxloi.serverreplay.recording.format.RecordingFileReader
import com.woxloi.serverreplay.recording.format.RecordingFileWriter
import com.woxloi.serverreplay.recording.session.RecordingEvent
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption.WRITE
import java.security.DigestOutputStream
import java.security.MessageDigest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** 記録ファイルの Zstandard 圧縮コンテナを確認する。 */
class RecordingCompressorTest {

    private lateinit var root: Path
    private lateinit var directory: Path

    @BeforeTest
    fun setUp() {
        root = Files.createTempDirectory("serverreplay-zstd-")
        directory = root
    }

    @AfterTest
    fun tearDown() {
        Files.walk(root).use { paths ->
            paths.sorted(Comparator.reverseOrder()).forEach { Files.deleteIfExists(it) }
        }
    }

    @Test
    fun `圧縮と展開を往復でき元ファイルは変更されない`() {
        val source = writeSource("server.srr", 7)
        val before = sha256(source)

        val compressed = RecordingCompressor.compress(directory, "server.srr", "server.srr.zst")

        assertTrue(compressed is RecordingCompressionResult.Success)
        assertEquals("server.srr.zst", compressed.fileName)
        assertTrue(compressed.sourceBytes > 0L)
        assertEquals(Files.size(directory.resolve("server.srr.zst")), compressed.compressedBytes)
        assertEquals(before, sha256(source))

        val decompressed = RecordingCompressor.decompress(directory, "server.srr.zst", "restored.srr")

        assertTrue(decompressed is RecordingDecompressionResult.Success)
        assertEquals("restored.srr", decompressed.fileName)
        assertEquals(compressed.compressedBytes, decompressed.compressedBytes)
        assertEquals(compressed.sourceBytes, decompressed.outputBytes)
        assertEquals(
            RecordingFileReader.read(Files.newInputStream(source)),
            RecordingFileReader.read(Files.newInputStream(directory.resolve("restored.srr"))),
        )
        assertFalse(decompressed.toString().contains(root.toString()))
    }

    @Test
    fun `ヘッダーに識別子バージョン展開後サイズとSHA-256を格納する`() {
        val source = writeSource("server.srr", 5)

        val result = RecordingCompressor.compress(directory, "server.srr", "server.srr.zst")
        assertTrue(result is RecordingCompressionResult.Success)

        val bytes = Files.readAllBytes(directory.resolve("server.srr.zst"))
        val input = DataInputStream(ByteArrayInputStream(bytes))
        val magic = ByteArray(8)
        input.readFully(magic)
        assertEquals("SRZSTD01", String(magic, StandardCharsets.US_ASCII))
        assertEquals(1, input.readInt())
        assertEquals(Files.size(source), input.readLong())
        val digest = ByteArray(32)
        input.readFully(digest)
        assertTrue(digest.contentEquals(sha256Bytes(Files.readAllBytes(source))))
        assertEquals(RecordingCompressionLimits.HEADER_SIZE, 52)
        assertTrue(bytes.size > RecordingCompressionLimits.HEADER_SIZE)
    }

    @Test
    fun `既定レベルは3で明示レベルと同じコンテナになる`() {
        writeSource("default.srr", 40)

        val default = RecordingCompressor.compress(directory, "default.srr", "default.srr.zst")
        val explicit = RecordingCompressor.compress(directory, "default.srr", "explicit.srr.zst", 3)

        assertTrue(default is RecordingCompressionResult.Success)
        assertTrue(explicit is RecordingCompressionResult.Success)
        assertEquals(3, RecordingCompressionLimits.DEFAULT_LEVEL)
        assertTrue(
            Files.readAllBytes(directory.resolve("default.srr.zst"))
                .contentEquals(Files.readAllBytes(directory.resolve("explicit.srr.zst"))),
        )
    }

    @Test
    fun `不正なレベルと固定形式でないファイル名を拒否する`() {
        writeSource("server.srr", 2)

        assertEquals(RecordingCompressionResult.InvalidLevel, RecordingCompressor.compress(directory, "server.srr", "server.srr.zst", 0))
        assertEquals(RecordingCompressionResult.InvalidLevel, RecordingCompressor.compress(directory, "server.srr", "server.srr.zst", 20))
        assertEquals(RecordingCompressionResult.InvalidSourceFileName, RecordingCompressor.compress(directory, "../bad.srr", "server.srr.zst"))
        assertEquals(RecordingCompressionResult.InvalidSourceFileName, RecordingCompressor.compress(directory, "bad.txt", "server.srr.zst"))
        assertEquals(RecordingCompressionResult.InvalidTargetFileName, RecordingCompressor.compress(directory, "server.srr", "server.srr"))
        assertEquals(RecordingCompressionResult.InvalidTargetFileName, RecordingCompressor.compress(directory, "server.srr", "../server.srr.zst"))
        assertEquals(RecordingDecompressionResult.InvalidSourceFileName, RecordingCompressor.decompress(directory, "server.srr", "server.srr"))
        assertEquals(RecordingDecompressionResult.InvalidTargetFileName, RecordingCompressor.decompress(directory, "server.srr.zst", "../bad.srr"))
        assertEquals(RecordingDecompressionResult.InvalidTargetFileName, RecordingCompressor.decompress(directory, "server.srr.zst", "bad.txt"))
    }

    @Test
    fun `存在しない入力と既存の出力を拒否する`() {
        writeSource("server.srr", 2)
        Files.write(directory.resolve("occupied.srr.zst"), "occupied".toByteArray(StandardCharsets.UTF_8))

        assertEquals(RecordingCompressionResult.SourceMissing, RecordingCompressor.compress(directory, "missing.srr", "missing.srr.zst"))
        assertEquals(RecordingCompressionResult.TargetExists, RecordingCompressor.compress(directory, "server.srr", "occupied.srr.zst"))
        assertEquals(RecordingDecompressionResult.SourceMissing, RecordingCompressor.decompress(directory, "missing.srr.zst", "missing.srr"))

        Files.write(directory.resolve("server.srr.zst"), "occupied".toByteArray(StandardCharsets.UTF_8))
        assertEquals(RecordingDecompressionResult.TargetExists, RecordingCompressor.decompress(directory, "server.srr.zst", "server.srr"))
    }

    @Test
    fun `識別子バージョンまたは短いヘッダーが不正なコンテナを拒否する`() {
        val raw = Files.readAllBytes(writeSource("server.srr", 3))
        val container = directory.resolve("bad.srr.zst")

        writeRawContainer(container, raw, level = 1)
        patchHeader(container, magic = "BADMAGIC".toByteArray(StandardCharsets.US_ASCII))
        assertEquals(RecordingDecompressionResult.InvalidContainer, RecordingCompressor.decompress(directory, "bad.srr.zst", "bad.srr"))

        writeRawContainer(container, raw, level = 1)
        patchHeader(container, version = 2)
        assertEquals(RecordingDecompressionResult.InvalidContainer, RecordingCompressor.decompress(directory, "bad.srr.zst", "bad.srr"))

        writeRawContainer(container, raw, level = 1)
        val truncated = Files.readAllBytes(container)
        Files.write(container, truncated.copyOf(RecordingCompressionLimits.HEADER_SIZE - 1))
        assertEquals(RecordingDecompressionResult.InvalidContainer, RecordingCompressor.decompress(directory, "bad.srr.zst", "bad.srr"))
        assertFalse(Files.exists(directory.resolve("bad.srr")))
    }

    @Test
    fun `宣言サイズと実展開サイズの上限を超えるコンテナを拒否する`() {
        val raw = Files.readAllBytes(writeSource("server.srr", 3))
        val container = directory.resolve("limit.srr.zst")

        writeRawContainer(container, raw, level = 1, declaredSize = RecordingCompressionLimits.MAX_DECOMPRESSED_BYTES + 1)
        assertEquals(RecordingDecompressionResult.LimitExceeded, RecordingCompressor.decompress(directory, "limit.srr.zst", "limit.srr"))

        val frame = Files.createTempFile(directory, ".huge-", ".zst")
        try {
            Files.newOutputStream(frame).use { fileOutput ->
                ZstdOutputStream(fileOutput, 1).use { zstd ->
                    val block = ByteArray(8192)
                    repeat(8192) { zstd.write(block) }
                    zstd.write(1)
                }
            }
            writeContainerWithPayload(
                container,
                RecordingCompressionLimits.MAX_DECOMPRESSED_BYTES,
                ByteArray(32),
                Files.readAllBytes(frame),
            )
            assertEquals(RecordingDecompressionResult.LimitExceeded, RecordingCompressor.decompress(directory, "limit.srr.zst", "limit.srr"))
        } finally {
            Files.deleteIfExists(frame)
        }
        assertFalse(Files.exists(directory.resolve("limit.srr")))
    }

    @Test
    fun `展開後サイズとダイジェストが一致しないコンテナを拒否する`() {
        val raw = Files.readAllBytes(writeSource("server.srr", 4))
        val container = directory.resolve("mismatch.srr.zst")

        writeRawContainer(container, raw, level = 1, declaredSize = raw.size.toLong() + 1L)
        assertEquals(
            RecordingDecompressionResult.SizeMismatch(raw.size.toLong() + 1L, raw.size.toLong()),
            RecordingCompressor.decompress(directory, "mismatch.srr.zst", "mismatch.srr"),
        )

        writeRawContainer(container, raw, level = 1, declaredDigest = ByteArray(32))
        assertEquals(RecordingDecompressionResult.DigestMismatch, RecordingCompressor.decompress(directory, "mismatch.srr.zst", "mismatch.srr"))
        assertFalse(Files.exists(directory.resolve("mismatch.srr")))
    }

    @Test
    fun `Zstandardデータと形式v1でない展開結果を拒否する`() {
        val raw = Files.readAllBytes(writeSource("server.srr", 3))
        val container = directory.resolve("invalid.srr.zst")

        writeContainerWithPayload(container, raw.size.toLong(), sha256Bytes(raw), "not a zstd frame".toByteArray(StandardCharsets.UTF_8))
        assertEquals(RecordingDecompressionResult.InvalidData, RecordingCompressor.decompress(directory, "invalid.srr.zst", "invalid.srr"))

        val invalidRecording = "not a recording".toByteArray(StandardCharsets.UTF_8)
        writeRawContainer(container, invalidRecording, level = 1)
        assertEquals(RecordingDecompressionResult.InvalidRecordingFormat, RecordingCompressor.decompress(directory, "invalid.srr.zst", "invalid.srr"))
        assertFalse(Files.exists(directory.resolve("invalid.srr")))
    }

    private fun writeSource(fileName: String, count: Int): Path {
        val path = directory.resolve(fileName)
        Files.newOutputStream(path).use { output ->
            RecordingFileWriter(output, "session-1", 1_000L).use { writer ->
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
        return path
    }

    private fun writeRawContainer(
        path: Path,
        raw: ByteArray,
        level: Int,
        declaredSize: Long = raw.size.toLong(),
        declaredDigest: ByteArray = sha256Bytes(raw),
    ) {
        val frame = Files.createTempFile(directory, ".frame-", ".zst")
        try {
            Files.newOutputStream(frame).use { output ->
                ZstdOutputStream(output, level).use { zstd -> zstd.write(raw) }
            }
            writeContainerWithPayload(path, declaredSize, declaredDigest, Files.readAllBytes(frame))
        } finally {
            Files.deleteIfExists(frame)
        }
    }

    private fun writeContainerWithPayload(path: Path, size: Long, digest: ByteArray, payload: ByteArray) {
        Files.newOutputStream(path).use { output ->
            val header = DataOutputStream(output)
            header.write(RecordingCompressionLimits.MAGIC)
            header.writeInt(RecordingCompressionLimits.VERSION)
            header.writeLong(size)
            header.write(digest)
            header.flush()
            output.write(payload)
        }
    }

    private fun patchHeader(
        path: Path,
        magic: ByteArray? = null,
        version: Int? = null,
    ) {
        FileChannel.open(path, WRITE).use { channel ->
            if (magic != null) {
                writeAt(channel, ByteBuffer.wrap(magic), 0L)
            }
            if (version != null) {
                writeAt(channel, ByteBuffer.allocate(Int.SIZE_BYTES).putInt(version).also { it.flip() }, RecordingCompressionLimits.MAGIC.size.toLong())
            }
        }
    }

    private fun writeAt(channel: FileChannel, buffer: ByteBuffer, position: Long) {
        var offset = position
        while (buffer.hasRemaining()) {
            val written = channel.write(buffer, offset)
            check(written > 0) { "ヘッダーの更新に失敗しました。" }
            offset += written
        }
    }

    private fun sha256(path: Path): String =
        sha256Bytes(Files.readAllBytes(path)).joinToString("") { "%02x".format(it.toInt() and 0xff) }

    private fun sha256Bytes(bytes: ByteArray): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        DigestOutputStream(OutputStream.nullOutputStream(), digest).use { it.write(bytes) }
        return digest.digest()
    }
}
