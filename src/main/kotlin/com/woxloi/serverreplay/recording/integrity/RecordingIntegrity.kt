package com.woxloi.serverreplay.recording.integrity

import com.woxloi.serverreplay.replay.file.ReplayPathResult
import com.woxloi.serverreplay.replay.file.ReplayPaths
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.security.DigestInputStream
import java.security.MessageDigest

/**
 * 記録ファイルの SHA-256 マニフェストを書き出し、完全一致を検証する。
 *
 * マニフェストは認証ではなく、保存時の破損や部分的な書き換えを検出するためのものです。
 * ファイル名は固定形式だけを許可し、生の入力からパスを構成しません。
 */
object RecordingIntegrity {

    private const val MANIFEST_FAILURE_REASON = "マニフェストの操作に失敗しました。"
    private const val RECORDING_FAILURE_REASON = "記録ファイルの読み取りに失敗しました。"
    private val HEX = "0123456789abcdef"
    private val KEYS = listOf("version", "file", "size", "sha256")

    /** 記録ファイルのダイジェストを計算し、マニフェストを原子的に書き出す。 */
    fun write(recordsDirectory: Path, fileName: String): ManifestWriteResult {
        val recording = resolveRecording(recordsDirectory, fileName)
            ?: return ManifestWriteResult.InvalidFileName
        if (!Files.isRegularFile(recording, LinkOption.NOFOLLOW_LINKS)) {
            return ManifestWriteResult.RecordingMissing
        }

        val fingerprint = fingerprint(recording) ?: return ManifestWriteResult.IoError(RECORDING_FAILURE_REASON)
        val content = buildString {
            append("version=").append(IntegrityLimits.VERSION).append('\n')
            append("file=").append(fileName).append('\n')
            append("size=").append(fingerprint.size).append('\n')
            append("sha256=").append(fingerprint.digest).append('\n')
        }
        return if (writeAtomically(recording.resolveSibling(fileName + IntegrityLimits.MANIFEST_EXTENSION), content)) {
            ManifestWriteResult.Written
        } else {
            ManifestWriteResult.IoError(MANIFEST_FAILURE_REASON)
        }
    }

    /** 記録ファイルとマニフェストが完全一致することを検証する。 */
    fun verify(recordsDirectory: Path, fileName: String): IntegrityVerification {
        val recording = resolveRecording(recordsDirectory, fileName)
            ?: return IntegrityVerification.InvalidFileName
        if (!Files.isRegularFile(recording, LinkOption.NOFOLLOW_LINKS)) {
            return IntegrityVerification.RecordingMissing
        }

        val manifest = recording.resolveSibling(fileName + IntegrityLimits.MANIFEST_EXTENSION)
        if (!Files.isRegularFile(manifest, LinkOption.NOFOLLOW_LINKS)) {
            return IntegrityVerification.ManifestMissing
        }
        val expected = readManifest(recordsDirectory, manifest)
            ?: return IntegrityVerification.InvalidManifest
        if (expected.fileName != fileName) {
            return IntegrityVerification.FileNameMismatch
        }

        val actual = fingerprint(recording) ?: return IntegrityVerification.IoError(RECORDING_FAILURE_REASON)
        if (expected.size != actual.size) {
            return IntegrityVerification.SizeMismatch(expected.size, actual.size)
        }
        if (expected.digest != actual.digest) {
            return IntegrityVerification.DigestMismatch
        }
        return IntegrityVerification.Verified
    }

    private fun resolveRecording(recordsDirectory: Path, fileName: String): Path? {
        if (!IntegrityLimits.FILE_NAME_PATTERN.matches(fileName)) return null
        return when (val resolved = ReplayPaths.resolve(recordsDirectory, fileName)) {
            is ReplayPathResult.Success -> resolved.path
            is ReplayPathResult.Failure -> null
        }
    }

    private data class Fingerprint(val size: Long, val digest: String)

    private data class Manifest(val fileName: String, val size: Long, val digest: String)

    private fun fingerprint(path: Path): Fingerprint? = try {
        val digest = MessageDigest.getInstance("SHA-256")
        var size = 0L
        DigestInputStream(Files.newInputStream(path), digest).use { input ->
            val buffer = ByteArray(IntegrityLimits.BUFFER_BYTES)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                size += read.toLong()
            }
        }
        Fingerprint(size, toHex(digest.digest()))
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }

    private fun toHex(bytes: ByteArray): String = buildString(bytes.size * 2) {
        for (value in bytes) {
            val unsigned = value.toInt() and 0xff
            append(HEX[unsigned shr 4])
            append(HEX[unsigned and 0x0f])
        }
    }

    private fun readManifest(recordsDirectory: Path, manifest: Path): Manifest? {
        return try {
            if (Files.size(manifest) > IntegrityLimits.MAX_MANIFEST_BYTES) return null
            val base = recordsDirectory.toAbsolutePath().normalize()
            val realBase = if (Files.exists(base)) base.toRealPath() else return null
            if (!manifest.toRealPath().startsWith(realBase)) return null

            val bytes = Files.readAllBytes(manifest)
            if (bytes.size > IntegrityLimits.MAX_MANIFEST_BYTES) return null
            val text = decodeStrict(bytes) ?: return null
            parse(text)
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }

    private fun decodeStrict(bytes: ByteArray): String? = try {
        StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
    } catch (_: CharacterCodingException) {
        null
    }

    private fun parse(text: String): Manifest? {
        if (!text.endsWith('\n')) return null
        val lines = text.dropLast(1).split('\n')
        if (lines.size != KEYS.size) return null
        for (index in KEYS.indices) {
            if (!lines[index].startsWith(KEYS[index] + "=")) return null
        }

        val version = lines[0].removePrefix("version=")
        if (version != IntegrityLimits.VERSION.toString()) return null
        val fileName = lines[1].removePrefix("file=")
        if (!IntegrityLimits.FILE_NAME_PATTERN.matches(fileName)) return null
        val size = lines[2].removePrefix("size=").toLongOrNull() ?: return null
        if (size < 0) return null
        val digest = lines[3].removePrefix("sha256=")
        if (!IntegrityLimits.DIGEST_PATTERN.matches(digest)) return null
        return Manifest(fileName, size, digest)
    }

    private fun writeAtomically(manifest: Path, content: String): Boolean {
        val temporary = manifest.resolveSibling(".${manifest.fileName}.tmp")
        return try {
            Files.write(temporary, content.toByteArray(StandardCharsets.UTF_8))
            try {
                Files.move(temporary, manifest, REPLACE_EXISTING, ATOMIC_MOVE)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary, manifest, REPLACE_EXISTING)
            }
            true
        } catch (_: IOException) {
            runCatching { Files.deleteIfExists(temporary) }
            false
        } catch (_: SecurityException) {
            runCatching { Files.deleteIfExists(temporary) }
            false
        }
    }
}
