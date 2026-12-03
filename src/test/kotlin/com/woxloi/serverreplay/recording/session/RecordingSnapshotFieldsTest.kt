package com.woxloi.serverreplay.recording.session

import com.woxloi.serverreplay.recording.snapshot.ContainerItemEnchantmentSnapshot
import com.woxloi.serverreplay.recording.snapshot.ContainerItemMetaSnapshot
import com.woxloi.serverreplay.recording.snapshot.ContainerItemSnapshot
import com.woxloi.serverreplay.recording.snapshot.ContainerSnapshot
import com.woxloi.serverreplay.recording.snapshot.EntitySnapshot
import com.woxloi.serverreplay.recording.snapshot.PlayerSnapshot
import com.woxloi.serverreplay.recording.snapshot.SignSnapshot
import com.woxloi.serverreplay.recording.snapshot.TerrainBlockSnapshot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** RecordingSnapshot のフィールド復元を確認する。 */
class RecordingSnapshotFieldsTest {

    @Test
    fun `平坦なフィールドを往復できる`() {
        val snapshot = RecordingSnapshot(
            timestampNanos = 987654321L,
            world = "smoke",
            timeTicks = 12000L,
            raining = true,
            thundering = false,
            players = listOf(
                PlayerSnapshot("uuid-1", "alex", 1.5, 64.0, -2.25, 90.5f, -10.25f),
                PlayerSnapshot("uuid-2", "bob", -3.0, 70.5, 8.0, -180.0f, 0.0f),
            ),
        )

        val decoded = RecordingSnapshot.fromFields(snapshot.world, snapshot.toFields())

        assertEquals(snapshot, decoded)
    }

    @Test
    fun `プレイヤーがいないスナップショットも往復できる`() {
        val snapshot = RecordingSnapshot(10L, "world", 0L, false, false, emptyList())

        assertEquals(snapshot, RecordingSnapshot.fromFields("world", snapshot.toFields()))
    }

    @Test
    fun `必須キーが不足すればスナップショットではない`() {
        val fields = RecordingSnapshot(10L, "world", 0L, false, false, emptyList()).toFields()

        assertNull(RecordingSnapshot.fromFields(null, fields))
        assertNull(RecordingSnapshot.fromFields("world", fields - "raining"))
        assertNull(RecordingSnapshot.fromFields("world", fields - "player_count"))
    }

    @Test
    fun `数値が不正なら拒否する`() {
        val fields = RecordingSnapshot(10L, "world", 0L, false, false, emptyList()).toFields()
            .toMutableMap()
        fields["time_ticks"] = "not-a-number"

        val error = assertFailsWith<IllegalArgumentException> {
            RecordingSnapshot.fromFields("world", fields)
        }
        assertTrue(error.message!!.contains("ワールド時刻"))
    }

    @Test
    fun `プレイヤー情報が不足すれば拒否する`() {
        val fields = RecordingSnapshot(
            10L,
            "world",
            0L,
            false,
            false,
            listOf(PlayerSnapshot("uuid-1", "alex", 0.0, 0.0, 0.0, 0.0f, 0.0f)),
        ).toFields().toMutableMap()
        fields.remove("players[0].yaw")

        val error = assertFailsWith<IllegalArgumentException> {
            RecordingSnapshot.fromFields("world", fields)
        }
        assertTrue(error.message!!.contains("不足"))
    }

    @Test
    fun `プレイヤー数と実際の内容が一致しなければ拒否する`() {
        val fields = RecordingSnapshot(10L, "world", 0L, false, false, emptyList()).toFields()
            .toMutableMap()
        fields["players[0].uuid"] = "uuid-extra"

        val error = assertFailsWith<IllegalArgumentException> {
            RecordingSnapshot.fromFields("world", fields)
        }
        assertTrue(error.message!!.contains("一致しません"))
    }

