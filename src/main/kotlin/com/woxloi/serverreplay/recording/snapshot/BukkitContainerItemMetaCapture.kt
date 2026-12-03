package com.woxloi.serverreplay.recording.snapshot

import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.Damageable
import org.bukkit.inventory.meta.EnchantmentStorageMeta
import org.bukkit.inventory.meta.Repairable

/** Bukkit ItemStack から公開 API 由来の限定メタデータを抽出する。 */
internal object BukkitContainerItemMetaCapture {

    @Suppress("DEPRECATION")
    fun capture(stack: ItemStack): ContainerItemMetaSnapshot? {
        val meta = stack.itemMeta ?: return null
        val displayName = if (meta.hasDisplayName()) meta.displayName else null
        val lore = meta.lore?.toList() ?: emptyList()
        val customModelData = if (meta.hasCustomModelData()) meta.customModelData else null
        val damage = (meta as? Damageable)?.takeIf { it.hasDamage() }?.damage
        val repairCost = (meta as? Repairable)?.takeIf { it.hasRepairCost() }?.repairCost
        val unbreakable = meta.isUnbreakable
        val itemFlags = meta.itemFlags.map { it.name }.sorted()
        val enchants = meta.enchants.entries
            .map { (enchant, level) ->
                ContainerItemEnchantmentSnapshot(enchant.key.toString(), level)
            }
            .sortedBy { it.key }
        val storedEnchants = (meta as? EnchantmentStorageMeta)?.storedEnchants?.entries
            ?.map { (enchant, level) ->
                ContainerItemEnchantmentSnapshot(enchant.key.toString(), level)
            }
            ?.sortedBy { it.key }
            ?: emptyList()
        val hideTooltip = meta.isHideTooltip
        val enchantmentGlintOverride = if (meta.hasEnchantmentGlintOverride()) meta.enchantmentGlintOverride else null
        val fireResistant = meta.isFireResistant
        val maxStackSize = if (meta.hasMaxStackSize()) meta.maxStackSize else null
        val rarity = if (meta.hasRarity()) meta.rarity?.name else null
        val tooltipStyle = if (meta.hasTooltipStyle()) meta.tooltipStyle?.toString() else null
        val itemModel = if (meta.hasItemModel()) meta.itemModel?.toString() else null
        val maxDamage = (meta as? Damageable)?.takeIf { it.hasMaxDamage() }?.maxDamage
        val glider = meta.isGlider
        val enchantable = if (meta.hasEnchantable()) meta.enchantable else null

        val snapshot = ContainerItemMetaSnapshot(
            displayName = displayName,
            lore = lore,
            customModelData = customModelData,
            damage = damage,
            repairCost = repairCost,
            unbreakable = unbreakable,
            itemFlags = itemFlags,
            enchants = enchants,
            storedEnchants = storedEnchants,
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
        return snapshot.takeUnless { it.isEmpty() }
    }
}
