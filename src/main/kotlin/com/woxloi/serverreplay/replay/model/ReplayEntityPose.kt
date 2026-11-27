package com.woxloi.serverreplay.replay.model

/**
 * スナップショットから導いたリプレイ用エンティティ姿勢。
 *
 * ライブエンティティや NBT は保持せず、記録された値だけを不変データとして扱う。
 */
data class ReplayEntityPose(
    /** 記録時のエンティティ UUID。再生時は追跡キーとして使う。 */
    val uuid: String,

    /** `EntityType.name` と一致する大文字の種別名。 */
    val type: String,

    val x: Double,
    val y: Double,
    val z: Double,
    val yaw: Float,
    val pitch: Float,
) {
    init {
        require(uuid.isNotBlank()) { "リプレイエンティティの UUID は空にできません。" }
        require(type.isNotBlank()) { "リプレイエンティティの種別は空にできません。" }
    }
}
