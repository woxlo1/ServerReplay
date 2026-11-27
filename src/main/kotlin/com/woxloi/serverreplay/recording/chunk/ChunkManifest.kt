package com.woxloi.serverreplay.recording.chunk

/** 1 チャンクの記録情報。絶対パスや内部例外は保持しない。 */
data class ChunkEntry(
    val fileName: String,
    val index: Int,
    val firstSequence: Long,
    val lastSequence: Long,
    val eventCount: Int,
    val sizeBytes: Long,
    val sha256: String,
)

/** 分割後の記録を説明する不変の一覧。 */
data class ChunkManifest(
    val sourceFileName: String,
    val sessionId: String,
    val createdAtNanos: Long,
    val totalEvents: Int,
    val chunks: List<ChunkEntry>,
) {

    /** 一覧ファイル名。元の記録ファイル名から固定形式で導出する。 */
    val manifestFileName: String
        get() = sourceFileName.removeSuffix(".srr") + ChunkLimits.MANIFEST_EXTENSION
}
