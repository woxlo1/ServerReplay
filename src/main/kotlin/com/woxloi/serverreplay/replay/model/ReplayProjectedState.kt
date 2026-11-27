package com.woxloi.serverreplay.replay.model

import com.woxloi.serverreplay.recording.snapshot.ContainerSnapshot
import com.woxloi.serverreplay.recording.snapshot.SignSnapshot
import com.woxloi.serverreplay.recording.snapshot.TerrainBlockSnapshot

/**
 * スナップショットと記録済みイベントから導いたサーバー不要の状態。
 *
 * 実ワールドを保持せず、記録に存在する情報だけを不変データとして保持する。
 * [blockChanges] の null は破壊済み、文字列は配置されたブロック種別を表す。
 * [entityPoses] は UUID 文字列をキーにしたスナップショット由来の静的な姿勢。
 * [initialTerrain] はスナップショット由来の局所的な床面で、イベント変更より先に適用する。
 */
data class ReplayProjectedState(
    /** 起点となったスナップショットの記録時刻（ナノ秒）。 */
    val snapshotTimestampNanos: Long,

    /** スナップショットのワールド名。 */
    val world: String,

    /** スナップショットのワールド時刻（tick）。 */
    val timeTicks: Long,

    /** スナップショットの降雨状態。 */
    val raining: Boolean,

    /** スナップショットの雷雨状態。 */
    val thundering: Boolean,

    /** 投影時点に存在するプレイヤー名。 */
    val playerNames: Set<String>,

    /** UUID 文字列をキーにした、スナップショット由来のプレイヤー姿勢。 */
    val playerPoses: Map<String, ReplayPlayerPose> = emptyMap(),

    /** UUID 文字列をキーにした、スナップショット由来のエンティティ姿勢。 */
    val entityPoses: Map<String, ReplayEntityPose> = emptyMap(),

    /** 座標ごとのブロック変更。 */
    val blockChanges: Map<ReplayBlockPosition, String?>,

    /** 適用したイベント数。 */
    val appliedEventCount: Int,

    /** 適用対象外として無視したイベント数。 */
    val ignoredEventCount: Int,

    /** スナップショットに記録された初期地形の座標ごとのブロック種別。 */
    val initialTerrain: Map<ReplayBlockPosition, String> = emptyMap(),

    /** スナップショットに記録されたコンテナ初期状態。同じ座標のブロック変更は除外済み。 */
    val initialContainers: List<ReplayContainerState> = emptyList(),

    /** コンテナ操作イベントの座標ごとの最新内容。同じ座標のブロック変更は除外済み。 */
    val containerChanges: List<ReplayContainerState> = emptyList(),

    /** スナップショットに記録された看板初期状態。同じ座標のブロック変更は除外済み。 */
    val initialSigns: List<ReplaySignState> = emptyList(),
) {
    init {
        require(world.isNotBlank()) { "投影状態のワールド名は空にできません。" }
        require(appliedEventCount >= 0) { "適用イベント数は 0 以上でなければなりません。" }
        require(ignoredEventCount >= 0) { "無視イベント数は 0 以上でなければなりません。" }
        require(initialTerrain.size <= TerrainBlockSnapshot.MAX_PER_SNAPSHOT) {
            "投影状態の初期地形が上限を超えています: ${initialTerrain.size}"
        }
        require(initialContainers.size <= ContainerSnapshot.MAX_PER_SNAPSHOT) {
            "投影状態のコンテナが上限を超えています: ${initialContainers.size}"
        }
        require(initialContainers.sumOf { it.items.size } <= ContainerSnapshot.MAX_ITEMS_PER_SNAPSHOT) {
            "投影状態のコンテナアイテムが上限を超えています。"
        }
        require(containerChanges.size <= ContainerSnapshot.MAX_PER_SNAPSHOT) {
            "投影状態のコンテナ変更が上限を超えています: ${containerChanges.size}"
        }
        require(containerChanges.sumOf { it.items.size } <= ContainerSnapshot.MAX_ITEMS_PER_SNAPSHOT) {
            "投影状態のコンテナ変更アイテムが上限を超えています。"
        }
        require(initialSigns.size <= SignSnapshot.MAX_PER_SNAPSHOT) {
            "投影状態の看板が上限を超えています: ${initialSigns.size}"
        }
        require(initialSigns.sumOf { it.lines.size } <= SignSnapshot.MAX_TOTAL_LINES) {
            "投影状態の看板行数が上限を超えています。"
        }
    }
}
