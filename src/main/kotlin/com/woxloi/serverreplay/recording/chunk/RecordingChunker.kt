package com.woxloi.serverreplay.recording.chunk

import com.woxloi.serverreplay.recording.format.RecordingFileReader
import com.woxloi.serverreplay.recording.format.RecordingFileWriter
import com.woxloi.serverreplay.recording.format.RecordingFormatException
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
 * 形式 v1 の記録をイベント数で分割し、固定形式の一覧とダイジェストを書き出す。
 *
 * 分割後の各ファイルも形式 v1 として読み込める。元ファイルは変更せず、
 * 一覧とチャンクは同じディレクトリへ配置する。再結合と再生への接続は別スライスで行う。
 */
object RecordingChunker {

    /** 元ファイルを分割し、一覧を書き出す。 */
    fun split(
        sourceDirectory: Path,
        sourceFileName: String,
        targetDirectory: Path,
        maxEventsPerChunk: Int = ChunkLimits.DEFAULT_MAX_EVENTS_PER_CHUNK,
    ): ChunkSplitResult {
        if (maxEventsPerChunk !in 1..ChunkLimits.MAX_EVENTS_PER_CHUNK) {
            return ChunkSplitResult.InvalidArgument
        }
        if (!ChunkLimits.SOURCE_NAME_PATTERN.matches(sourceFileName)) {
            return ChunkSplitResult.InvalidSourceFileName
        }

        val sourceDir = realDirectory(sourceDirectory) ?: return ChunkSplitResult.IoError
        val targetDir = realDirectory(targetDirectory) ?: return ChunkSplitResult.IoError
        val source = resolveFixed(sourceDir, sourceFileName, ChunkLimits.SOURCE_NAME_PATTERN)
            ?: return ChunkSplitResult.IoError
        if (!Files.isRegularFile(source, LinkOption.NOFOLLOW_LINKS)) {
            return ChunkSplitResult.SourceMissing
        }

        val recording = try {
            Files.newInputStream(source).use { RecordingFileReader.read(it) }
        } catch (_: Exception) {
            return ChunkSplitResult.InvalidSourceFormat
        }
        if (!ChunkLimits.SESSION_ID_PATTERN.matches(recording.sessionId) || recording.events.isEmpty()) {
            return ChunkSplitResult.InvalidSourceFormat
        }

        val chunkCount = (recording.events.size + maxEventsPerChunk - 1) / maxEventsPerChunk
        if (chunkCount > ChunkLimits.MAX_CHUNKS) {
            return ChunkSplitResult.LimitExceeded
        }

        val base = sourceFileName.removeSuffix(".srr")
        val manifestFileName = base + ChunkLimits.MANIFEST_EXTENSION
        val manifestPath = resolveFixed(targetDir, manifestFileName, ChunkLimits.MANIFEST_NAME_PATTERN)
            ?: return ChunkSplitResult.IoError

        val written = mutableListOf<Path>()
        return try {
            val entries = mutableListOf<ChunkEntry>()
            for (index in 1..chunkCount) {
                val fileName = "$base.chunk-%04d.srr".format(index)
                val target = resolveFixed(targetDir, fileName, ChunkLimits.CHUNK_NAME_PATTERN)
                    ?: throw IOException()
                val chunkEvents = recording.events.drop((index - 1) * maxEventsPerChunk).take(maxEventsPerChunk)
                val temporary = Files.createTempFile(targetDir, ".chunk-", ".tmp")
                try {
                    Files.newOutputStream(temporary).use { output ->
                        RecordingFileWriter(output, recording.sessionId, recording.createdAtNanos).use { writer ->
                            chunkEvents.forEach(writer::write)
                        }
                    }
                    val size = Files.size(temporary)
                    if (size > ChunkLimits.MAX_CHUNK_BYTES) {
                        throw IOException()
                    }
                    moveAtomically(temporary, target)
                    written.add(target)
                    entries.add(ChunkEntry(
                        fileName = fileName,
                        index = index,
                        firstSequence = chunkEvents.first().sequence,
                        lastSequence = chunkEvents.last().sequence,
                        eventCount = chunkEvents.size,
                        sizeBytes = size,
                        sha256 = fingerprint(target) ?: throw IOException(),
                    ))
                } finally {
                    runCatching { Files.deleteIfExists(temporary) }
                }
            }

            val manifest = ChunkManifest(
                sourceFileName = sourceFileName,
                sessionId = recording.sessionId,
                createdAtNanos = recording.createdAtNanos,
                totalEvents = recording.events.size,
                chunks = entries.toList(),
            )
            if (!writeAtomically(manifestPath, render(manifest))) {
                throw IOException()
            }
            ChunkSplitResult.Success(manifest)
        } catch (_: IOException) {
            cleanup(written)
            ChunkSplitResult.IoError
        } catch (_: SecurityException) {
            cleanup(written)
            ChunkSplitResult.IoError
        }
    }