    @Test
    fun `エンティティ姿勢を往復できる`() {
        val snapshot = RecordingSnapshot(
            10L,
            "world",
            0L,
            false,
            false,
            emptyList(),
            listOf(
                EntitySnapshot("uuid-cow", "COW", 1.5, 64.0, -2.25, 90.5f, -10.25f),
                EntitySnapshot("uuid-zombie", "ZOMBIE", -3.0, 70.5, 8.0, -180.0f, 0.0f),
            ),
        )

        val fields = snapshot.toFields()
        assertEquals("2", fields["entity_count"])
        assertEquals("COW", fields["entities[0].type"])
        assertEquals("uuid-zombie", fields["entities[1].uuid"])
        assertEquals(snapshot, RecordingSnapshot.fromFields("world", fields))
    }

    @Test
    fun `エンティティのない旧フィールドは空として復元する`() {
        val fields = RecordingSnapshot(10L, "world", 0L, false, false, emptyList()).toFields()

        assertFalse(fields.containsKey("entity_count"))
        assertTrue(RecordingSnapshot.fromFields("world", fields)!!.entities.isEmpty())
    }

    @Test
    fun `エンティティ数と実際の内容が一致しなければ拒否する`() {
        val fields = RecordingSnapshot(
            10L,
            "world",
            0L,
            false,
            false,
            emptyList(),
            listOf(EntitySnapshot("uuid-cow", "COW", 0.0, 0.0, 0.0, 0f, 0f)),
        ).toFields().toMutableMap()
        fields.remove("entity_count")

        val error = assertFailsWith<IllegalArgumentException> {
            RecordingSnapshot.fromFields("world", fields)
        }
        assertTrue(error.message!!.contains("一致しません"))
    }

    @Test
    fun `不正なエンティティ情報は拒否する`() {
        val base = RecordingSnapshot(
            10L,
            "world",
            0L,
            false,
            false,
            emptyList(),
            listOf(EntitySnapshot("uuid-cow", "COW", 0.0, 0.0, 0.0, 0f, 0f)),
        ).toFields()

        val wrongCount = base.toMutableMap().also { it["entity_count"] = "not-a-number" }
        assertTrue(
            assertFailsWith<IllegalArgumentException> {
                RecordingSnapshot.fromFields("world", wrongCount)
            }.message!!.contains("エンティティ数"),
        )

        val wrongType = base.toMutableMap().also { it["entities[0].type"] = "cow" }
        assertTrue(
            assertFailsWith<IllegalArgumentException> {
                RecordingSnapshot.fromFields("world", wrongType)
            }.message!!.contains("エンティティ種別"),
        )

        assertTrue(
            assertFailsWith<IllegalArgumentException> {
                RecordingSnapshot(
                    10L,
                    "world",
                    0L,
                    false,
                    false,
                    emptyList(),
                    listOf(
                        EntitySnapshot("uuid-cow", "COW", 0.0, 0.0, 0.0, 0f, 0f),
                        EntitySnapshot("uuid-cow", "COW", 1.0, 1.0, 1.0, 0f, 0f),
                    ),
                )
            }.message!!.contains("重複"),
        )
    }

    @Test
    fun `初期地形パッチを往復できる`() {
        val snapshot = RecordingSnapshot(
            10L,
            "world",
            0L,
            false,
            false,
            emptyList(),
            emptyList(),
            listOf(
                TerrainBlockSnapshot(1, 63, -2, "STONE"),
                TerrainBlockSnapshot(2, 63, -2, "DIRT"),
            ),
        )

        val fields = snapshot.toFields()
        assertEquals("2", fields["terrain_count"])
        assertEquals("STONE", fields["terrain[0].type"])
        assertEquals("63", fields["terrain[1].y"])
        assertEquals(snapshot, RecordingSnapshot.fromFields("world", fields))
    }

