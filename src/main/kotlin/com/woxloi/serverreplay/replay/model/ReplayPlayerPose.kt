package com.woxloi.serverreplay.replay.model

/**
 * スナップショットから導いたリプレイ参加者の姿勢。
 *
 * Bukkit のライブオブジェクトは保持せず、記録された値だけを不変データとして扱う。
 */
data class ReplayPlayerPose(
    /** プレイヤー UUID の文字列表現。 */
    val uuid: String,

    /** 記録時のプレイヤー名。 */
    val name: String,

    val x: Double,
    val y: Double,
    val z: Double,
    val yaw: Float,
    val pitch: Float,
) {
    init {
        require(uuid.isNotBlank()) { "リプレイプレイヤーの UUID は空にできません。" }
        require(name.isNotBlank()) { "リプレイプレイヤー名は空にできません。" }
    }
}