    /** 一覧と実際のチャンクファイルが一致することを検証する。 */
    fun verify(directory: Path, manifestFileName: String): ChunkVerification {
        val base = realDirectory(directory) ?: return ChunkVerification.IoError
        val manifest = resolveFixed(base, manifestFileName, ChunkLimits.MANIFEST_NAME_PATTERN)
            ?: return ChunkVerification.InvalidManifestFileName
        if (!Files.isRegularFile(manifest, LinkOption.NOFOLLOW_LINKS)) {
            return ChunkVerification.ManifestMissing
        }

        val parsed = try {
            if (Files.size(manifest) > ChunkLimits.MAX_MANIFEST_BYTES) {
                return ChunkVerification.InvalidManifest
            }
            parse(decodeStrict(Files.readAllBytes(manifest)) ?: return ChunkVerification.InvalidManifest)
        } catch (_: IOException) {
            return ChunkVerification.IoError
        } catch (_: SecurityException) {
            return ChunkVerification.IoError
        } ?: return ChunkVerification.InvalidManifest

        return try {
            for (entry in parsed.chunks) {
                val chunk = resolveFixed(base, entry.fileName, ChunkLimits.CHUNK_NAME_PATTERN)
                    ?: return ChunkVerification.InvalidManifest
                if (!Files.isRegularFile(chunk, LinkOption.NOFOLLOW_LINKS)) {
                    return ChunkVerification.ChunkMissing
                }
                val actualSize = Files.size(chunk)
                if (actualSize > ChunkLimits.MAX_CHUNK_BYTES || actualSize != entry.sizeBytes) {
                    return ChunkVerification.SizeMismatch(entry.fileName, entry.sizeBytes, actualSize)
                }
                val digest = fingerprint(chunk) ?: return ChunkVerification.IoError
                if (digest != entry.sha256) {
                    return ChunkVerification.DigestMismatch(entry.fileName)
                }
            }
            ChunkVerification.Verified(parsed)
        } catch (_: IOException) {
            ChunkVerification.IoError
        } catch (_: SecurityException) {
            ChunkVerification.IoError
        }
    }

    /**
     * 検証済みのチャンクを形式 v1 の 1 ファイルへ再結合する。
     *
     * 出力名を省略した場合の一覧の `source` を使う。既存ファイルは上書きせず、
     * 入力チャンクと同じ名前も出力に使わない。成功時はファイル名と件数のみを返す。
     */
    fun join(
        directory: Path,
        manifestFileName: String,
        targetFileName: String? = null,
    ): ChunkJoinResult {
        if (targetFileName != null && !ChunkLimits.SOURCE_NAME_PATTERN.matches(targetFileName)) {
            return ChunkJoinResult.InvalidTargetFileName
        }
        return when (val verified = verify(directory, manifestFileName)) {
            is ChunkVerification.Verified -> joinVerified(directory, verified.manifest, targetFileName)
            ChunkVerification.InvalidManifestFileName -> ChunkJoinResult.InvalidManifestFileName
            ChunkVerification.ManifestMissing -> ChunkJoinResult.ManifestMissing
            ChunkVerification.InvalidManifest -> ChunkJoinResult.InvalidManifest
            ChunkVerification.ChunkMissing -> ChunkJoinResult.ChunkMissing
            is ChunkVerification.SizeMismatch -> ChunkJoinResult.SizeMismatch(
                verified.fileName,
                verified.expected,
                verified.actual,
            )
            is ChunkVerification.DigestMismatch -> ChunkJoinResult.DigestMismatch(verified.fileName)
            ChunkVerification.IoError -> ChunkJoinResult.IoError
        }
    }

