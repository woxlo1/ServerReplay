package com.woxloi.serverreplay.recording.share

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

/** 共有ディレクトリ経由の記録受け渡しを確認する。 */
class SharedRecordingsTest {

    private lateinit var root: Path

    @BeforeTest
    fun setUp() {
        root = Files.createTempDirectory("serverreplay-share-")
    }

    @AfterTest
    fun tearDown() {
        Files.walk(root).use { paths ->
            paths.sorted(Comparator.reverseOrder()).forEach { Files.deleteIfExists(it) }
        }
    }

    @Test
    fun `一覧の書き出しと読み取りで記録情報が一致する`() {
        val source = directory("source")
        writeRecording(source, "one.srr", "one")
        writeRecording(source, "two.srr", "two")

        assertEquals(
            SharedManifestWriteResult.Written,
            SharedRecordings.writeManifest(source, generatedAtNanos = 123L),
        )

        val result = SharedRecordings.readManifest(source)
        assertTrue(result is SharedManifestReadResult.Success)
        assertEquals(null, result.manifest.serverId)
        assertEquals(123L, result.manifest.generatedAtNanos)
        assertEquals(listOf("one.srr", "two.srr"), result.manifest.entries.map { it.fileName })
        assertEquals(sha256("one"), result.manifest.entries.first().sha256)
        assertEquals(3L, result.manifest.entries.first().sizeBytes)
    }

    @Test
    fun `一覧は固定順の決定的な内容で書き出される`() {
        val sharedRoot = directory("shared")
        val source = Files.createDirectory(sharedRoot.resolve("node-1"))
        writeRecording(source, "beta.srr", "beta")
        writeRecording(source, "alpha.srr", "alpha")

        assertEquals(
            SharedManifestWriteResult.Written,
            SharedRecordings.writeManifest(sharedRoot, "node-1", 99L),
        )
        val first = Files.readAllBytes(source.resolve(SharedRecordingLimits.MANIFEST_FILE_NAME))

        assertEquals(
            SharedManifestWriteResult.Written,
            SharedRecordings.writeManifest(sharedRoot, "node-1", 99L),
        )
        val second = Files.readAllBytes(source.resolve(SharedRecordingLimits.MANIFEST_FILE_NAME))

        assertTrue(first.contentEquals(second))
        val text = String(first, StandardCharsets.UTF_8)
        assertTrue(text.startsWith("version=1\nserver=node-1\ngenerated=99\ncount=2\n"))
        assertTrue(text.indexOf("alpha.srr") < text.indexOf("beta.srr"))
        assertTrue(text.endsWith('\n'))
        assertFalse(text.contains(root.toString()))
    }

    @Test
    fun `共有元からサーバー別記録先へ上書きせず取り込める`() {
        val source = serverDirectory("shared", "alpha")
        val target = serverDirectory("records", "beta")
        writeRecording(source, "one.srr", "one")
        assertEquals(SharedManifestWriteResult.Written, SharedRecordings.writeManifest(root.resolve("shared"), "alpha"))

        val first = SharedRecordings.importFromSharedDirectory(
            sourceDirectory = root.resolve("shared"),
            targetRecordsDirectory = root.resolve("records"),
            sourceServerId = "alpha",
            targetServerId = "beta",
        )
        assertTrue(first is SharedImportResult.Success)
        assertEquals(1, first.importedFiles)
        assertEquals(3L, first.importedBytes)
        assertEquals("one", Files.readString(target.resolve("one.srr")))
        assertTrue(temporaryFiles(target).isEmpty())

        val second = SharedRecordings.importFromSharedDirectory(
            sourceDirectory = root.resolve("shared"),
            targetRecordsDirectory = root.resolve("records"),
            sourceServerId = "alpha",
            targetServerId = "beta",
        )
        assertEquals(SharedImportResult.TargetExists, second)
        assertEquals("one", Files.readString(target.resolve("one.srr")))
    }

    @Test
    fun `一つでも検証失敗があれば何も公開しない`() {
        val source = directory("source")
        val target = directory("target")
        writeRecording(source, "one.srr", "one")
        writeRecording(source, "two.srr", "two")
        assertEquals(SharedManifestWriteResult.Written, SharedRecordings.writeManifest(source))

        writeRecording(source, "two.srr", "tampered")

        assertEquals(
            SharedImportResult.DigestMismatch,
            SharedRecordings.importFromSharedDirectory(source, target),
        )
        assertFalse(Files.exists(target.resolve("one.srr")))
        assertFalse(Files.exists(target.resolve("two.srr")))
        assertTrue(temporaryFiles(target).isEmpty())
    }

    @Test
    fun `不正な一覧形式を拒否する`() {
        val source = directory("source")
        val digest = "0".repeat(64)
        val valid = "version=1\nserver=\ngenerated=1\ncount=1\none.srr 1 $digest\n"

        val cases = listOf(
            valid.dropLast(1).toByteArray(StandardCharsets.UTF_8),
            byteArrayOf(0xff.toByte(), 0xfe.toByte()),
            valid.replace("count=1", "count=2").toByteArray(StandardCharsets.UTF_8),
            valid.replace("one.srr", "../bad.srr").toByteArray(StandardCharsets.UTF_8),
            valid.replace(digest, "xyz").toByteArray(StandardCharsets.UTF_8),
            (valid + "one.srr 1 $digest\n").toByteArray(StandardCharsets.UTF_8),
        )
        for ((index, bytes) in cases.withIndex()) {
            writeRawManifest(source, bytes)
            assertEquals(
                SharedManifestReadResult.InvalidManifest,
                SharedRecordings.readManifest(source),
                "case $index",
            )
        }
    }

