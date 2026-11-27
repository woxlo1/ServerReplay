package com.woxloi.serverreplay.recording.share

import com.woxloi.serverreplay.integration.ServerId
import com.woxloi.serverreplay.integration.ServerIdResult
import com.woxloi.serverreplay.integration.ServerRecordingDirectoryResult
import com.woxloi.serverreplay.integration.ServerRecordingLayout
import com.woxloi.serverreplay.recording.catalog.RecordingCatalog
import com.woxloi.serverreplay.recording.catalog.RecordingCatalogResult
import com.woxloi.serverreplay.recording.integrity.IntegrityLimits
import com.woxloi.serverreplay.replay.file.ReplayPathResult
import com.woxloi.serverreplay.replay.file.ReplayPaths
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.InvalidPathException
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.security.MessageDigest
import java.security.NoSuchAlgorithmException

/**
 * 共有ディレクトリ経由で記録ファイルを受け渡すための固定一覧を作り、
 * 一覧を検証してから上書きしない取り込みを行う。
 *
 * ネットワーク転送、認証、暗号化、自動同期は行わない。
 * 入力は既存のサーバー別レイアウトと固定ファイル名だけを利用し、
 * 結果に絶対パスや内部例外は保持しない。
 */
object SharedRecordings {

    private val HEX = "0123456789abcdef"

    /** 対象ディレクトリの記録ファイルから固定名の一覧を書き出す。 */
    fun writeManifest(
        recordsDirectory: Path,
        serverId: String? = null,
        generatedAtNanos: Long = System.nanoTime(),
    ): SharedManifestWriteResult {
        val resolved = resolveDirectory(recordsDirectory, serverId)
        if (resolved !is DirectoryResolution.Success) return resolved.toWriteResult()

        val manifest = when (val result = resolveManifestFile(resolved.directory)) {
            is ManifestResolution.Success -> result.path
            ManifestResolution.PathRejected -> return SharedManifestWriteResult.PathRejected
        }

        val listing = RecordingCatalog.list(resolved.directory)
        val entries = when (listing) {
            is RecordingCatalogResult.Success -> {
                if (listing.truncated) return SharedManifestWriteResult.LimitExceeded
                entriesFor(resolved.directory, listing.entries) ?: return SharedManifestWriteResult.IoError
            }
            RecordingCatalogResult.DirectoryMissing -> return SharedManifestWriteResult.DirectoryMissing
            RecordingCatalogResult.InvalidServerId -> return SharedManifestWriteResult.InvalidServerId
            RecordingCatalogResult.PathRejected -> return SharedManifestWriteResult.PathRejected
            RecordingCatalogResult.IoError -> return SharedManifestWriteResult.IoError
        }

        return if (writeAtomically(manifest, serialize(serverId, generatedAtNanos, entries))) {
            SharedManifestWriteResult.Written
        } else {
            SharedManifestWriteResult.IoError
        }
    }

    /** 固定名の一覧を読み込み、形式と上限を検証する。 */
    fun readManifest(
        sharedDirectory: Path,
        serverId: String? = null,
    ): SharedManifestReadResult {
        val resolved = resolveDirectory(sharedDirectory, serverId)
        if (resolved !is DirectoryResolution.Success) return resolved.toReadResult()
        return readFromDirectory(resolved.directory)
    }

