package com.woxloi.serverreplay.recording.compression

import com.woxloi.serverreplay.recording.format.RecordingFileReader
import com.woxloi.serverreplay.recording.format.RecordingFormat
import java.nio.charset.StandardCharsets

/** 記録ファイルの Zstandard 圧縮コンテナに関する固定値。 */
object RecordingCompressionLimits {

    /** コンテナ形式バージョン。 */
    const val VERSION = 1

    /** 8 バイトの識別子。 */
    val MAGIC: ByteArray = "SRZSTD01".toByteArray(StandardCharsets.US_ASCII)

    /** ヘッダー長。識別子 8 + バージョン 4 + 展開後サイズ 8 + SHA-256 32。 */
    const val HEADER_SIZE = 8 + Int.SIZE_BYTES + Long.SIZE_BYTES + 32

    /** 圧縮レベルの範囲。上端で CPU 時間を制限する。 */
    const val MIN_LEVEL = 1
    const val MAX_LEVEL = 19
    const val DEFAULT_LEVEL = 3

    /** 未圧縮ファイルのサイズ上限。 */
    const val MAX_SOURCE_BYTES = RecordingFileReader.MAX_FILE_SIZE

    /** 圧縮ファイルのサイズ上限。 */
    const val MAX_COMPRESSED_BYTES = RecordingFileReader.MAX_FILE_SIZE

    /** 展開後ファイルのサイズ上限。 */
    const val MAX_DECOMPRESSED_BYTES = RecordingFileReader.MAX_FILE_SIZE

    /** 未圧縮の記録ファイル名。 */
    val SOURCE_NAME_PATTERN = Regex("[A-Za-z0-9_-]+${Regex.escape(RecordingFormat.EXTENSION)}")

    /** 圧縮記録ファイル名。 */
    val COMPRESSED_NAME_PATTERN = Regex("[A-Za-z0-9_-]+${Regex.escape(RecordingFormat.EXTENSION)}\\.zst")
}