    @Test
    fun `地形のない旧フィールドは空として復元する`() {
        val fields = RecordingSnapshot(10L, "world", 0L, false, false, emptyList()).toFields()

        assertFalse(fields.containsKey("terrain_count"))
        assertTrue(RecordingSnapshot.fromFields("world", fields)!!.terrain.isEmpty())
    }

    @Test
    fun `地形ブロック数と実際の内容が一致しなければ拒否する`() {
        val fields = RecordingSnapshot(
            10L,
            "world",
            0L,
            false,
            false,
            emptyList(),
            emptyList(),
            listOf(TerrainBlockSnapshot(0, 63, 0, "STONE")),
        ).toFields().toMutableMap()
        fields.remove("terrain_count")

        val error = assertFailsWith<IllegalArgumentException> {
            RecordingSnapshot.fromFields("world", fields)
        }
        assertTrue(error.message!!.contains("一致しません"))
    }

    @Test
    fun `不正な地形情報は拒否する`() {
        val base = RecordingSnapshot(
            10L,
            "world",
            0L,
            false,
            false,
            emptyList(),
            emptyList(),
            listOf(TerrainBlockSnapshot(0, 63, 0, "STONE")),
        ).toFields()

        val wrongCount = base.toMutableMap().also { it["terrain_count"] = "not-a-number" }
        assertTrue(
            assertFailsWith<IllegalArgumentException> {
                RecordingSnapshot.fromFields("world", wrongCount)
            }.message!!.contains("地形ブロック数"),
        )

        val wrongType = base.toMutableMap().also { it["terrain[0].type"] = "stone" }
        assertTrue(
            assertFailsWith<IllegalArgumentException> {
                RecordingSnapshot.fromFields("world", wrongType)
            }.message!!.contains("地形ブロック種別"),
        )

        val wrongCoordinate = base.toMutableMap().also { it["terrain[0].x"] = "oops" }
        assertTrue(
            assertFailsWith<IllegalArgumentException> {
                RecordingSnapshot.fromFields("world", wrongCoordinate)
            }.message!!.contains("地形 X 座標"),
        )

        assertTrue(
            assertFailsWith<IllegalArgumentException> {
                RecordingSnapshot(
                    10L,
                    "world",
                    0L,
                    false,
                    false,
                    emptyList(),
                    emptyList(),
                    listOf(
                        TerrainBlockSnapshot(0, 63, 0, "STONE"),
                        TerrainBlockSnapshot(0, 63, 0, "DIRT"),
                    ),
                )
            }.message!!.contains("重複"),
        )

        val tooMany = (0..TerrainBlockSnapshot.MAX_PER_SNAPSHOT).map { x ->
            TerrainBlockSnapshot(x, 63, 0, "STONE")
        }
        assertTrue(
            assertFailsWith<IllegalArgumentException> {
                RecordingSnapshot(
                    10L,
                    "world",
                    0L,
                    false,
                    false,
                    emptyList(),
                    emptyList(),
                    tooMany,
                )
            }.message!!.contains("上限"),
        )
    }

    @Test
    fun `コンテナ要約を往復できる`() {
        val snapshot = RecordingSnapshot(
            10L,
            "world",
            0L,
            false,
            false,
            emptyList(),
            emptyList(),
            emptyList(),
            listOf(
                ContainerSnapshot(
                    1, 63, -2, "CHEST",
                    listOf(
                        ContainerItemSnapshot(0, "DIRT", 8),
                        ContainerItemSnapshot(4, "STONE", 2),
                    ),
                ),
            ),
        )

        val fields = snapshot.toFields()
        assertEquals("1", fields["container_count"])
        assertEquals("CHEST", fields["containers[0].type"])
        assertEquals("DIRT", fields["containers[0].items[0].material"])
        assertEquals("2", fields["containers[0].items[1].amount"])
        assertEquals(snapshot, RecordingSnapshot.fromFields("world", fields))
    }