    /** 検証済みの一覧だけを入力に、共有ディレクトリから記録先へ取り込む。 */
    fun importFromSharedDirectory(
        sourceDirectory: Path,
        targetRecordsDirectory: Path,
        sourceServerId: String? = null,
        targetServerId: String? = null,
    ): SharedImportResult {
        val source = resolveDirectory(sourceDirectory, sourceServerId)
        if (source !is DirectoryResolution.Success) return source.toImportResult()
        val target = resolveDirectory(targetRecordsDirectory, targetServerId)
        if (target !is DirectoryResolution.Success) return target.toImportResult()

        val manifest = when (val result = readFromDirectory(source.directory)) {
            is SharedManifestReadResult.Success -> result.manifest
            else -> return result.toImportResult()
        }
        if (sourceServerId != null && manifest.serverId != sourceServerId) {
            return SharedImportResult.ServerMismatch
        }
        if (manifest.entries.isEmpty()) return SharedImportResult.Success(0, 0L)

        val manifestTotal = manifest.entries.fold(0L) { total, entry -> total + entry.sizeBytes }
        if (manifestTotal > SharedRecordingLimits.MAX_TOTAL_BYTES) return SharedImportResult.LimitExceeded

        val staged = ArrayList<StagedEntry>(manifest.entries.size)
        val published = ArrayList<Path>(manifest.entries.size)
        var copiedTotal = 0L

        try {
            for (entry in manifest.entries) {
                val sourceFile = resolveFile(source.directory, entry.fileName)
                    ?: throw ImportFailure(SharedImportResult.InvalidManifest)
                if (!Files.isRegularFile(sourceFile, LinkOption.NOFOLLOW_LINKS)) {
                    throw ImportFailure(SharedImportResult.SourceMissing)
                }
                if (Files.size(sourceFile) > SharedRecordingLimits.MAX_FILE_BYTES) {
                    throw ImportFailure(SharedImportResult.LimitExceeded)
                }
                val targetFile = resolveFile(target.directory, entry.fileName)
                    ?: throw ImportFailure(SharedImportResult.InvalidManifest)
                if (Files.exists(targetFile, LinkOption.NOFOLLOW_LINKS)) {
                    throw ImportFailure(SharedImportResult.TargetExists)
                }

                val temporary = try {
                    Files.createTempFile(target.directory, ".shared-", ".tmp")
                } catch (_: IOException) {
                    throw ImportFailure(SharedImportResult.IoError)
                } catch (_: SecurityException) {
                    throw ImportFailure(SharedImportResult.PathRejected)
                }
                staged.add(StagedEntry(entry, temporary, targetFile))

                Files.copy(sourceFile, temporary, REPLACE_EXISTING)
                val copied = fingerprint(temporary, SharedRecordingLimits.MAX_FILE_BYTES)
                    ?: throw ImportFailure(SharedImportResult.LimitExceeded)
                if (copied.size != entry.sizeBytes || copied.digest != entry.sha256) {
                    throw ImportFailure(SharedImportResult.DigestMismatch)
                }
                copiedTotal += copied.size
                if (copiedTotal > SharedRecordingLimits.MAX_TOTAL_BYTES) {
                    throw ImportFailure(SharedImportResult.LimitExceeded)
                }
            }

            for (item in staged) {
                if (Files.exists(item.target, LinkOption.NOFOLLOW_LINKS)) {
                    throw ImportFailure(SharedImportResult.TargetExists)
                }
                publish(item.temporary, item.target)
                published.add(item.target)
            }
            return SharedImportResult.Success(staged.size, copiedTotal)
        } catch (failure: ImportFailure) {
            rollback(published, staged)
            return failure.result
        } catch (_: IOException) {
            rollback(published, staged)
            return SharedImportResult.IoError
        } catch (_: InvalidPathException) {
            rollback(published, staged)
            return SharedImportResult.InvalidManifest
        } catch (_: SecurityException) {
            rollback(published, staged)
            return SharedImportResult.PathRejected
        } finally {
            for (item in staged) runCatching { Files.deleteIfExists(item.temporary) }
        }
    }

