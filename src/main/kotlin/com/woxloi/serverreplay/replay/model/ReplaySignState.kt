package com.woxloi.serverreplay.replay.model

import com.woxloi.serverreplay.recording.snapshot.SignSnapshot
import com.woxloi.serverreplay.recording.snapshot.TerrainBlockSnapshot

/** スナップショット由来の看板初期状態。 */
data class ReplaySignState(
    val position: ReplayBlockPosition,
    /** `Material.name` と一致する大文字のブロック種別名。 */
    val type: String,
    /** 0..3 行目。空行も含めて最大 4 件。 */
    val lines: List<String>,
) {
    init {
        require(TerrainBlockSnapshot.isValidCoordinate(position.x, position.y, position.z)) {
            "リプレイ看板の座標が範囲外です: $position"
        }
        require(type.length in 1..TerrainBlockSnapshot.MAX_TYPE_LENGTH && TYPE_PATTERN.matches(type)) {
            "リプレイ看板のブロック種別が不正です: $type"
        }
        require(lines.size <= SignSnapshot.MAX_LINES) {
            "リプレイ看板の行数が上限を超えています: ${lines.size}"
        }
        lines.forEachIndexed { index, line ->
            require(line.length <= SignSnapshot.MAX_LINE_LENGTH && line.none { it.isISOControl() }) {
                "リプレイ看板の ${index + 1} 行目が不正です。"
            }
        }
    }

    companion object {
        private val TYPE_PATTERN = Regex("^[A-Z][A-Z0-9_]*$")
    }
}
