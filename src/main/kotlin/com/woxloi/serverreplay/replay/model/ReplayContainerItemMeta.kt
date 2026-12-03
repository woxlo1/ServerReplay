package com.woxloi.serverreplay.replay.model

import com.woxloi.serverreplay.recording.snapshot.ContainerItemMetaSnapshot

/** 再生側で扱うコンテナアイテムの不変メタデータ。 */
data class ReplayContainerItemMeta(
    val displayName: String? = null,
    val lore: List<String> = emptyList(),
    val customModelData: Int? = null,
    val damage: Int? = null,
    val repairCost: Int? = null,
    val unbreakable: Boolean = false,
    val itemFlags: List<String> = emptyList(),
    val enchants: List<ReplayContainerItemEnchantment> = emptyList(),
    val storedEnchants: List<ReplayContainerItemEnchantment> = emptyList(),
    val hideTooltip: Boolean = false,
    val enchantmentGlintOverride: Boolean? = null,
    val fireResistant: Boolean = false,
    val maxStackSize: Int? = null,
    val rarity: String? = null,
    val tooltipStyle: String? = null,
    val itemModel: String? = null,
    val maxDamage: Int? = null,
    val glider: Boolean = false,
    val enchantable: Int? = null,
) {
    init {
        // Recording 側と同じ検証ルールを再利用して、投影/読込境界で fail-closed にする。
        ContainerItemMetaSnapshot(
            displayName = displayName,
            lore = lore,
            customModelData = customModelData,
            damage = damage,
            repairCost = repairCost,
            unbreakable = unbreakable,
            itemFlags = itemFlags,
            enchants = enchants.map { ContainerItemEnchantmentSnapshot(it.key, it.level) },
            storedEnchants = storedEnchants.map { ContainerItemEnchantmentSnapshot(it.key, it.level) },
            hideTooltip = hideTooltip,
            enchantmentGlintOverride = enchantmentGlintOverride,
            fireResistant = fireResistant,
            maxStackSize = maxStackSize,
            rarity = rarity,
            tooltipStyle = tooltipStyle,
            itemModel = itemModel,
            maxDamage = maxDamage,
            glider = glider,
            enchantable = enchantable,
        )
    }

    fun isEmpty(): Boolean =
        displayName == null &&
            lore.isEmpty() &&
            customModelData == null &&
            damage == null &&
            repairCost == null &&
            !unbreakable &&
            itemFlags.isEmpty() &&
            enchants.isEmpty() &&
            storedEnchants.isEmpty() &&
            !hideTooltip &&
            enchantmentGlintOverride == null &&
            !fireResistant &&
            maxStackSize == null &&
            rarity == null &&
            tooltipStyle == null &&
            itemModel == null &&
            maxDamage == null &&
            !glider &&
            enchantable == null

    fun toSnapshot(): ContainerItemMetaSnapshot = ContainerItemMetaSnapshot(
        displayName = displayName,
        lore = lore.toList(),
        customModelData = customModelData,
        damage = damage,
        repairCost = repairCost,
        unbreakable = unbreakable,
        itemFlags = itemFlags.toList(),
        enchants = enchants.map { ContainerItemEnchantmentSnapshot(it.key, it.level) },
        storedEnchants = storedEnchants.map { ContainerItemEnchantmentSnapshot(it.key, it.level) },
        hideTooltip = hideTooltip,
        enchantmentGlintOverride = enchantmentGlintOverride,
        fireResistant = fireResistant,
        maxStackSize = maxStackSize,
        rarity = rarity,
        tooltipStyle = tooltipStyle,
        itemModel = itemModel,
        maxDamage = maxDamage,
        glider = glider,
        enchantable = enchantable,
    )

    companion object {
        fun fromSnapshot(snapshot: ContainerItemMetaSnapshot): ReplayContainerItemMeta =
            ReplayContainerItemMeta(
                displayName = snapshot.displayName,
                lore = snapshot.lore.toList(),
                customModelData = snapshot.customModelData,
                damage = snapshot.damage,
                repairCost = snapshot.repairCost,
                unbreakable = snapshot.unbreakable,
                itemFlags = snapshot.itemFlags.toList(),
                enchants = snapshot.enchants.map { ReplayContainerItemEnchantment(it.key, it.level) },
                storedEnchants = snapshot.storedEnchants.map { ReplayContainerItemEnchantment(it.key, it.level) },
                hideTooltip = snapshot.hideTooltip,
                enchantmentGlintOverride = snapshot.enchantmentGlintOverride,
                fireResistant = snapshot.fireResistant,
                maxStackSize = snapshot.maxStackSize,
                rarity = snapshot.rarity,
                tooltipStyle = snapshot.tooltipStyle,
                itemModel = snapshot.itemModel,
                maxDamage = snapshot.maxDamage,
                glider = snapshot.glider,
                enchantable = snapshot.enchantable,
            )
    }
}

/** 再生側で扱うコンテナアイテムのエンチャント。 */
data class ReplayContainerItemEnchantment(
    val key: String,
    val level: Int,
) {
    init {
        ContainerItemEnchantmentSnapshot(key, level)
    }
}

private typealias ContainerItemEnchantmentSnapshot =
    com.woxloi.serverreplay.recording.snapshot.ContainerItemEnchantmentSnapshot
