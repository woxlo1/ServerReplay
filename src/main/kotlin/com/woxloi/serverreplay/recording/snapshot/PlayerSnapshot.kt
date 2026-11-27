package com.woxloi.serverreplay.recording.snapshot

/**
 * スナップショット時点のプレイヤー 1 名の姿勢。
 *
 * Bukkit のライブオブジェクトは保持せず、取得時に変換した値だけを持つ。
 */
data class PlayerSnapshot(
    val uuid: String,
    val name: String,
    val x: Double,
    val y: Double,
    val z: Double,
    val yaw: Float,
    val pitch: Float,
) {
    init {
        require(uuid.isNotBlank()) { "プレイヤー UUID は空にできません。" }
        require(name.isNotBlank()) { "プレイヤー名は空にできません。" }
    }
}
