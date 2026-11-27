package com.woxloi.serverreplay.recording.compression

import com.github.luben.zstd.ZstdException
import com.github.luben.zstd.ZstdInputStream
import com.github.luben.zstd.ZstdOutputStream
import com.woxloi.serverreplay.recording.format.RecordingFileReader
import com.woxloi.serverreplay.recording.format.RecordingFormatException
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardOpenOption.WRITE
import java.security.DigestInputStream
import java.security.DigestOutputStream
import java.security.MessageDigest

/**
 * 形式 v1 の記録を Zstandard フレーム付きコンテナへ圧縮し、Safety 付きで展開する。
 *
 * コンテナは固定ヘッダー（識別子、バージョン、展開後サイズ、SHA-256）と Zstandard フレームで構成する。
 * 入出力は固定形式のファイル名だけを許し、既存ファイルを上書きしない。
 */
object RecordingCompressor {

    /** 未圧縮の記録を `.srr.zst` へ圧縮する。 */
    fun compress(
        directory: Path,
        sourceFileName: String,
        targetFileName: String,
        level: Int = RecordingCompressionLimits.DEFAULT_LEVEL,
    ): RecordingCompressionResult {
        if (level !in RecordingCompressionLimits.MIN_LEVEL..RecordingCompressionLimits.MAX_LEVEL) {
            return RecordingCompressionResult.InvalidLevel
        }
        if (!RecordingCompressionLimits.SOURCE_NAME_PATTERN.matches(sourceFileName)) {
            return RecordingCompressionResult.InvalidSourceFileName
        }
        if (!RecordingCompressionLimits.COMPRESSED_NAME_PATTERN.matches(targetFileName)) {
            return RecordingCompressionResult.InvalidTargetFileName
        }

        val base = realDirectory(directory) ?: return RecordingCompressionResult.IoError
        val source = resolveFixed(base, sourceFileName, RecordingCompressionLimits.SOURCE_NAME_PATTERN)
            ?: return RecordingCompressionResult.IoError
        if (!Files.isRegularFile(source, LinkOption.NOFOLLOW_LINKS)) {
            return RecordingCompressionResult.SourceMissing
        }
        val target = resolveFixed(base, targetFileName, RecordingCompressionLimits.COMPRESSED_NAME_PATTERN)
            ?: return RecordingCompressionResult.IoError
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
            return RecordingCompressionResult.TargetExists
        }
        val temporary = try {
            Files.createTempFile(base, ".zstd-", ".tmp")
        } catch (_: IOException) {
            return RecordingCompressionResult.IoError
        } catch (_: SecurityException) {
            return RecordingCompressionResult.IoError
        }

