package com.woxloi.serverreplay.replay.playback

import com.woxloi.serverreplay.replay.model.ReplayBlockChange

/** サーバー不要のブロック再生プラン作成結果。 */
sealed class ReplayBlockPlaybackPlanResult {

    /** 検証済みの変更一覧。 */
    data class Success(val changes: List<ReplayBlockChange>) : ReplayBlockPlaybackPlanResult()

    /** 検証失敗。理由は日本語のコンソールメッセージである。 */
    data class Failure(val reason: String) : ReplayBlockPlaybackPlanResult()
}
