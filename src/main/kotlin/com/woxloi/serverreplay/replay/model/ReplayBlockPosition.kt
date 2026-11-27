package com.woxloi.serverreplay.replay.model

/**
 * 再生中のブロック変更を識別する整数座標。
 *
 * Bukkit の Block や World には依存しない。
 */
data class ReplayBlockPosition(
    val x: Int,
    val y: Int,
    val z: Int,
)