    @Test
    fun `コンテナのない旧フィールドは空として復元する`() {
        val fields = RecordingSnapshot(10L, "world", 0L, false, false, emptyList()).toFields()

        assertFalse(fields.containsKey("container_count"))
        assertTrue(RecordingSnapshot.fromFields("world", fields)!!.containers.isEmpty())
    }

    @Test
    fun `不正なコンテナ情報は拒否する`() {
        val base = RecordingSnapshot(
            10L,
            "world",
            0L,
            false,
            false,
            emptyList(),
            emptyList(),
            emptyList(),
            listOf(
                ContainerSnapshot(1, 63, 2, "CHEST", listOf(ContainerItemSnapshot(0, "DIRT", 1))),
            ),
        ).toFields()

        val wrongCount = base.toMutableMap().also { it["container_count"] = "oops" }
        assertTrue(
            assertFailsWith<IllegalArgumentException> {
                RecordingSnapshot.fromFields("world", wrongCount)
            }.message!!.contains("コンテナ数"),
        )

        val missingAmount = base.toMutableMap().also {
            it.remove("containers[0].items[0].amount")
        }
        assertTrue(
            assertFailsWith<IllegalArgumentException> {
                RecordingSnapshot.fromFields("world", missingAmount)
            }.message!!.contains("不足"),
        )

        val wrongType = base.toMutableMap().also { it["containers[0].type"] = "chest" }
        assertTrue(
            assertFailsWith<IllegalArgumentException> {
                RecordingSnapshot.fromFields("world", wrongType)
            }.message!!.contains("コンテナのブロック種別"),
        )

        val duplicateSlot = base.toMutableMap().also {
            it["containers[0].items[1].slot"] = "0"
            it["containers[0].item_count"] = "2"
            it["containers[0].items[1].material"] = "STONE"
            it["containers[0].items[1].amount"] = "1"
        }
        assertTrue(
            assertFailsWith<IllegalArgumentException> {
                RecordingSnapshot.fromFields("world", duplicateSlot)
            }.message!!.contains("重複"),
        )
    }

    @Test
    fun `コンテナアイテムメタデータを往復できる`() {
        val meta = ContainerItemMetaSnapshot(
            displayName = "名前付き",
            lore = listOf("1行目", "2行目"),
            customModelData = 7,
            damage = 3,
            repairCost = 2,
            unbreakable = true,
            itemFlags = listOf("HIDE_ATTRIBUTES"),
            enchants = listOf(ContainerItemEnchantmentSnapshot("minecraft:sharpness", 5)),
            storedEnchants = listOf(ContainerItemEnchantmentSnapshot("minecraft:mending", 1)),
            hideTooltip = true,
            enchantmentGlintOverride = false,
            fireResistant = true,
            maxStackSize = 16,
            rarity = "EPIC",
            tooltipStyle = "minecraft:my_style",
            itemModel = "minecraft:custom_model",
            maxDamage = 250,
            glider = true,
            enchantable = 15,
        )
        val snapshot = RecordingSnapshot(
            10L, "world", 0L, false, false, emptyList(), emptyList(), emptyList(),
            listOf(ContainerSnapshot(1, 63, -2, "CHEST", listOf(ContainerItemSnapshot(0, "ENCHANTED_BOOK", 1, meta)))),
        )

        val fields = snapshot.toFields()
        assertEquals("名前付き", fields["containers[0].items[0].meta.name"])
        assertEquals("2", fields["containers[0].items[0].meta.lore_count"])
        assertEquals("minecraft:sharpness", fields["containers[0].items[0].meta.enchants[0].key"])
        assertEquals("minecraft:mending", fields["containers[0].items[0].meta.stored_enchants[0].key"])
        assertEquals("1", fields["containers[0].items[0].meta.stored_enchants[0].level"])
        assertEquals("true", fields["containers[0].items[0].meta.hide_tooltip"])
        assertEquals("false", fields["containers[0].items[0].meta.enchantment_glint_override"])
        assertEquals("true", fields["containers[0].items[0].meta.fire_resistant"])
        assertEquals("16", fields["containers[0].items[0].meta.max_stack_size"])
        assertEquals("EPIC", fields["containers[0].items[0].meta.rarity"])
        assertEquals("minecraft:my_style", fields["containers[0].items[0].meta.tooltip_style"])
        assertEquals("minecraft:custom_model", fields["containers[0].items[0].meta.item_model"])
        assertEquals("250", fields["containers[0].items[0].meta.max_damage"])
        assertEquals("true", fields["containers[0].items[0].meta.glider"])
        assertEquals("15", fields["containers[0].items[0].meta.enchantable"])
        assertEquals(snapshot, RecordingSnapshot.fromFields("world", fields))
    }

