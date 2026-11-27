package com.woxloi.serverreplay.recording.share

/** 一覧に載せる記録ファイルの情報。絶対パスや内部例外は保持しない。 */
data class SharedRecordingEntry(
    val fileName: String,
    val sizeBytes: Long,
    val sha256: String,
)

/** 共有ディレクトリの記録一覧。serverId が null の場合はルート直下を表す。 */
data class SharedRecordingManifest(
    val serverId: String?,
    val generatedAtNanos: Long,
    val entries: List<SharedRecordingEntry>,
)

/** 一覧ファイルの書き出し結果。 */
sealed class SharedManifestWriteResult {

    /** 固定名の一覧を書き出した。 */
    object Written : SharedManifestWriteResult()

    /** 対象ディレクトリが存在しない。 */
    object DirectoryMissing : SharedManifestWriteResult()

    /** サーバー ID が固定形式ではない。 */
    object InvalidServerId : SharedManifestWriteResult()

    /** 対象ディレクトリまたは一覧ファイルを安全に解決できない。 */
    object PathRejected : SharedManifestWriteResult()

    /** ファイル数、ファイルサイズ、または合計サイズが上限を超えた。 */
    object LimitExceeded : SharedManifestWriteResult()

    /** ファイル操作に失敗した。内部例外の内容は保持しない。 */
    object IoError : SharedManifestWriteResult()
}

/** 一覧ファイルの読み取り結果。 */
sealed class SharedManifestReadResult {

    /** 検証済みの一覧。 */
    data class Success(val manifest: SharedRecordingManifest) : SharedManifestReadResult()

    /** 対象ディレクトリが存在しない。 */
    object DirectoryMissing : SharedManifestReadResult()

    /** サーバー ID が固定形式ではない。 */
    object InvalidServerId : SharedManifestReadResult()

    /** 対象ディレクトリまたは一覧ファイルを安全に解決できない。 */
    object PathRejected : SharedManifestReadResult()

    /** 一覧ファイルが存在しない。 */
    object ManifestMissing : SharedManifestReadResult()

    /** 一覧の形式、ファイル名、ダイジェスト、または重複が不正。 */
    object InvalidManifest : SharedManifestReadResult()

    /** 件数、ファイルサイズ、または合計サイズが上限を超えた。 */
    object LimitExceeded : SharedManifestReadResult()

    /** 期待したサーバー ID と一覧のサーバー ID が一致しない。 */
    object ServerMismatch : SharedManifestReadResult()

    /** ファイル操作に失敗した。内部例外の内容は保持しない。 */
    object IoError : SharedManifestReadResult()
}

/** 共有ディレクトリからの取り込み結果。 */
sealed class SharedImportResult {

    /** [importedFiles] 件と [importedBytes] バイトを公開した。 */
    data class Success(val importedFiles: Int, val importedBytes: Long) : SharedImportResult()

    /** 取得元または公開先のディレクトリが存在しない。 */
    object DirectoryMissing : SharedImportResult()

    /** サーバー ID が固定形式ではない。 */
    object InvalidServerId : SharedImportResult()

    /** ディレクトリ、一覧、またはファイルを安全に解決できない。 */
    object PathRejected : SharedImportResult()

    /** 一覧ファイルが存在しない。 */
    object ManifestMissing : SharedImportResult()

    /** 一覧の形式が不正。 */
    object InvalidManifest : SharedImportResult()

    /** 件数、ファイルサイズ、または合計サイズが上限を超えた。 */
    object LimitExceeded : SharedImportResult()

    /** 期待した取得元サーバー ID と一覧のサーバー ID が一致しない。 */
    object ServerMismatch : SharedImportResult()

    /** 一覧に載っている記録ファイルが存在しない。 */
    object SourceMissing : SharedImportResult()

    /** サイズまたは SHA-256 が一覧と一致しない。 */
    object DigestMismatch : SharedImportResult()

    /** 公開先に同名ファイルが既に存在する。 */
    object TargetExists : SharedImportResult()

    /** ファイル操作に失敗した。内部例外の内容は保持しない。 */
    object IoError : SharedImportResult()
}
