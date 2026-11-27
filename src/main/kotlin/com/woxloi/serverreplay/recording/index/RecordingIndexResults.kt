package com.woxloi.serverreplay.recording.index

/** インデックスに登録した記録ファイルの情報。絶対パスは保持しない。 */
data class IndexedRecording(
    val fileName: String,
    val sessionId: String,
    val createdAtNanos: Long,
    val sizeBytes: Long,
    val eventCount: Int,
    val manifestPresent: Boolean,
)

/** 検索結果の 1 件。絶対パスや内部例外は保持しない。 */
data class IndexSearchHit(
    val fileName: String,
    val sequence: Long,
    val type: String,
    val world: String?,
    val matchedText: String,
)

/** インデックス再構築の結果。 */
sealed class RecordingIndexRebuildResult {

    /** [indexedFiles] 件のファイルと [indexedEvents] 件のイベントを登録した。 */
    data class Success(val indexedFiles: Int, val indexedEvents: Int) : RecordingIndexRebuildResult()

    /** 対象ディレクトリが存在しない。 */
    object DirectoryMissing : RecordingIndexRebuildResult()

    /** サーバー ID が固定形式ではない。 */
    object InvalidServerId : RecordingIndexRebuildResult()

    /** 対象ディレクトリまたはインデックスファイルを安全に解決できない。 */
    object PathRejected : RecordingIndexRebuildResult()

    /** ファイルの読み取りに失敗した。 */
    object IoError : RecordingIndexRebuildResult()

    /** 形式 v1 として読み込めない記録ファイルがあった。 */
    object InvalidRecordingFormat : RecordingIndexRebuildResult()

    /** ファイル数、イベント数、または登録行数が上限を超えた。 */
    object LimitExceeded : RecordingIndexRebuildResult()

    /** SQLite ドライバやネイティブライブラリを利用できない。 */
    object DatabaseUnavailable : RecordingIndexRebuildResult()

    /** 一時データベースの作成、検証、または公開に失敗した。 */
    object DatabaseWriteFailed : RecordingIndexRebuildResult()
}

/** インデックス検索の結果。 */
sealed class RecordingIndexSearchResult {

    /**
     * [hits] はファイル名、連番、行番号の昇順。
     * [truncated] が true の場合、上限を超える一致があるため先頭部分だけを返す。
     */
    data class Success(val hits: List<IndexSearchHit>, val truncated: Boolean) : RecordingIndexSearchResult()

    /** 検索語または結果件数が不正。 */
    object InvalidQuery : RecordingIndexSearchResult()

    /** 対象ディレクトリが存在しない。 */
    object DirectoryMissing : RecordingIndexSearchResult()

    /** サーバー ID が固定形式ではない。 */
    object InvalidServerId : RecordingIndexSearchResult()

    /** 対象ディレクトリまたはインデックスファイルを安全に解決できない。 */
    object PathRejected : RecordingIndexSearchResult()

    /** インデックスファイルが存在しない。 */
    object IndexMissing : RecordingIndexSearchResult()

    /** ファイルの読み取りに失敗した。 */
    object IoError : RecordingIndexSearchResult()

    /** インデックスのスキーマバージョンが不一致、またはデータベースが破損している。 */
    object SchemaMismatch : RecordingIndexSearchResult()

    /** SQLite ドライバやネイティブライブラリを利用できない。 */
    object DatabaseUnavailable : RecordingIndexSearchResult()
}
