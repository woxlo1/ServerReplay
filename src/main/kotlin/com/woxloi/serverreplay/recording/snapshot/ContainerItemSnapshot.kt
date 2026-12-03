package com.woxloi.serverreplay.recording.snapshot

/**
 * コンテナ内 1 スロットの記録。
 *
 * スロット番号、[Material.name]、個数に加え、公開 API から取得できる限定的な
 * [ContainerItemMetaSnapshot] を任意で保持する。生 NBT や未公開内部データは保持しない。
 */
data class ContainerItemSnapshot(
    val slot: Int,
    /** `Material.name` と一致する大文字の種別名。 */
    val material: String,
    val amount: Int,
    /** 公開 API 由来の任意メタデータ。null/空はメタデータなしとして扱う。 */
    val meta: ContainerItemMetaSnapshot? = null,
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
