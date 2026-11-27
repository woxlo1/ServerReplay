package com.woxloi.serverreplay.command.export

import com.woxloi.serverreplay.replay.file.ReplaySession

/** カメラエクスポート対象の再生セッションを読み込む境界。 */
interface CameraSessionSource {

    /** 指定ファイル名からエクスポート用セッションを読み込む。 */
    fun load(fileName: String): CameraSessionResult
}

/** [CameraSessionSource.load] の結果。 */
sealed class CameraSessionResult {

    data class Success(val session: ReplaySession) : CameraSessionResult()

    /** ファイル名または解決先が不正。 */
    object PathRejected : CameraSessionResult()

    /** ファイルが存在しない、破損している、または形式が不正。 */
    object ReadFailed : CameraSessionResult()
}
