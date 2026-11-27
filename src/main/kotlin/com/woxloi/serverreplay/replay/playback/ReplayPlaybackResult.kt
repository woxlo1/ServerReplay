package com.woxloi.serverreplay.replay.playback

/** リプレイ専用ワールドへのブロック再生結果。 */
sealed class ReplayPlaybackResult {

    /** 適用したブロック数。no-op target では 0 を返す。 */
    abstract val appliedCount: Int

    data class Success(override val appliedCount: Int) : ReplayPlaybackResult()

    /** 失敗時は 1 件も適用していないことを保証する。 */
    data class Failure(val reason: String) : ReplayPlaybackResult() {
        override val appliedCount: Int = 0
    }
}
