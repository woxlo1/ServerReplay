package com.woxloi.serverreplay.recording.snapshot

/**
 * スナップショット時点の初期地形 1 ブロック。
 *
 * Bukkit のライブオブジェクトや NBT は保持せず、公開 API から取得した
 * ブロック種別名と整数座標だけを持つ。
 */
data class TerrainBlockSnapshot(
    val x: Int,
    val y: Int,
    val z: Int,
    /** `Material.name` と一致する大文字のブロック種別名。 */
    val type: String,
) {
    init {
        require(type.length in 1..MAX_TYPE_LENGTH && TYPE_PATTERN.matches(type)) {
            "地形ブロック種別が不正です: $type"
        }
        require(x in MIN_COORDINATE..MAX_COORDINATE && z in MIN_COORDINATE..MAX_COORDINATE) {
            "地形ブロックの水平座標が範囲外です: ($x, $z)"
        }
        require(y in MIN_Y..MAX_Y) { "地形ブロックの Y 座標が範囲外です: $y" }
    }

    companion object {
        /** 8×8 の局所パッチを 1 スナップショットに保持する。 */
        const val PATCH_SIZE = 8

        /** 1 スナップショットあたりの上限。記録と再生の両方で同じ値を使う。 */
        const val MAX_PER_SNAPSHOT = PATCH_SIZE * PATCH_SIZE

        const val MAX_TYPE_LENGTH = 128
        const val MIN_COORDINATE = -30_000_000
        const val MAX_COORDINATE = 30_000_000
        const val MIN_Y = -64
        const val MAX_Y = 319

        private val TYPE_PATTERN = Regex("^[A-Z][A-Z0-9_]*$")

        fun isValidCoordinate(x: Int, y: Int, z: Int): Boolean =
            x in MIN_COORDINATE..MAX_COORDINATE &&
                z in MIN_COORDINATE..MAX_COORDINATE &&
                y in MIN_Y..MAX_Y
    }
}
