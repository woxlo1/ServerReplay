package com.woxloi.serverreplay.recording.snapshot

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** ContainerItemMetaSnapshot の検証ルールを確認する。 */
class ContainerItemMetaSnapshotTest {

    @Test
    fun `空メタデータはisEmpty`() {
        val meta = ContainerItemMetaSnapshot()
        assertTrue(meta.isEmpty())
    }

    @Test
    fun `表示名とLoreと各フィールドを保持できる`() {
        val meta = ContainerItemMetaSnapshot(
            displayName = "名前",
            lore = listOf("1行目", "2行目"),
            customModelData = 42,
            damage = 10,
            repairCost = 3,
            unbreakable = true,
            itemFlags = listOf("HIDE_ATTRIBUTES", "HIDE_ENCHANTS"),
            enchants = listOf(
                ContainerItemEnchantmentSnapshot("minecraft:sharpness", 5),
                ContainerItemEnchantmentSnapshot("minecraft:unbreaking", 3),
            ),
            hideTooltip = true,
            enchantmentGlintOverride = true,
            fireResistant = true,
            maxStackSize = 16,
            rarity = "EPIC",
            tooltipStyle = "minecraft:my_style",
            itemModel = "minecraft:custom_model",
            maxDamage = 250,
            glider = true,
            enchantable = 15,
        )
        assertEquals("名前", meta.displayName)
        assertEquals(listOf("1行目", "2行目"), meta.lore)
        assertEquals(42, meta.customModelData)
        assertEquals(10, meta.damage)
        assertEquals(3, meta.repairCost)
        assertTrue(meta.unbreakable)
        assertEquals(listOf("HIDE_ATTRIBUTES", "HIDE_ENCHANTS"), meta.itemFlags)
        assertEquals(2, meta.enchants.size)
        assertTrue(meta.hideTooltip)
        assertEquals(true, meta.enchantmentGlintOverride)
        assertTrue(meta.fireResistant)
        assertEquals(16, meta.maxStackSize)
        assertEquals("EPIC", meta.rarity)
        assertEquals("minecraft:my_style", meta.tooltipStyle)
        assertEquals("minecraft:custom_model", meta.itemModel)
        assertEquals(250, meta.maxDamage)
        assertTrue(meta.glider)
        assertEquals(15, meta.enchantable)
    }

    @Test
    fun `制御文字は拒否する`() {
        assertFailsWith<IllegalArgumentException> {
            ContainerItemMetaSnapshot(displayName = "bad\nname")
        }
        assertFailsWith<IllegalArgumentException> {
            ContainerItemMetaSnapshot(lore = listOf("ok", "bad\u0000"))
        }
    }

    @Test
    fun `上限超過は拒否する`() {
        assertFailsWith<IllegalArgumentException> {
            ContainerItemMetaSnapshot(displayName = "a".repeat(129))
        }
        assertFailsWith<IllegalArgumentException> {
            ContainerItemMetaSnapshot(lore = List(33) { "l" })
        }
        assertFailsWith<IllegalArgumentException> {
            ContainerItemMetaSnapshot(enchants = List(17) { ContainerItemEnchantmentSnapshot("minecraft:e$it", 1) })
        }
    }

    @Test
    fun `重複や順序不正は拒否する`() {
        assertFailsWith<IllegalArgumentException> {
            ContainerItemMetaSnapshot(itemFlags = listOf("HIDE_ENCHANTS", "HIDE_ATTRIBUTES"))
        }
        assertFailsWith<IllegalArgumentException> {
            ContainerItemMetaSnapshot(itemFlags = listOf("HIDE_ATTRIBUTES", "HIDE_ATTRIBUTES"))
        }
        assertFailsWith<IllegalArgumentException> {
            ContainerItemMetaSnapshot(
                enchants = listOf(
                    ContainerItemEnchantmentSnapshot("minecraft:unbreaking", 1),
                    ContainerItemEnchantmentSnapshot("minecraft:sharpness", 1),
                ),
            )
        }
    }

    @Test
    fun `不正なエンチャントは拒否する`() {
        assertFailsWith<IllegalArgumentException> { ContainerItemEnchantmentSnapshot("SHARPNESS", 1) }
        assertFailsWith<IllegalArgumentException> { ContainerItemEnchantmentSnapshot("minecraft:sharpness", 0) }
        assertFailsWith<IllegalArgumentException> { ContainerItemEnchantmentSnapshot("minecraft:sharpness", 256) }
    }

    @Test
    fun `格納エンチャントを保持し検証する`() {
        val meta = ContainerItemMetaSnapshot(
            storedEnchants = listOf(
                ContainerItemEnchantmentSnapshot("minecraft:mending", 1),
                ContainerItemEnchantmentSnapshot("minecraft:unbreaking", 3),
            ),
        )
        assertEquals(2, meta.storedEnchants.size)
        assertFailsWith<IllegalArgumentException> {
            ContainerItemMetaSnapshot(
                storedEnchants = listOf(
                    ContainerItemEnchantmentSnapshot("minecraft:unbreaking", 3),
                    ContainerItemEnchantmentSnapshot("minecraft:mending", 1),
                ),
            )
        }
        assertFailsWith<IllegalArgumentException> {
            ContainerItemMetaSnapshot(
                storedEnchants = List(17) { ContainerItemEnchantmentSnapshot("minecraft:e$it", 1) },
            )
        }
    }

    @Test
    fun `単純スカラーItemMetaを保持し検証する`() {
        val meta = ContainerItemMetaSnapshot(
            fireResistant = true,
            maxStackSize = 1,
            rarity = "RARE",
            tooltipStyle = "minecraft:custom",
            itemModel = "minecraft:custom_model",
            maxDamage = 250,
        )
        assertTrue(meta.fireResistant)
        assertEquals(1, meta.maxStackSize)
        assertEquals("RARE", meta.rarity)
        assertEquals("minecraft:custom", meta.tooltipStyle)
        assertEquals("minecraft:custom_model", meta.itemModel)
        assertEquals(250, meta.maxDamage)

        assertFailsWith<IllegalArgumentException> { ContainerItemMetaSnapshot(maxStackSize = 0) }
        assertFailsWith<IllegalArgumentException> { ContainerItemMetaSnapshot(maxStackSize = 100) }
        assertFailsWith<IllegalArgumentException> { ContainerItemMetaSnapshot(rarity = "rare") }
        assertFailsWith<IllegalArgumentException> { ContainerItemMetaSnapshot(rarity = "TOO_LONG_" + "A".repeat(30)) }
        assertFailsWith<IllegalArgumentException> { ContainerItemMetaSnapshot(tooltipStyle = "bad-style") }
        assertFailsWith<IllegalArgumentException> { ContainerItemMetaSnapshot(tooltipStyle = "minecraft:Bad") }
        assertFailsWith<IllegalArgumentException> { ContainerItemMetaSnapshot(itemModel = "bad-model") }
        assertFailsWith<IllegalArgumentException> { ContainerItemMetaSnapshot(itemModel = "minecraft:Bad") }
        assertFailsWith<IllegalArgumentException> { ContainerItemMetaSnapshot(maxDamage = 0) }
        assertFailsWith<IllegalArgumentException> { ContainerItemMetaSnapshot(maxDamage = 32768) }
        assertFailsWith<IllegalArgumentException> { ContainerItemMetaSnapshot(enchantable = 0) }
        assertFailsWith<IllegalArgumentException> { ContainerItemMetaSnapshot(enchantable = 32768) }
    }
}
