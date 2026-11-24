package com.woxloi.serverreplay.recording.format

/** 記録ファイル形式の固定値。 */
object RecordingFormat {
    /** ファイル先頭の識別子。 */
    const val MAGIC = "SRREC"

    /** 現在のフォーマットバージョン。 */
    const val VERSION = 1

    /** 記録ファイルの拡張子。 */
    const val EXTENSION = ".srr"
}
