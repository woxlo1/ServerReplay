package com.woxloi.serverreplay.replay.model

import com.woxloi.serverreplay.recording.snapshot.ContainerSnapshot
import com.woxloi.serverreplay.recording.snapshot.TerrainBlockSnapshot

/** スナップショット由来のコンテナ初期状態。 */
data class ReplayContainerState(
    val position: ReplayBlockPosition,
    /** `Material.name` と一致する大文字のブロック種別名。 */
    val type: String,
    val items: List<ReplayContainerItem>,
) {
    init {
        require(TerrainBlockSnapshot.isValidCoordinate(position.x, position.y, position.z)) {
            "リプレイコンテナの座標が範囲外です: $position"
        }
        require(type.length in 1..TerrainBlockSnapshot.MAX_TYPE_LENGTH && TYPE_PATTERN.matches(type)) {
            "リプレイコンテナのブロック種別が不正です: $type"
        }
        require(items.size <= ContainerSnapshot.MAX_ITEMS_PER_CONTAINER) {
            "リプレイコンテナのアイテム数が上限を超えています: ${items.size}"
        }
        require(items.map { it.slot }.toSet().size == items.size) {
            "リプレイコンテナに重複するスロットがあります。"
        }
    }

    companion object {
        private val TYPE_PATTERN = Regex("^[A-Z][A-Z0-9_]*$")
    }
}
