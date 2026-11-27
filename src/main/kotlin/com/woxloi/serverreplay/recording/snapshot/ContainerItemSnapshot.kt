package com.woxloi.serverreplay.recording.snapshot

/**
 * コンテナ内 1 スロットの記録。
 *
 * Bukkit の ItemStack や NBT、アイテムメタデータは保持せず、公開 API から
 * 取得できるスロット番号、[Material.name]、個数だけを持つ。
 */
data class ContainerItemSnapshot(
    val slot: Int,
    /** `Material.name` と一致する大文字の種別名。 */
    val material: String,
    val amount: Int,
) {
    init {
        require(slot in MIN_SLOT..MAX_SLOT) { "コンテナアイテムのスロットが範囲外です: $slot" }
        require(material.length in 1..MAX_MATERIAL_LENGTH && MATERIAL_PATTERN.matches(material)) {
            "コンテナアイテムの種別が不正です: $material"
        }
        require(amount in 1..MAX_AMOUNT) { "コンテナアイテムの個数が不正です: $amount" }
    }

    companion object {
        const val MIN_SLOT = 0
        const val MAX_SLOT = 53
        const val MAX_AMOUNT = 64
        const val MAX_MATERIAL_LENGTH = 128

        private val MATERIAL_PATTERN = Regex("^[A-Z][A-Z0-9_]*$")
    }
}
