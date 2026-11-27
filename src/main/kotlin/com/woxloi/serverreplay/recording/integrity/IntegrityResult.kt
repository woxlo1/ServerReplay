package com.woxloi.serverreplay.recording.integrity

/** マニフェスト書き出しの結果。失敗理由は例外ではなく結果型で返す。 */
sealed class ManifestWriteResult {

    /** マニフェストを書き出した。 */
    object Written : ManifestWriteResult()

    /** 対象の記録ファイルが存在しない。 */
    object RecordingMissing : ManifestWriteResult()

    /** ファイル名が固定形式ではない。 */
    object InvalidFileName : ManifestWriteResult()

    /** ファイル操作に失敗した。内部例外の内容は保持しない。 */
    data class IoError(val reason: String) : ManifestWriteResult()
}

/** 記録ファイルとマニフェストの完全一致検証結果。 */
sealed class IntegrityVerification {

    /** サイズとダイジェストが一致した。 */
    object Verified : IntegrityVerification()

    /** 対象の記録ファイルが存在しない。 */
    object RecordingMissing : IntegrityVerification()

    /** 指定されたファイル名が固定形式ではない。 */
    object InvalidFileName : IntegrityVerification()

    /** マニフェストが存在しない。 */
    object ManifestMissing : IntegrityVerification()

    /** マニフェストの形式が不正。 */
    object InvalidManifest : IntegrityVerification()

    /** マニフェストに記録されたファイル名と指定名が異なる。 */
    object FileNameMismatch : IntegrityVerification()

    /** サイズが一致しない。 */
    data class SizeMismatch(val expected: Long, val actual: Long) : IntegrityVerification()

    /** ダイジェストが一致しない。 */
    object DigestMismatch : IntegrityVerification()

    /** ファイル操作に失敗した。内部例外の内容は保持しない。 */
    data class IoError(val reason: String) : IntegrityVerification()
}
