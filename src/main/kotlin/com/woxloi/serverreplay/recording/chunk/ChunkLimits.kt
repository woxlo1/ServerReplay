package com.woxloi.serverreplay.recording.chunk

import com.woxloi.serverreplay.recording.format.RecordingFormat

/** 記録のチャンク分割に関する固定値。 */
object ChunkLimits {

    /** チャンク一覧の形式バージョン。 */
    const val VERSION = 1

    /** 1 チャンクの既定の最大イベント数。 */
    const val DEFAULT_MAX_EVENTS_PER_CHUNK = 4096

    /** 1 チャンクの最大イベント数。 */
    const val MAX_EVENTS_PER_CHUNK = 16_384

    /** 1 セッションの最大チャンク数。 */
    const val MAX_CHUNKS = 256

    /** 1 チャンクファイルの最大バイト数。 */
    const val MAX_CHUNK_BYTES = 64L * 1024L * 1024L

    /** 一覧ファイルの最大バイト数。 */
    const val MAX_MANIFEST_BYTES = 32 * 1024

    /** 一覧ファイルの拡張子。 */
    const val MANIFEST_EXTENSION = ".chunks.txt"

    /** セッション ID の固定形式。改行や区切り記号を許さない。 */
    val SESSION_ID_PATTERN = Regex("[A-Za-z0-9_-]{1,128}")

    /** 元ファイル名の固定形式。 */
    val SOURCE_NAME_PATTERN = Regex("[A-Za-z0-9_-]+${Regex.escape(RecordingFormat.EXTENSION)}")

    /** チャンクファイル名の固定形式。 */
    val CHUNK_NAME_PATTERN = Regex("[A-Za-z0-9_-]+\\.chunk-[0-9]{4}${Regex.escape(RecordingFormat.EXTENSION)}")

    /** 一覧ファイル名の固定形式。 */
    val MANIFEST_NAME_PATTERN = Regex("[A-Za-z0-9_-]+${Regex.escape(MANIFEST_EXTENSION)}")

    /** 再結合後のファイルサイズ上限。RecordingFileReader の読み込み上限と同じ。 */
    const val MAX_REJOINED_BYTES = 64L * 1024L * 1024L

    /** 再結合後のイベント数上限。 */
    const val MAX_REJOINED_EVENTS = 1_000_000

    /** 小文字の SHA-256 16 進表記。 */
    val DIGEST_PATTERN = Regex("[0-9a-f]{64}")
}