    private fun joinVerified(
        directory: Path,
        manifest: ChunkManifest,
        targetFileName: String?,
    ): ChunkJoinResult {
        val outputName = targetFileName ?: manifest.sourceFileName
        if (!ChunkLimits.SOURCE_NAME_PATTERN.matches(outputName) ||
            manifest.chunks.any { it.fileName == outputName }
        ) {
            return ChunkJoinResult.InvalidTargetFileName
        }
        if (manifest.totalEvents > ChunkLimits.MAX_REJOINED_EVENTS ||
            manifest.chunks.sumOf { it.sizeBytes } > ChunkLimits.MAX_REJOINED_BYTES
        ) {
            return ChunkJoinResult.LimitExceeded
        }

        val base = realDirectory(directory) ?: return ChunkJoinResult.IoError
        val target = resolveFixed(base, outputName, ChunkLimits.SOURCE_NAME_PATTERN)
            ?: return ChunkJoinResult.IoError
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
            return ChunkJoinResult.TargetExists
        }
        val temporary = try {
            Files.createTempFile(base, ".rejoin-", ".tmp")
        } catch (_: IOException) {
            return ChunkJoinResult.IoError
        } catch (_: SecurityException) {
            return ChunkJoinResult.IoError
        }

        var previousLastSequence: Long? = null
        return try {
            Files.newOutputStream(temporary).use { output ->
                RecordingFileWriter(output, manifest.sessionId, manifest.createdAtNanos).use { writer ->
                    for (entry in manifest.chunks) {
                        val chunk = resolveFixed(base, entry.fileName, ChunkLimits.CHUNK_NAME_PATTERN)
                            ?: return ChunkJoinResult.ChunkMetadataMismatch(entry.fileName)
                        val recording = try {
                            Files.newInputStream(chunk).use { RecordingFileReader.read(it) }
                        } catch (_: RecordingFormatException) {
                            return ChunkJoinResult.InvalidChunkFormat(entry.fileName)
                        } catch (_: IOException) {
                            return ChunkJoinResult.IoError
                        } catch (_: SecurityException) {
                            return ChunkJoinResult.IoError
                        }
                        val events = recording.events
                        if (recording.sessionId != manifest.sessionId ||
                            recording.createdAtNanos != manifest.createdAtNanos ||
                            events.size != entry.eventCount ||
                            events.firstOrNull()?.sequence != entry.firstSequence ||
                            events.lastOrNull()?.sequence != entry.lastSequence
                        ) {
                            return ChunkJoinResult.ChunkMetadataMismatch(entry.fileName)
                        }
                        for (index in 1 until events.size) {
                            if (events[index - 1].sequence >= events[index].sequence) {
                                return ChunkJoinResult.ChunkMetadataMismatch(entry.fileName)
                            }
                        }
                        val previous = previousLastSequence
                        if (previous != null && events.first().sequence <= previous) {
                            return ChunkJoinResult.ChunkMetadataMismatch(entry.fileName)
                        }
                        previousLastSequence = events.last().sequence
                        events.forEach(writer::write)
                    }
                }
            }
            val size = Files.size(temporary)
            if (size > ChunkLimits.MAX_REJOINED_BYTES) {
                return ChunkJoinResult.LimitExceeded
            }
            moveNewAtomically(temporary, target)
            ChunkJoinResult.Success(outputName, manifest.totalEvents, size)
        } catch (_: IOException) {
            ChunkJoinResult.IoError
        } catch (_: SecurityException) {
            ChunkJoinResult.IoError
        } finally {
            runCatching { Files.deleteIfExists(temporary) }
        }
    }

    private fun realDirectory(directory: Path): Path? = try {
        val base = directory.toAbsolutePath().normalize()
        if (!Files.isDirectory(base, LinkOption.NOFOLLOW_LINKS)) null else base.toRealPath()
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }

    private fun resolveFixed(directory: Path, fileName: String, pattern: Regex): Path? {
        if (!pattern.matches(fileName)) return null
        return try {
            val candidate = directory.resolve(fileName).normalize()
            if (!candidate.startsWith(directory)) return null
            if (Files.exists(candidate, LinkOption.NOFOLLOW_LINKS) &&
                !candidate.toRealPath().startsWith(directory)
            ) {
                return null
            }
            candidate
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }

    private fun moveAtomically(source: Path, target: Path) {
        try {
            Files.move(source, target, REPLACE_EXISTING, ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source, target, REPLACE_EXISTING)
        }
    }

    /** 既存ファイルを置き換えずに公開する。競合が発生した場合は例外を呼び出し側へ渡す。 */
    private fun moveNewAtomically(source: Path, target: Path) {
        try {
            Files.move(source, target, ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source, target)
        }
    }

    private fun writeAtomically(target: Path, content: String): Boolean {
        val temporary = try {
            Files.createTempFile(target.parent, ".chunks-", ".tmp")
        } catch (_: IOException) {
            return false
        } catch (_: SecurityException) {
            return false
        }
        return try {
            Files.write(temporary, content.toByteArray(StandardCharsets.UTF_8))
            moveAtomically(temporary, target)
            true
        } catch (_: IOException) {
            false
        } catch (_: SecurityException) {
            false
        } finally {
            runCatching { Files.deleteIfExists(temporary) }
        }
    }

    private fun cleanup(paths: List<Path>) {
        paths.forEach { runCatching { Files.deleteIfExists(it) } }
    }

    private fun fingerprint(path: Path): String? = try {
        val digest = MessageDigest.getInstance("SHA-256")
        DigestInputStream(Files.newInputStream(path), digest).use { input ->
            val buffer = ByteArray(8192)
            while (input.read(buffer) >= 0) {
                // ダイジェストの更新はストリームが行う。
            }
        }
        toHex(digest.digest())
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }

    private fun toHex(bytes: ByteArray): String = buildString(bytes.size * 2) {
        val hex = "0123456789abcdef"
        for (value in bytes) {
            val unsigned = value.toInt() and 0xff
            append(hex[unsigned shr 4])
            append(hex[unsigned and 0x0f])
        }
    }

    private fun render(manifest: ChunkManifest): String = buildString {
        append("version=").append(ChunkLimits.VERSION).append('\n')
        append("source=").append(manifest.sourceFileName).append('\n')
        append("session=").append(manifest.sessionId).append('\n')
        append("created=").append(manifest.createdAtNanos).append('\n')
        append("events=").append(manifest.totalEvents).append('\n')
        append("chunks=").append(manifest.chunks.size).append('\n')
        manifest.chunks.forEach { entry ->
            append("chunk=")
                .append(entry.index).append('|')
                .append(entry.fileName).append('|')
                .append(entry.firstSequence).append('|')
                .append(entry.lastSequence).append('|')
                .append(entry.eventCount).append('|')
                .append(entry.sizeBytes).append('|')
                .append(entry.sha256).append('\n')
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

    private fun parse(text: String): ChunkManifest? {
        if (!text.endsWith('\n')) return null
        val lines = text.dropLast(1).split('\n')
        if (lines.size < 6) return null
        val keys = listOf("version=", "source=", "session=", "created=", "events=", "chunks=")
        for (index in keys.indices) {
            if (!lines[index].startsWith(keys[index])) return null
        }

        val version = lines[0].removePrefix("version=")
        if (version != ChunkLimits.VERSION.toString()) return null
        val sourceFileName = lines[1].removePrefix("source=")
        if (!ChunkLimits.SOURCE_NAME_PATTERN.matches(sourceFileName)) return null
        val sessionId = lines[2].removePrefix("session=")
        if (!ChunkLimits.SESSION_ID_PATTERN.matches(sessionId)) return null
        val createdAtNanos = lines[3].removePrefix("created=").toLongOrNull() ?: return null
        val totalEvents = lines[4].removePrefix("events=").toIntOrNull() ?: return null
        val chunkCount = lines[5].removePrefix("chunks=").toIntOrNull() ?: return null
        if (totalEvents <= 0 || chunkCount !in 1..ChunkLimits.MAX_CHUNKS) return null
        if (lines.size != 6 + chunkCount) return null

        val base = sourceFileName.removeSuffix(".srr")
        val entries = mutableListOf<ChunkEntry>()
        for (index in 1..chunkCount) {
            val fields = lines[5 + index].removePrefix("chunk=").split('|')
            if (fields.size != 7) return null
            val parsedIndex = fields[0].toIntOrNull() ?: return null
            val fileName = fields[1]
            val first = fields[2].toLongOrNull() ?: return null
            val last = fields[3].toLongOrNull() ?: return null
            val eventCount = fields[4].toIntOrNull() ?: return null
            val size = fields[5].toLongOrNull() ?: return null
            val digest = fields[6]
            if (parsedIndex != index || fileName != "$base.chunk-%04d.srr".format(index)) return null
            if (first > last || eventCount <= 0 || eventCount > ChunkLimits.MAX_EVENTS_PER_CHUNK) return null
            if (size <= 0 || size > ChunkLimits.MAX_CHUNK_BYTES) return null
            if (!ChunkLimits.DIGEST_PATTERN.matches(digest)) return null
            entries.add(ChunkEntry(
                fileName = fileName,
                index = index,
                firstSequence = first,
                lastSequence = last,
                eventCount = eventCount,
                sizeBytes = size,
                sha256 = digest,
            ))
        }
        if (entries.sumOf { it.eventCount } != totalEvents) return null
        return ChunkManifest(sourceFileName, sessionId, createdAtNanos, totalEvents, entries.toList())
    }
}
