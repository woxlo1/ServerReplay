package com.woxloi.serverreplay.recording.index

/** SQLite 記録インデックスの固定値。 */
object RecordingIndexLimits {

    /** インデックスとして扱う固定ファイル名。 */
    const val INDEX_FILE_NAME = "recordings.db"

    /** インデックスのスキーマバージョン。 */
    const val SCHEMA_VERSION = 1

    /** 1 回の再構築で読み込む記録ファイルの上限。 */
    const val MAX_FILES = 1024

    /** 1 回の再構築で読み込むイベントの上限。 */
    const val MAX_EVENTS = 1_000_000

    /** 1 回の再構築で登録する検索テキスト行の上限。 */
    const val MAX_INDEX_ROWS = 1_000_000

    /** 1 つの検索テキストとして保持する先頭文字数。 */
    const val MAX_TEXT_LENGTH = 256

    /** 検索語の最大文字数。 */
    const val MAX_QUERY_LENGTH = 128

    /** 既定の検索結果件数。 */
    const val DEFAULT_RESULT_LIMIT = 20

    /** 検索結果件数の上限。 */
    const val MAX_RESULT_LIMIT = 100
}
