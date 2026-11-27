package com.woxloi.serverreplay.recording.integrity

import com.woxloi.serverreplay.recording.format.RecordingFormat

/** 整合性マニフェストの固定値。 */
object IntegrityLimits {

    /** マニフェストの形式バージョン。 */
    const val VERSION = 1

    /** マニフェストの最大バイト数。 */
    const val MAX_MANIFEST_BYTES = 4096

    /** マニフェストの拡張子。 */
    const val MANIFEST_EXTENSION = ".sha256"

    /** ダイジェスト読み取りのバッファサイズ。 */
    const val BUFFER_BYTES = 8192

    /** 許容する記録ファイル名。 */
    val FILE_NAME_PATTERN = Regex("[A-Za-z0-9_-]+${Regex.escape(RecordingFormat.EXTENSION)}")

    /** 小文字の SHA-256 16 進表記。 */
    val DIGEST_PATTERN = Regex("[0-9a-f]{64}")
}
