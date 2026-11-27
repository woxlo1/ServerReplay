package com.woxloi.serverreplay.recording.share

/** 共有ディレクトリ経由の記録受け渡しに使う固定値。 */
object SharedRecordingLimits {

    /** 一覧ファイルの固定名。 */
    const val MANIFEST_FILE_NAME = "shared-recordings.txt"

    /** 一覧ファイルの形式バージョン。 */
    const val VERSION = 1

    /** 一覧ファイルの最大バイト数。 */
    const val MAX_MANIFEST_BYTES = 64 * 1024

    /** 一覧に載せられる記録ファイルの最大件数。 */
    const val MAX_ENTRIES = 1024

    /** 1 ファイルの最大バイト数。 */
    const val MAX_FILE_BYTES = 64L * 1024L * 1024L

    /** 1 回の取り込みで公開する全ファイルの合計最大バイト数。 */
    const val MAX_TOTAL_BYTES = 256L * 1024L * 1024L

    /** ダイジェスト計算のバッファサイズ。 */
    const val BUFFER_BYTES = 8192
}