    private fun entriesFor(
        directory: Path,
        candidates: List<com.woxloi.serverreplay.recording.catalog.RecordingEntry>,
    ): List<SharedRecordingEntry>? {
        val entries = ArrayList<SharedRecordingEntry>(candidates.size)
        var total = 0L
        for (candidate in candidates) {
            val file = resolveFile(directory, candidate.fileName) ?: return null
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) return null
            val fingerprint = fingerprint(file, SharedRecordingLimits.MAX_FILE_BYTES) ?: return null
            total += fingerprint.size
            if (total > SharedRecordingLimits.MAX_TOTAL_BYTES) return null
            entries.add(
                SharedRecordingEntry(candidate.fileName, fingerprint.size, fingerprint.digest),
            )
        }
        return entries
    }

    private fun serialize(
        serverId: String?,
        generatedAtNanos: Long,
        entries: List<SharedRecordingEntry>,
    ): String = buildString {
        append("version=").append(SharedRecordingLimits.VERSION).append('\n')
        append("server=").append(serverId ?: "").append('\n')
        append("generated=").append(generatedAtNanos).append('\n')
        append("count=").append(entries.size).append('\n')
        for (entry in entries) {
            append(entry.fileName).append(' ')
                .append(entry.sizeBytes).append(' ')
                .append(entry.sha256).append('\n')
        }
    }

    private fun readFromDirectory(directory: Path): SharedManifestReadResult {
        val manifest = when (val result = resolveManifestFile(directory)) {
            is ManifestResolution.Success -> result.path
            ManifestResolution.PathRejected -> return SharedManifestReadResult.PathRejected
        }
        if (!Files.isRegularFile(manifest, LinkOption.NOFOLLOW_LINKS)) {
            return SharedManifestReadResult.ManifestMissing
        }

        return try {
            if (Files.size(manifest) > SharedRecordingLimits.MAX_MANIFEST_BYTES) {
                return SharedManifestReadResult.LimitExceeded
            }
            val bytes = Files.readAllBytes(manifest)
            if (bytes.size > SharedRecordingLimits.MAX_MANIFEST_BYTES) {
                return SharedManifestReadResult.LimitExceeded
            }
            val text = decodeStrict(bytes) ?: return SharedManifestReadResult.InvalidManifest
            parse(text)
        } catch (_: IOException) {
            SharedManifestReadResult.IoError
        } catch (_: SecurityException) {
            SharedManifestReadResult.PathRejected
        }
    }

    private fun parse(text: String): SharedManifestReadResult {
        if (!text.endsWith('\n')) return SharedManifestReadResult.InvalidManifest
        val lines = text.dropLast(1).split('\n')
        if (lines.size < 4) return SharedManifestReadResult.InvalidManifest
        if (!lines[0].startsWith("version=") ||
            !lines[1].startsWith("server=") ||
            !lines[2].startsWith("generated=") ||
            !lines[3].startsWith("count=")
        ) {
            return SharedManifestReadResult.InvalidManifest
        }

        val version = lines[0].removePrefix("version=")
        if (version != SharedRecordingLimits.VERSION.toString()) {
            return SharedManifestReadResult.InvalidManifest
        }
        val serverValue = lines[1].removePrefix("server=")
        val serverId = if (serverValue.isEmpty()) {
            null
        } else {
            when (val parsed = ServerId.parse(serverValue)) {
                is ServerIdResult.Valid -> parsed.id.value
                ServerIdResult.Invalid -> return SharedManifestReadResult.InvalidManifest
            }
        }
        val generatedAtNanos = lines[2].removePrefix("generated=").toLongOrNull()
            ?: return SharedManifestReadResult.InvalidManifest
        val count = lines[3].removePrefix("count=").toIntOrNull()
            ?: return SharedManifestReadResult.InvalidManifest
        if (count < 0 || count > SharedRecordingLimits.MAX_ENTRIES) {
            return SharedManifestReadResult.LimitExceeded
        }
        if (lines.size != 4 + count) return SharedManifestReadResult.InvalidManifest

        val entries = ArrayList<SharedRecordingEntry>(count)
        val seen = HashSet<String>(count)
        var total = 0L
        for (index in 0 until count) {
            val parts = lines[4 + index].split(' ')
            if (parts.size != 3) return SharedManifestReadResult.InvalidManifest
            val fileName = parts[0]
            if (!IntegrityLimits.FILE_NAME_PATTERN.matches(fileName) || !seen.add(fileName)) {
                return SharedManifestReadResult.InvalidManifest
            }
            val size = parts[1].toLongOrNull() ?: return SharedManifestReadResult.InvalidManifest
            if (size < 0 || size > SharedRecordingLimits.MAX_FILE_BYTES) {
                return SharedManifestReadResult.LimitExceeded
            }
            val digest = parts[2]
            if (!IntegrityLimits.DIGEST_PATTERN.matches(digest)) {
                return SharedManifestReadResult.InvalidManifest
            }
            total += size
            if (total > SharedRecordingLimits.MAX_TOTAL_BYTES) {
                return SharedManifestReadResult.LimitExceeded
            }
            entries.add(SharedRecordingEntry(fileName, size, digest))
        }

        return SharedManifestReadResult.Success(
            SharedRecordingManifest(serverId, generatedAtNanos, entries),
        )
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

    private fun fingerprint(path: Path, maxBytes: Long): Fingerprint? = try {
        val digest = MessageDigest.getInstance("SHA-256")
        var size = 0L
        Files.newInputStream(path).use { input ->
            val buffer = ByteArray(SharedRecordingLimits.BUFFER_BYTES)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                size += read.toLong()
                if (size > maxBytes) return null
                digest.update(buffer, 0, read)
            }
        }
        Fingerprint(size, toHex(digest.digest()))
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    } catch (_: NoSuchAlgorithmException) {
        null
    }

    private fun toHex(bytes: ByteArray): String = buildString(bytes.size * 2) {
        for (value in bytes) {
            val unsigned = value.toInt() and 0xff
            append(HEX[unsigned shr 4])
            append(HEX[unsigned and 0x0f])
        }
    }

    private fun writeAtomically(manifest: Path, content: String): Boolean {
        val temporary = try {
            Files.createTempFile(manifest.parent, ".shared-manifest-", ".tmp")
        } catch (_: IOException) {
            return false
        } catch (_: SecurityException) {
            return false
        }
        return try {
            Files.write(temporary, content.toByteArray(StandardCharsets.UTF_8))
            try {
                Files.move(temporary, manifest, ATOMIC_MOVE, REPLACE_EXISTING)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary, manifest, REPLACE_EXISTING)
            }
            true
        } catch (_: IOException) {
            false
        } catch (_: SecurityException) {
            false
        } finally {
            runCatching { Files.deleteIfExists(temporary) }
        }
    }

    private fun publish(temporary: Path, target: Path) {
        try {
            Files.move(temporary, target, ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(temporary, target)
        }
    }

    private fun rollback(published: List<Path>, staged: List<StagedEntry>) {
        for (path in published.asReversed()) runCatching { Files.deleteIfExists(path) }
        for (item in staged) runCatching { Files.deleteIfExists(item.temporary) }
    }

    private fun resolveFile(directory: Path, fileName: String): Path? {
        if (!IntegrityLimits.FILE_NAME_PATTERN.matches(fileName)) return null
        return try {
            when (val resolved = ReplayPaths.resolve(directory, fileName)) {
                is ReplayPathResult.Success -> resolved.path
                is ReplayPathResult.Failure -> null
            }
        } catch (_: IOException) {
            null
        } catch (_: InvalidPathException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }

    private fun resolveManifestFile(directory: Path): ManifestResolution = try {
        val manifest = directory.resolve(SharedRecordingLimits.MANIFEST_FILE_NAME).normalize()
        if (Files.exists(manifest, LinkOption.NOFOLLOW_LINKS) &&
            (!Files.isRegularFile(manifest, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(manifest))
        ) {
            ManifestResolution.PathRejected
        } else {
            ManifestResolution.Success(manifest)
        }
    } catch (_: InvalidPathException) {
        ManifestResolution.PathRejected
    } catch (_: SecurityException) {
        ManifestResolution.PathRejected
    }

    private fun resolveDirectory(root: Path, serverId: String?): DirectoryResolution {
        if (serverId != null) {
            return when (val resolved = ServerRecordingLayout.resolveDirectory(root, serverId)) {
                is ServerRecordingDirectoryResult.Success -> DirectoryResolution.Success(resolved.directory)
                ServerRecordingDirectoryResult.InvalidServerId -> DirectoryResolution.InvalidServerId
                ServerRecordingDirectoryResult.OutsideRoot -> DirectoryResolution.PathRejected
                ServerRecordingDirectoryResult.IoError -> DirectoryResolution.IoError
            }
        }

        return try {
            val base = root.toAbsolutePath().normalize()
            if (!Files.exists(base, LinkOption.NOFOLLOW_LINKS)) {
                DirectoryResolution.DirectoryMissing
            } else if (!Files.isDirectory(base, LinkOption.NOFOLLOW_LINKS)) {
                DirectoryResolution.PathRejected
            } else {
                DirectoryResolution.Success(base.toRealPath())
            }
        } catch (_: IOException) {
            DirectoryResolution.IoError
        } catch (_: InvalidPathException) {
            DirectoryResolution.PathRejected
        } catch (_: SecurityException) {
            DirectoryResolution.PathRejected
        }
    }

    private fun SharedManifestReadResult.toImportResult(): SharedImportResult = when (this) {
        is SharedManifestReadResult.Success -> error("成功時は変換しません。")
        SharedManifestReadResult.DirectoryMissing -> SharedImportResult.DirectoryMissing
        SharedManifestReadResult.InvalidServerId -> SharedImportResult.InvalidServerId
        SharedManifestReadResult.PathRejected -> SharedImportResult.PathRejected
        SharedManifestReadResult.ManifestMissing -> SharedImportResult.ManifestMissing
        SharedManifestReadResult.InvalidManifest -> SharedImportResult.InvalidManifest
        SharedManifestReadResult.LimitExceeded -> SharedImportResult.LimitExceeded
        SharedManifestReadResult.ServerMismatch -> SharedImportResult.ServerMismatch
        SharedManifestReadResult.IoError -> SharedImportResult.IoError
    }

    private sealed class DirectoryResolution {
        data class Success(val directory: Path) : DirectoryResolution()
        object DirectoryMissing : DirectoryResolution()
        object InvalidServerId : DirectoryResolution()
        object PathRejected : DirectoryResolution()
        object IoError : DirectoryResolution()

        fun toWriteResult(): SharedManifestWriteResult = when (this) {
            is Success -> error("成功時は変換しません。")
            DirectoryMissing -> SharedManifestWriteResult.DirectoryMissing
            InvalidServerId -> SharedManifestWriteResult.InvalidServerId
            PathRejected -> SharedManifestWriteResult.PathRejected
            IoError -> SharedManifestWriteResult.IoError
        }

        fun toReadResult(): SharedManifestReadResult = when (this) {
            is Success -> error("成功時は変換しません。")
            DirectoryMissing -> SharedManifestReadResult.DirectoryMissing
            InvalidServerId -> SharedManifestReadResult.InvalidServerId
            PathRejected -> SharedManifestReadResult.PathRejected
            IoError -> SharedManifestReadResult.IoError
        }

        fun toImportResult(): SharedImportResult = when (this) {
            is Success -> error("成功時は変換しません。")
            DirectoryMissing -> SharedImportResult.DirectoryMissing
            InvalidServerId -> SharedImportResult.InvalidServerId
            PathRejected -> SharedImportResult.PathRejected
            IoError -> SharedImportResult.IoError
        }
    }

    private sealed class ManifestResolution {
        data class Success(val path: Path) : ManifestResolution()
        object PathRejected : ManifestResolution()
    }

    private data class Fingerprint(val size: Long, val digest: String)

    private data class StagedEntry(
        val entry: SharedRecordingEntry,
        val temporary: Path,
        val target: Path,
    )

    private class ImportFailure(val result: SharedImportResult) : Exception()
}