        val digest = MessageDigest.getInstance("SHA-256")
        var inputBytes = 0L
        var outputBytes = 0L
        return try {
            Files.newInputStream(source).use { rawInput ->
                DigestInputStream(rawInput, digest).use { checkedInput ->
                    Files.newOutputStream(temporary).use { fileOutput ->
                        val header = DataOutputStream(fileOutput)
                        header.write(RecordingCompressionLimits.MAGIC)
                        header.writeInt(RecordingCompressionLimits.VERSION)
                        header.writeLong(0L)
                        header.write(ByteArray(32))
                        header.flush()
                        ZstdOutputStream(fileOutput, level).use { zstd ->
                            zstd.setChecksum(true)
                            val buffer = ByteArray(8192)
                            while (true) {
                                val read = checkedInput.read(buffer)
                                if (read < 0) break
                                inputBytes += read
                                if (inputBytes > RecordingCompressionLimits.MAX_SOURCE_BYTES) {
                                    return RecordingCompressionResult.LimitExceeded
                                }
                                zstd.write(buffer, 0, read)
                            }
                        }
                    }
                }
            }
            outputBytes = Files.size(temporary)
            if (outputBytes > RecordingCompressionLimits.MAX_COMPRESSED_BYTES) {
                return RecordingCompressionResult.LimitExceeded
            }
            patchHeader(temporary, inputBytes, digest.digest())
            moveNewAtomically(temporary, target)
            RecordingCompressionResult.Success(targetFileName, inputBytes, outputBytes)
        } catch (_: ZstdException) {
            RecordingCompressionResult.CodecError
        } catch (_: UnsatisfiedLinkError) {
            RecordingCompressionResult.UnsupportedNativeLibrary
        } catch (_: ExceptionInInitializerError) {
            RecordingCompressionResult.UnsupportedNativeLibrary
        } catch (_: IOException) {
            RecordingCompressionResult.IoError
        } catch (_: SecurityException) {
            RecordingCompressionResult.IoError
        } finally {
            runCatching { Files.deleteIfExists(temporary) }
        }
    }

    /** `.srr.zst` を検証付きで展開し、形式 v1 の記録として書き出す。 */
    fun decompress(
        directory: Path,
        sourceFileName: String,
        targetFileName: String,
    ): RecordingDecompressionResult {
        if (!RecordingCompressionLimits.COMPRESSED_NAME_PATTERN.matches(sourceFileName)) {
            return RecordingDecompressionResult.InvalidSourceFileName
        }
        if (!RecordingCompressionLimits.SOURCE_NAME_PATTERN.matches(targetFileName)) {
            return RecordingDecompressionResult.InvalidTargetFileName
        }

        val base = realDirectory(directory) ?: return RecordingDecompressionResult.IoError
        val source = resolveFixed(base, sourceFileName, RecordingCompressionLimits.COMPRESSED_NAME_PATTERN)
            ?: return RecordingDecompressionResult.IoError
        if (!Files.isRegularFile(source, LinkOption.NOFOLLOW_LINKS)) {
            return RecordingDecompressionResult.SourceMissing
        }
        val compressedBytes = try {
            Files.size(source)
        } catch (_: IOException) {
            return RecordingDecompressionResult.IoError
        } catch (_: SecurityException) {
            return RecordingDecompressionResult.IoError
        }
        if (compressedBytes > RecordingCompressionLimits.MAX_COMPRESSED_BYTES) {
            return RecordingDecompressionResult.LimitExceeded
        }
        val target = resolveFixed(base, targetFileName, RecordingCompressionLimits.SOURCE_NAME_PATTERN)
            ?: return RecordingDecompressionResult.IoError
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
            return RecordingDecompressionResult.TargetExists
        }
        val temporary = try {
            Files.createTempFile(base, ".zstdout-", ".tmp")
        } catch (_: IOException) {
            return RecordingDecompressionResult.IoError
        } catch (_: SecurityException) {
            return RecordingDecompressionResult.IoError
        }

        val digest = MessageDigest.getInstance("SHA-256")
        var outputBytes = 0L
        return try {
            Files.newInputStream(source).use { rawInput ->
                val header = ByteArray(RecordingCompressionLimits.HEADER_SIZE)
                try {
                    DataInputStream(rawInput).readFully(header)
                } catch (_: EOFException) {
                    return RecordingDecompressionResult.InvalidContainer
                }
                if (!header.copyOf(RecordingCompressionLimits.MAGIC.size)
                    .contentEquals(RecordingCompressionLimits.MAGIC)
                ) {
                    return RecordingDecompressionResult.InvalidContainer
                }
                val versionOffset = RecordingCompressionLimits.MAGIC.size
                val sizeOffset = versionOffset + Int.SIZE_BYTES
                val digestOffset = sizeOffset + Long.SIZE_BYTES
                val version = ByteBuffer.wrap(header, versionOffset, Int.SIZE_BYTES).int
                if (version != RecordingCompressionLimits.VERSION) {
                    return RecordingDecompressionResult.InvalidContainer
                }
                val expectedSize = ByteBuffer.wrap(header, sizeOffset, Long.SIZE_BYTES).long
                if (expectedSize <= 0 || expectedSize > RecordingCompressionLimits.MAX_DECOMPRESSED_BYTES) {
                    return RecordingDecompressionResult.LimitExceeded
                }
                val expectedDigest = header.copyOfRange(digestOffset, RecordingCompressionLimits.HEADER_SIZE)

                Files.newOutputStream(temporary).use { fileOutput ->
                    val bounded = BoundedOutputStream(fileOutput, RecordingCompressionLimits.MAX_DECOMPRESSED_BYTES)
                    DigestOutputStream(bounded, digest).use { checkedOutput ->
                        val zstd = try {
                            ZstdInputStream(rawInput)
                        } catch (_: IOException) {
                            throw InvalidZstdFrame()
                        }
                        zstd.use { decoder ->
                            val buffer = ByteArray(8192)
                            while (true) {
                                val read = try {
                                    decoder.read(buffer)
                                } catch (_: IOException) {
                                    throw InvalidZstdFrame()
                                }
                                if (read < 0) break
                                checkedOutput.write(buffer, 0, read)
                                outputBytes += read
                            }
                        }
                    }
                }
                if (outputBytes != expectedSize) {
                    return RecordingDecompressionResult.SizeMismatch(expectedSize, outputBytes)
                }
                if (!digest.digest().contentEquals(expectedDigest)) {
                    return RecordingDecompressionResult.DigestMismatch
                }
                try {
                    Files.newInputStream(temporary).use { RecordingFileReader.read(it) }
                } catch (_: RecordingFormatException) {
                    return RecordingDecompressionResult.InvalidRecordingFormat
                }
                moveNewAtomically(temporary, target)
                RecordingDecompressionResult.Success(targetFileName, compressedBytes, outputBytes)
            }
        } catch (_: BoundedOutputStream.LimitExceeded) {
            RecordingDecompressionResult.LimitExceeded
        } catch (_: ZstdException) {
            RecordingDecompressionResult.InvalidData
        } catch (_: InvalidZstdFrame) {
            RecordingDecompressionResult.InvalidData
        } catch (_: UnsatisfiedLinkError) {
            RecordingDecompressionResult.UnsupportedNativeLibrary
        } catch (_: ExceptionInInitializerError) {
            RecordingDecompressionResult.UnsupportedNativeLibrary
        } catch (_: IOException) {
            RecordingDecompressionResult.IoError
        } catch (_: SecurityException) {
            RecordingDecompressionResult.IoError
        } finally {
            runCatching { Files.deleteIfExists(temporary) }
        }
    }

    private fun patchHeader(path: Path, size: Long, digest: ByteArray) {
        FileChannel.open(path, WRITE).use { channel ->
            val sizeOffset = (RecordingCompressionLimits.MAGIC.size + Int.SIZE_BYTES).toLong()
            writeFully(channel, longBuffer(size), sizeOffset)
            val digestOffset = sizeOffset + Long.SIZE_BYTES
            writeFully(channel, ByteBuffer.wrap(digest), digestOffset)
        }
    }

    private fun writeFully(channel: FileChannel, buffer: ByteBuffer, position: Long) {
        var offset = position
        while (buffer.hasRemaining()) {
            val written = channel.write(buffer, offset)
            if (written <= 0) throw IOException()
            offset += written
        }
    }

    private fun longBuffer(value: Long): ByteBuffer =
        ByteBuffer.allocate(Long.SIZE_BYTES).putLong(value).also { it.flip() }

    private fun moveNewAtomically(source: Path, target: Path) {
        try {
            Files.move(source, target, ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source, target)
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

    /** 不正な Zstandard フレームをファイル I/O と区別するための内部例外。 */
    private class InvalidZstdFrame : IOException()

    private class BoundedOutputStream(
        private val delegate: OutputStream,
        private val limit: Long,
    ) : OutputStream() {

        var count: Long = 0L
            private set

        override fun write(value: Int) {
            reserve(1L)
            delegate.write(value)
            count += 1L
        }

        override fun write(bytes: ByteArray, offset: Int, length: Int) {
            reserve(length.toLong())
            delegate.write(bytes, offset, length)
            count += length.toLong()
        }

        override fun flush() {
            delegate.flush()
        }

        override fun close() {
            delegate.close()
        }

        private fun reserve(extra: Long) {
            if (count > limit - extra) throw LimitExceeded()
        }

        class LimitExceeded : IOException()
    }
}
