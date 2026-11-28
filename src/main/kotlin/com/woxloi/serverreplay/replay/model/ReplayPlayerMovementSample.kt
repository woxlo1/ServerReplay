package com.woxloi.serverreplay.replay.model

/**
 * タイムライン上の 1 時点におけるプレイヤー姿勢サンプル。
 *
 * 時刻はタイムライン開始からの経過ナノ秒で保持する。Bukkit のライブオブジェクトは含めない。
 */
data class ReplayPlayerMovementSample(
    val uuid: String,
    val name: String,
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
        require(uuid.isNotBlank()) { "移動サンプルの UUID は空にできません。" }
        require(name.isNotBlank()) { "移動サンプルのプレイヤー名は空にできません。" }
        require(elapsedNanos >= 0) { "移動サンプルの時刻は 0 以上でなければなりません。" }
    }
}
