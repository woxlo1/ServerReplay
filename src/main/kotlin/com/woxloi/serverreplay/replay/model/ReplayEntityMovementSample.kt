package com.woxloi.serverreplay.replay.model

/**
 * 記録済み `ENTITY_MOVE` から検証して導いた 1 時点のエンティティ姿勢。
 *
 * ライブエンティティや NBT は保持せず、再生索引が扱える不変値だけを保持する。
 */
data class ReplayEntityMovementSample(
    val uuid: String,
    val type: String,
    val world: String?,
    val elapsedNanos: Long,
    val sequence: Long,
    val x: Double,
    val y: Double,
    val z: Double,
    val yaw: Float,
    val pitch: Float,
) {
    init {
        require(elapsedNanos >= 0) { "エンティティ移動の経過時刻は 0 以上でなければなりません。" }
    }
}
