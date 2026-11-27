package com.woxloi.serverreplay.replay.playback

import com.woxloi.serverreplay.replay.model.ReplayContainerState
import com.woxloi.serverreplay.replay.model.ReplayProjectedState

/** コンテナ変更再生計画の結果。1 件でも不正なら Failure になり、1 件も適用しない。 */
sealed class ReplayContainerChangePlaybackPlanResult {
    data class Success(val changes: List<ReplayContainerState>) : ReplayContainerChangePlaybackPlanResult()
    data class Failure(val reason: String) : ReplayContainerChangePlaybackPlanResult()
}

/**
 * 投影状態のコンテナ変更イベントを Bukkit へ渡す前に検証する server-free 処理。
 *
 * 初期コンテナと同じ座標・種別・スロット・個数・総数制約を使う。
 * 同じ座標のブロック変更があるコンテナは投影時に除外済みであることを前提とする。
 */
object ReplayContainerChangePlaybackPlanner {

    fun plan(state: ReplayProjectedState): ReplayContainerChangePlaybackPlanResult =
        when (val validated = ReplayContainerPlaybackPlanner.validate(state.containerChanges)) {
            is ReplayContainerPlaybackPlanResult.Success ->
                ReplayContainerChangePlaybackPlanResult.Success(validated.containers)
            is ReplayContainerPlaybackPlanResult.Failure ->
                ReplayContainerChangePlaybackPlanResult.Failure(validated.reason)
        }
}