    @Test
    fun `上限を超える一覧を拒否する`() {
        val source = directory("source")
        val digest = "0".repeat(64)

        val tooManyEntries = buildString {
            append("version=1\nserver=\ngenerated=1\ncount=")
            append(SharedRecordingLimits.MAX_ENTRIES + 1).append('\n')
        }
        writeRawManifest(source, tooManyEntries.toByteArray(StandardCharsets.UTF_8))
        assertEquals(SharedManifestReadResult.LimitExceeded, SharedRecordings.readManifest(source))

        val oversizedEntry = "version=1\nserver=\ngenerated=1\ncount=1\n" +
            "one.srr ${SharedRecordingLimits.MAX_FILE_BYTES + 1} $digest\n"
        writeRawManifest(source, oversizedEntry.toByteArray(StandardCharsets.UTF_8))
        assertEquals(SharedManifestReadResult.LimitExceeded, SharedRecordings.readManifest(source))

        writeRawManifest(source, ByteArray(SharedRecordingLimits.MAX_MANIFEST_BYTES + 1) { 'a'.code.toByte() })
        assertEquals(SharedManifestReadResult.LimitExceeded, SharedRecordings.readManifest(source))
    }

    @Test
    fun `取得元サーバーIDが不一致なら取り込まない`() {
        val sharedRoot = directory("shared")
        val source = Files.createDirectory(sharedRoot.resolve("alpha"))
        val target = directory("target")
        writeRecording(source, "one.srr", "one")
        val mismatched = Files.createDirectory(sharedRoot.resolve("beta"))
        writeRawManifest(
            mismatched,
            "version=1\nserver=alpha\ngenerated=1\ncount=1\none.srr 3 ${sha256("one")}\n"
                .toByteArray(StandardCharsets.UTF_8),
        )

        assertEquals(
            SharedImportResult.ServerMismatch,
            SharedRecordings.importFromSharedDirectory(
                sourceDirectory = sharedRoot,
                targetRecordsDirectory = target,
                sourceServerId = "beta",
            ),
        )
        assertFalse(Files.exists(target.resolve("one.srr")))
    }

    @Test
    fun `不正なサーバーIDと存在しないディレクトリを拒否する`() {
        val missing = root.resolve("missing")

        assertEquals(
            SharedManifestWriteResult.InvalidServerId,
            SharedRecordings.writeManifest(missing, "../bad"),
        )
        assertEquals(SharedManifestReadResult.DirectoryMissing, SharedRecordings.readManifest(missing))
        assertEquals(
            SharedImportResult.InvalidServerId,
            SharedRecordings.importFromSharedDirectory(
                sourceDirectory = missing,
                targetRecordsDirectory = missing,
                sourceServerId = "../bad",
            ),
        )
        assertEquals(SharedImportResult.DirectoryMissing, SharedRecordings.importFromSharedDirectory(missing, missing))
    }

    @Test
    fun `一覧ファイルが無い共有元を拒否する`() {
        val source = directory("source")
        val target = directory("target")
        writeRecording(source, "one.srr", "one")

        assertEquals(SharedManifestReadResult.ManifestMissing, SharedRecordings.readManifest(source))
        assertEquals(
            SharedImportResult.ManifestMissing,
            SharedRecordings.importFromSharedDirectory(source, target),
        )
        assertFalse(Files.exists(target.resolve("one.srr")))
    }

    @Test
    fun `空の一覧は成功として扱いファイルを公開しない`() {
        val source = directory("source")
        val target = directory("target")
        assertEquals(
            SharedManifestWriteResult.Written,
            SharedRecordings.writeManifest(source),
        )

        val result = SharedRecordings.importFromSharedDirectory(source, target)
        assertTrue(result is SharedImportResult.Success)
        assertEquals(0, result.importedFiles)
        assertEquals(0L, result.importedBytes)
        assertTrue(temporaryFiles(target).isEmpty())
        assertFalse(result.toString().contains(root.toString()))
    }

    private fun directory(name: String): Path = Files.createDirectory(root.resolve(name))

    private fun serverDirectory(parent: String, serverId: String): Path {
        val base = Files.createDirectory(root.resolve(parent))
        return Files.createDirectory(base.resolve(serverId))
    }

    private fun writeRecording(directory: Path, fileName: String, content: String) {
        Files.write(directory.resolve(fileName), content.toByteArray(StandardCharsets.UTF_8))
    }

    private fun writeRawManifest(directory: Path, bytes: ByteArray) {
        Files.write(directory.resolve(SharedRecordingLimits.MANIFEST_FILE_NAME), bytes)
    }

    private fun temporaryFiles(directory: Path): List<String> = Files.list(directory).use { stream ->
        stream.filter { it.fileName.toString().startsWith(".shared-") }
            .map { it.fileName.toString() }
            .toList()
    }

    private fun sha256(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(StandardCharsets.UTF_8))
        return buildString(digest.size * 2) {
            for (byte in digest) {
                val unsigned = byte.toInt() and 0xff
                append("0123456789abcdef"[unsigned shr 4])
                append("0123456789abcdef"[unsigned and 0x0f])
            }
        }
    }
}
