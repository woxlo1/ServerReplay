package com.woxloi.serverreplay.replay.model

import com.woxloi.serverreplay.recording.snapshot.ContainerItemSnapshot

/** 再生側で扱うコンテナ 1 スロットの不変データ。 */
data class ReplayContainerItem(
    val slot: Int,
    val material: String,
    val amount: Int,
    /** 公開 API 由来の任意メタデータ。null/空はメタデータなし。 */
    val meta: ReplayContainerItemMeta? = null,
) {
    init {
        require(slot in ContainerItemSnapshot.MIN_SLOT..ContainerItemSnapshot.MAX_SLOT) {
            "リプレイコンテナのスロットが範囲外です: $slot"
        }
        require(material.length in 1..ContainerItemSnapshot.MAX_MATERIAL_LENGTH &&
            TYPE_PATTERN.matches(material)
        ) {
            "リプレイコンテナのアイテム種別が不正です: $material"
        }
        require(amount in 1..ContainerItemSnapshot.MAX_AMOUNT) {
            "リプレイコンテナのアイテム個数が不正です: $amount"
        }
    }

    companion object {
        private val TYPE_PATTERN = Regex("^[A-Z][A-Z0-9_]*$")
    }
}
