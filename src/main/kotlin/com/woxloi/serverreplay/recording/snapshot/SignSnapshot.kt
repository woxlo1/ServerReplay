package com.woxloi.serverreplay.recording.snapshot

/**
 * スナップショット時点の看板 1 ブロック。
 *
 * 公開 Bukkit API の `Sign.getLine` から得られる 4 行の文字列だけを保持する。
 * NBT、コンポーネント装飾、裏面、 wax / glow 状態は扱わない。
 */
data class SignSnapshot(
    val x: Int,
    val y: Int,
    val z: Int,
    /** `Material.name` と一致する大文字のブロック種別名。 */
    val type: String,
    /** 0..3 行目。空行も含めて最大 4 件。 */
    val lines: List<String>,
) {
    init {
        require(TerrainBlockSnapshot.isValidCoordinate(x, y, z)) {
            "看板の座標が範囲外です: ($x, $y, $z)"
        }
        require(type.length in 1..TerrainBlockSnapshot.MAX_TYPE_LENGTH &&
            TYPE_PATTERN.matches(type)
        ) {
            "看板のブロック種別が不正です: $type"
        }
        require(lines.size <= MAX_LINES) {
            "看板の行数が上限を超えています: ${lines.size}"
        }
        lines.forEachIndexed { index, line ->
            require(line.length <= MAX_LINE_LENGTH && line.none { it.isISOControl() }) {
                "看板の ${index + 1} 行目が不正です。"
            }
        }
    }

    companion object {
        const val MAX_PER_SNAPSHOT = 8
        const val MAX_LINES = 4
        const val MAX_LINE_LENGTH = 128
        const val MAX_TOTAL_LINES = 32

        private val TYPE_PATTERN = Regex("^[A-Z][A-Z0-9_]*$")
    }
}
