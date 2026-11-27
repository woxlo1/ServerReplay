package com.woxloi.serverreplay.command.debug

import com.woxloi.serverreplay.replay.file.ReplaySession

/** デバッグ対象の再生セッションを読み込む境界。理由は生の例外ではなく結果型で返す。 */
interface DebugSessionSource {

    /** 指定ファイル名から検査用セッションを読み込む。 */
    fun load(fileName: String): DebugSessionResult
}

/** [DebugSessionSource.load] の結果。 */
sealed class DebugSessionResult {

    data class Success(val session: ReplaySession) : DebugSessionResult()

    /** ファイル名または解決先が不正。 */
    object PathRejected : DebugSessionResult()

    /** ファイルが存在しない、破損している、または形式が不正。 */
    object ReadFailed : DebugSessionResult()
}
