package com.woxloi.serverreplay.recording.chunk

/** チャンク分割の結果。 */
sealed class ChunkSplitResult {

    /** 指定条件が固定形式に適合しない。 */
    object InvalidArgument : ChunkSplitResult()

    /** 元ファイル名が固定形式ではない。 */
    object InvalidSourceFileName : ChunkSplitResult()

    /** 元ファイルが見つからない。 */
    object SourceMissing : ChunkSplitResult()

    /** 元ファイルを形式 v1 として読み込めない。 */
    object InvalidSourceFormat : ChunkSplitResult()

    /** イベント数またはチャンク数が上限を超えた。 */
    object LimitExceeded : ChunkSplitResult()

    /** ファイル操作に失敗した。内部例外の内容は保持しない。 */
    object IoError : ChunkSplitResult()

    /** 分割完了。不変の一覧を返す。 */
    data class Success(val manifest: ChunkManifest) : ChunkSplitResult()
}

/** チャンク一覧と実ファイルの検証結果。 */
sealed class ChunkVerification {

    /** 一覧ファイル名が固定形式ではない。 */
    object InvalidManifestFileName : ChunkVerification()

    /** 一覧ファイルが見つからない。 */
    object ManifestMissing : ChunkVerification()

    /** 一覧の形式または内容が不正。 */
    object InvalidManifest : ChunkVerification()

    /** チャンクファイルが見つからない。 */
    object ChunkMissing : ChunkVerification()

    /** チャンクファイルのサイズが一覧と一致しない。 */
    data class SizeMismatch(val fileName: String, val expected: Long, val actual: Long) : ChunkVerification()

    /** チャンクファイルのダイジェストが一覧と一致しない。 */
    data class DigestMismatch(val fileName: String) : ChunkVerification()

    /** ファイル操作に失敗した。内部例外の内容は保持しない。 */
    object IoError : ChunkVerification()

    /** すべてのチャンクが一覧と一致した。 */
    data class Verified(val manifest: ChunkManifest) : ChunkVerification()
}

/** チャンク再結合の結果。 */
sealed class ChunkJoinResult {

    /** 出力ファイル名が固定形式ではない、または入力チャンクと衝突する。 */
    object InvalidTargetFileName : ChunkJoinResult()

    /** 出力ファイルが既に存在する。上書きは行わない。 */
    object TargetExists : ChunkJoinResult()

    /** 一覧ファイル名が固定形式ではない。 */
    object InvalidManifestFileName : ChunkJoinResult()

    /** 一覧ファイルが見つからない。 */
    object ManifestMissing : ChunkJoinResult()

    /** 一覧の形式または内容が不正。 */
    object InvalidManifest : ChunkJoinResult()

    /** チャンクファイルが見つからない。 */
    object ChunkMissing : ChunkJoinResult()

    /** チャンクファイルのサイズが一覧と一致しない。 */
    data class SizeMismatch(val fileName: String, val expected: Long, val actual: Long) : ChunkJoinResult()

    /** チャンクファイルのダイジェストが一覧と一致しない。 */
    data class DigestMismatch(val fileName: String) : ChunkJoinResult()

    /** チャンクを形式 v1 として読み込めない。 */
    data class InvalidChunkFormat(val fileName: String) : ChunkJoinResult()

    /** チャンク内のセッション情報・件数・連番が一覧と一致しない。 */
    data class ChunkMetadataMismatch(val fileName: String) : ChunkJoinResult()

    /** 再結合後のイベント数またはサイズが上限を超えた。 */
    object LimitExceeded : ChunkJoinResult()

    /** ファイル操作に失敗した。内部例外の内容は保持しない。 */
    object IoError : ChunkJoinResult()

    /** 再結合完了。絶対パスは保持しない。 */
    data class Success(val fileName: String, val eventCount: Int, val sizeBytes: Long) : ChunkJoinResult()
}
