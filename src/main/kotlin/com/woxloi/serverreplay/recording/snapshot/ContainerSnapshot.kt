package com.woxloi.serverreplay.recording.snapshot

/**
 * スナップショット時点のコンテナ 1 ブロック。
 *
 * 座標、ブロック種別、非空スロットの ItemStack 要約だけを保持する。
 * NBT、アイテムメタデータ、エンチャント、コンテナのカスタム名は記録しない。
 */
data class ContainerSnapshot(
    val x: Int,
    val y: Int,
    val z: Int,
    /** `Material.name` と一致する大文字のブロック種別名。 */
    val type: String,
    val items: List<ContainerItemSnapshot>,
) {
    init {
        require(TerrainBlockSnapshot.isValidCoordinate(x, y, z)) {
            "コンテナの座標が範囲外です: ($x, $y, $z)"
        }
        require(type.length in 1..TerrainBlockSnapshot.MAX_TYPE_LENGTH &&
            CONTAINER_TYPE_PATTERN.matches(type)
        ) {
            "コンテナのブロック種別が不正です: $type"
        }
        require(items.size <= MAX_ITEMS_PER_CONTAINER) {
            "コンテナのアイテム数が上限を超えています: ${items.size}"
        }
        require(items.map { it.slot }.toSet().size == items.size) {
            "コンテナに重複するスロットがあります。"
        }
    }

    companion object {
        const val MAX_PER_SNAPSHOT = 8
        const val MAX_ITEMS_PER_CONTAINER = ContainerItemSnapshot.MAX_SLOT + 1
        const val MAX_ITEMS_PER_SNAPSHOT = 128

        private val CONTAINER_TYPE_PATTERN = Regex("^[A-Z][A-Z0-9_]*$")
    }
}
