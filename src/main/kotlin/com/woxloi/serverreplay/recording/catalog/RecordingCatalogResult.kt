package com.woxloi.serverreplay.recording.catalog

/** 一覧に含める記録ファイルの情報。絶対パスや内部例外は保持しない。 */
data class RecordingEntry(
    val fileName: String,
    val sizeBytes: Long,
    val manifestPresent: Boolean,
)

/** 記録一覧の取得結果。 */
sealed class RecordingCatalogResult {

    /**
     * ファイル名の昇順で並べた一覧。
     *
     * [truncated] が true の場合、上限を超えたエントリがあるため
     * 返された一覧は固定長の先頭部分です。
     */
    data class Success(val entries: List<RecordingEntry>, val truncated: Boolean) : RecordingCatalogResult()

    /** 指定されたディレクトリが存在しない。 */
    object DirectoryMissing : RecordingCatalogResult()

    /** サーバー ID が固定形式ではない。 */
    object InvalidServerId : RecordingCatalogResult()

    /** 指定されたサーバーディレクトリを安全に解決できない。 */
    object PathRejected : RecordingCatalogResult()

    /** ディレクトリの読み取りに失敗した。内部例外の内容は保持しない。 */
    object IoError : RecordingCatalogResult()
}
