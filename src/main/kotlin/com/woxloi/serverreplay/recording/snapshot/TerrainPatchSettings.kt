package com.woxloi.serverreplay.recording.snapshot

import com.woxloi.serverreplay.core.config.ServerReplayConfig
import kotlin.math.floor

/**
 * スナップショットへ含める初期地形パッチの設定。
 *
 * 半径 [radius] は起点座標を中心に `-radius until radius` の整数オフセットを
 * X / Z へ適用するため、実際の取得範囲は `2 * radius` 平方になる。
 * 半径の上限は 4 で、記録形式 v1 の 1 スナップショットあたり 64 ブロックを超えない。
 */
data class TerrainPatchSettings(
    val enabled: Boolean,
    val radius: Int,
) {
    init {
        require(radius in ServerReplayConfig.TERRAIN_RADIUS_MIN..ServerReplayConfig.TERRAIN_RADIUS_MAX) {
            "地形パッチの半径は ${ServerReplayConfig.TERRAIN_RADIUS_MIN} 〜 " +
                "${ServerReplayConfig.TERRAIN_RADIUS_MAX} の整数で指定してください: $radius"
        }
    }

    /**
     * 起点から取得する座標を X → Z の順で返す。
     *
     * 無効な起点、無効化された設定、記録形式の範囲外になる座標は返さない。
     * Bukkit のオブジェクトに依存せず、取得対象だけを決める。
     */
    fun coordinates(originX: Double, originY: Double, originZ: Double): List<TerrainPatchCoordinate> {
        if (!enabled) return emptyList()
        if (!originX.isFinite() || !originY.isFinite() || !originZ.isFinite()) return emptyList()

        val centerX = floor(originX).toInt()
        val centerY = floor(originY).toInt() - 1
        val centerZ = floor(originZ).toInt()
        val coordinates = ArrayList<TerrainPatchCoordinate>(radius * radius * 4)
        for (offsetX in -radius until radius) {
            for (offsetZ in -radius until radius) {
                val x = centerX + offsetX
                val y = centerY
                val z = centerZ + offsetZ
                if (TerrainBlockSnapshot.isValidCoordinate(x, y, z)) {
                    coordinates += TerrainPatchCoordinate(x, y, z)
                }
            }
        }
        return coordinates
    }

    companion object {
        /** 第一段と同じ 8×8、有効な設定。 */
        val DEFAULT = TerrainPatchSettings(
            enabled = true,
            radius = ServerReplayConfig.TERRAIN_RADIUS_DEFAULT,
        )
    }
}

/** 初期地形パッチの 1 座標。ブロック種別は取得元の Bukkit API から埋める。 */
data class TerrainPatchCoordinate(
    val x: Int,
    val y: Int,
    val z: Int,
)