    @Test
    fun `未知のコンテナアイテムメタデータキーは拒否する`() {
        val snapshot = RecordingSnapshot(
            10L, "world", 0L, false, false, emptyList(), emptyList(), emptyList(),
            listOf(ContainerSnapshot(1, 63, -2, "CHEST", listOf(ContainerItemSnapshot(0, "DIRT", 1)))),
        )
        val fields = snapshot.toFields().toMutableMap()
        fields["containers[0].items[0].meta.unknown"] = "x"

        val error = assertFailsWith<IllegalArgumentException> {
            RecordingSnapshot.fromFields("world", fields)
        }
        assertTrue(error.message!!.contains("未知のキー"))
    }

    @Test
    fun `看板の行を往復できる`() {
        val snapshot = RecordingSnapshot(
            10L,
            "world",
            0L,
            false,
            false,
            emptyList(),
            emptyList(),
            emptyList(),
            emptyList(),
            listOf(
                SignSnapshot(
                    1, 64, -2, "OAK_SIGN",
                    listOf("first", "", "third", "fourth"),
                ),
            ),
        )

        val fields = snapshot.toFields()
        assertEquals("1", fields["sign_count"])
        assertEquals("OAK_SIGN", fields["signs[0].type"])
        assertEquals("first", fields["signs[0].lines[0]"])
        assertEquals("fourth", fields["signs[0].lines[3]"])
        assertEquals(snapshot, RecordingSnapshot.fromFields("world", fields))
    }

    @Test
    fun `看板のない旧フィールドは空として復元する`() {
        val fields = RecordingSnapshot(10L, "world", 0L, false, false, emptyList()).toFields()

        assertFalse(fields.containsKey("sign_count"))
        assertTrue(RecordingSnapshot.fromFields("world", fields)!!.signs.isEmpty())
    }

    @Test
    fun `不正な看板情報は拒否する`() {
        val base = RecordingSnapshot(
            10L,
            "world",
            0L,
            false,
            false,
            emptyList(),
            emptyList(),
            emptyList(),
            emptyList(),
            listOf(SignSnapshot(1, 64, 2, "OAK_SIGN", listOf("hello"))),
        ).toFields()

        val wrongCount = base.toMutableMap().also { it["sign_count"] = "oops" }
        assertTrue(
            assertFailsWith<IllegalArgumentException> {
                RecordingSnapshot.fromFields("world", wrongCount)
            }.message!!.contains("看板数"),
        )

        val missingLine = base.toMutableMap().also { it.remove("signs[0].lines[0]") }
        assertTrue(
            assertFailsWith<IllegalArgumentException> {
                RecordingSnapshot.fromFields("world", missingLine)
            }.message!!.contains("不足"),
        )

        val control = base.toMutableMap().also { it["signs[0].lines[0]"] = "bad\nline" }
        assertTrue(
            assertFailsWith<IllegalArgumentException> {
                RecordingSnapshot.fromFields("world", control)
            }.message!!.contains("行目"),
        )

        assertTrue(
            assertFailsWith<IllegalArgumentException> {
                SignSnapshot(1, 64, 2, "OAK_SIGN", List(SignSnapshot.MAX_LINES + 1) { "x" })
            }.message!!.contains("行数"),
        )
    }
}
