package com.woxloi.serverreplay.replay.playback

import com.woxloi.serverreplay.replay.model.ReplayBlockChange
import com.woxloi.serverreplay.replay.model.ReplayChatMessage
import com.woxloi.serverreplay.replay.model.ReplayContainerState
import com.woxloi.serverreplay.replay.model.ReplayEntityPose
import com.woxloi.serverreplay.replay.model.ReplayPlayerPose
import com.woxloi.serverreplay.replay.model.ReplaySignState
import com.woxloi.serverreplay.replay.model.ReplayWorldId

/**
 * リプレイ専用ワールドへブロック変更、コンテナ初期状態と変更、看板初期状態、プレイヤー姿勢、エンティティ姿勢、チャットを適用する port。
 *
 * Bukkit や Multiverse-Core の型を含めず、service と server-free テストが
 * 同じ契約を使えるようにする。書き込み先は [ReplayWorldId] で指定し、
 * 利用者入力や記録元ワールド名を直接渡さない。
 */
interface ReplayPlaybackTarget {

    /** 検証済みのブロック変更を専用ワールドへ適用する。 */
    fun apply(world: ReplayWorldId, changes: List<ReplayBlockChange>): ReplayPlaybackResult

    /**
     * 検証済みのコンテナ初期状態を専用ワールドへ適用する。
     * NBT やメタデータは扱わず、既定では何もしない。
     */
    fun applyContainers(world: ReplayWorldId, containers: List<ReplayContainerState>): ReplayPlaybackResult =
        ReplayPlaybackResult.Success(0)

    /**
     * 検証済みのコンテナ変更を専用ワールドへ適用する。
     * 座標ごとの最新内容で全スロットを置き換え、既定では何もしない。
     */
    fun applyContainerChanges(
        world: ReplayWorldId,
        changes: List<ReplayContainerState>,
    ): ReplayPlaybackResult = ReplayPlaybackResult.Success(0)

    /**
     * 検証済みの看板初期状態を専用ワールドへ適用する。
     * NBT やテキスト装飾は扱わず、既定では何もしない。
     */
    fun applySigns(world: ReplayWorldId, signs: List<ReplaySignState>): ReplayPlaybackResult =
        ReplayPlaybackResult.Success(0)

    /**
     * 検証済みの参加者姿勢を専用ワールドへ適用する。
     * 対象外のプレイヤーを動かさず、既定では何もしない。
     */
    fun applyPlayers(world: ReplayWorldId, poses: List<ReplayPlayerPose>): ReplayPlaybackResult =
        ReplayPlaybackResult.Success(0)

    /**
     * 検証済みのエンティティ姿勢を専用ワールドへ適用する。
     * 記録された姿勢は 1 体につき 1 回だけ生成し、後続フレームでは位置を更新する。
     */
    fun applyEntities(world: ReplayWorldId, poses: List<ReplayEntityPose>): ReplayPlaybackResult =
        ReplayPlaybackResult.Success(0)

    /**
     * 検証済みのチャットを専用ワールド内のプレイヤーへ表示する。
     * メッセージは瞬時的な通知であり、reset で元に戻すものではない。既定では何もしない。
     */
    fun applyChat(world: ReplayWorldId, messages: List<ReplayChatMessage>): ReplayPlaybackResult =
        ReplayPlaybackResult.Success(0)

    /** target 内部の追跡情報を破棄する。専用ワールドの削除は行わない。 */
    fun reset(world: ReplayWorldId): ReplayPlaybackResult
}

/** 実ブロック再生が無効なときの既定実装。ワールドを一切変更しない。 */
object NoOpReplayPlaybackTarget : ReplayPlaybackTarget {
    override fun apply(world: ReplayWorldId, changes: List<ReplayBlockChange>): ReplayPlaybackResult =
        ReplayPlaybackResult.Success(0)

    override fun reset(world: ReplayWorldId): ReplayPlaybackResult =
        ReplayPlaybackResult.Success(0)
}
