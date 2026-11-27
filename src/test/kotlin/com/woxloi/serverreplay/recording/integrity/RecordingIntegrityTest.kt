package com.woxloi.serverreplay.recording.integrity

import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

/** RecordingIntegrity のマニフェスト書き出しと完全一致検証を確認する。 */
class RecordingIntegrityTest {

    @field:TempDir
    lateinit var directory: File

    private val records: Path get() = directory.toPath()

    private val abcDigest = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"

    @Test
    fun `マニフェストを書き出して完全一致を検証できる`() {
        writeRecording("server.srr", "abc")

        assertEquals(ManifestWriteResult.Written, RecordingIntegrity.write(records, "server.srr"))
        assertEquals(IntegrityVerification.Verified, RecordingIntegrity.verify(records, "server.srr"))
    }

    @Test
    fun `マニフェストは四行固定で末尾改行を持つ`() {
        writeRecording("server.srr", "abc")

        RecordingIntegrity.write(records, "server.srr")

        val expected = "version=1\nfile=server.srr\nsize=3\nsha256=$abcDigest\n"
        assertEquals(expected, Files.readString(manifest("server.srr"), StandardCharsets.UTF_8))
    }

    @Test
    fun `同じ長さで内容が変わるとダイジェスト不一致を返す`() {
        writeRecording("server.srr", "abc")
        RecordingIntegrity.write(records, "server.srr")

        writeRecording("server.srr", "abd")

        assertEquals(IntegrityVerification.DigestMismatch, RecordingIntegrity.verify(records, "server.srr"))
    }

    @Test
    fun `長さが変わるとサイズ不一致を返す`() {
        writeRecording("server.srr", "abc")
        RecordingIntegrity.write(records, "server.srr")

        writeRecording("server.srr", "abcd")

        assertEquals(
            IntegrityVerification.SizeMismatch(3, 4),
            RecordingIntegrity.verify(records, "server.srr"),
        )
    }

    @Test
    fun `マニフェストのファイル名が異なると拒否する`() {
        writeRecording("server.srr", "abc")
        RecordingIntegrity.write(records, "server.srr")
        writeManifest("server.srr", "version=1\nfile=other.srr\nsize=3\nsha256=$abcDigest\n")

        assertEquals(IntegrityVerification.FileNameMismatch, RecordingIntegrity.verify(records, "server.srr"))
    }

    @Test
    fun `不正なマニフェスト形式は拒否する`() {
        writeRecording("server.srr", "abc")
        val invalid = listOf(
            "",
            "version=1\nfile=server.srr\nsize=3\nsha256=$abcDigest",
            "version=1\nfile=server.srr\nsize=3\nsha256=$abcDigest\nextra=1\n",
            "version=2\nfile=server.srr\nsize=3\nsha256=$abcDigest\n",
            "version=1\nfile=../evil.srr\nsize=3\nsha256=$abcDigest\n",
            "version=1\nfile=server.srr\nsize=-1\nsha256=$abcDigest\n",
            "version=1\nfile=server.srr\nsize=three\nsha256=$abcDigest\n",
            "version=1\nfile=server.srr\nsize=3\nsha256=ABCDEF\n",
            "version=1\nfile=server.srr\nsize=3\nsha256=$abcDigest\r\n",
            "size=3\nversion=1\nfile=server.srr\nsha256=$abcDigest\n",
        )

        for (content in invalid) {
            writeManifest("server.srr", content)
            assertEquals(
                IntegrityVerification.InvalidManifest,
                RecordingIntegrity.verify(records, "server.srr"),
                "受け付けてはいけない内容: $content",
            )
        }
    }

    @Test
    fun `不正なファイル名は書き出しと検証の両方で拒否する`() {
        for (name in listOf("../evil.srr", "a/b.srr", "server.txt", "server.srr.bak", "..srr")) {
            assertEquals(ManifestWriteResult.InvalidFileName, RecordingIntegrity.write(records, name))
            assertEquals(IntegrityVerification.InvalidFileName, RecordingIntegrity.verify(records, name))
        }
    }

    @Test
    fun `記録ファイルがない場合は欠落を返す`() {
        assertEquals(ManifestWriteResult.RecordingMissing, RecordingIntegrity.write(records, "missing.srr"))
        assertEquals(IntegrityVerification.RecordingMissing, RecordingIntegrity.verify(records, "missing.srr"))
    }

    @Test
    fun `マニフェストがない場合は欠落を返す`() {
        writeRecording("server.srr", "abc")

        assertEquals(IntegrityVerification.ManifestMissing, RecordingIntegrity.verify(records, "server.srr"))
    }

    @Test
    fun `上限を超えるマニフェストは拒否する`() {
        writeRecording("server.srr", "abc")
        val oversized = "version=1\nfile=server.srr\nsize=3\nsha256=$abcDigest\n" + "x".repeat(4096)

        writeManifest("server.srr", oversized)

        assertEquals(IntegrityVerification.InvalidManifest, RecordingIntegrity.verify(records, "server.srr"))
    }

    @Test
    fun `不正な UTF-8 のマニフェストは拒否する`() {
        writeRecording("server.srr", "abc")
        Files.write(manifest("server.srr"), byteArrayOf(0xff.toByte(), 0xfe.toByte()))

        assertEquals(IntegrityVerification.InvalidManifest, RecordingIntegrity.verify(records, "server.srr"))
    }

    @Test
    fun `空の記録ファイルも検証できる`() {
        writeRecording("empty.srr", "")

        RecordingIntegrity.write(records, "empty.srr")

        assertTrue(Files.readString(manifest("empty.srr")).contains("size=0\n"))
        assertEquals(IntegrityVerification.Verified, RecordingIntegrity.verify(records, "empty.srr"))
    }

    private fun writeRecording(fileName: String, content: String) {
        Files.write(records.resolve(fileName), content.toByteArray(StandardCharsets.UTF_8))
    }

    private fun manifest(fileName: String): Path =
        records.resolve(fileName + IntegrityLimits.MANIFEST_EXTENSION)

    private fun writeManifest(fileName: String, content: String) {
        Files.write(manifest(fileName), content.toByteArray(StandardCharsets.UTF_8))
    }
}
