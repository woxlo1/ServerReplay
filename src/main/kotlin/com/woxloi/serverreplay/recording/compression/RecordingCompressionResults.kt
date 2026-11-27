package com.woxloi.serverreplay.recording.compression

/** 記録ファイルの圧縮結果。 */
sealed class RecordingCompressionResult {

    /** 圧縮レベルが範囲外。 */
    object InvalidLevel : RecordingCompressionResult()

    /** 未圧縮ファイル名が固定形式ではない。 */
    object InvalidSourceFileName : RecordingCompressionResult()

    /** 圧縮ファイル名が固定形式ではない。 */
    object InvalidTargetFileName : RecordingCompressionResult()

    /** 未圧縮ファイルが見つからない。 */
    object SourceMissing : RecordingCompressionResult()

    /** 出力ファイルが既に存在する。上書きは行わない。 */
    object TargetExists : RecordingCompressionResult()

    /** 入力または出力がサイズ上限を超えた。 */
    object LimitExceeded : RecordingCompressionResult()

    /** Zstandard のネイティブライブラリを読み込めない。 */
    object UnsupportedNativeLibrary : RecordingCompressionResult()

    /** 圧縮処理そのものが失敗した。内部例外の内容は保持しない。 */
    object CodecError : RecordingCompressionResult()

    /** ファイル操作に失敗した。内部例外の内容は保持しない。 */
    object IoError : RecordingCompressionResult()

    /** 圧縮完了。絶対パスは保持しない。 */
    data class Success(
        val fileName: String,
        val sourceBytes: Long,
        val compressedBytes: Long,
    ) : RecordingCompressionResult()
}

/** 圧縮記録ファイルの展開結果。 */
sealed class RecordingDecompressionResult {

    /** 圧縮ファイル名が固定形式ではない。 */
    object InvalidSourceFileName : RecordingDecompressionResult()

    /** 展開先ファイル名が固定形式ではない。 */
    object InvalidTargetFileName : RecordingDecompressionResult()

    /** 圧縮ファイルが見つからない。 */
    object SourceMissing : RecordingDecompressionResult()

    /** 出力ファイルが既に存在する。上書きは行わない。 */
    object TargetExists : RecordingDecompressionResult()

    /** 入力または展開後サイズが上限を超えた。 */
    object LimitExceeded : RecordingDecompressionResult()

    /** コンテナの識別子、バージョン、またはヘッダーが不正。 */
    object InvalidContainer : RecordingDecompressionResult()

    /** Zstandard のデータが不正。 */
    object InvalidData : RecordingDecompressionResult()

    /** ヘッダーの展開後サイズと実際のサイズが一致しない。 */
    data class SizeMismatch(val expected: Long, val actual: Long) : RecordingDecompressionResult()

    /** 展開結果の SHA-256 がヘッダーと一致しない。 */
    object DigestMismatch : RecordingDecompressionResult()

    /** 展開結果が形式 v1 の記録として読み込めない。 */
    object InvalidRecordingFormat : RecordingDecompressionResult()

    /** Zstandard のネイティブライブラリを読み込めない。 */
    object UnsupportedNativeLibrary : RecordingDecompressionResult()

    /** 展開処理そのものが失敗した。内部例外の内容は保持しない。 */
    object CodecError : RecordingDecompressionResult()

    /** ファイル操作に失敗した。内部例外の内容は保持しない。 */
    object IoError : RecordingDecompressionResult()

    /** 展開完了。絶対パスは保持しない。 */
    data class Success(
        val fileName: String,
        val compressedBytes: Long,
        val outputBytes: Long,
    ) : RecordingDecompressionResult()
}
