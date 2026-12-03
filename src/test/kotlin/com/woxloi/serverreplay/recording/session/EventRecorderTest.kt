package com.woxloi.serverreplay.recording.session

import com.woxloi.serverreplay.recording.snapshot.ContainerItemEnchantmentSnapshot
import com.woxloi.serverreplay.recording.snapshot.ContainerItemMetaSnapshot
import com.woxloi.serverreplay.recording.snapshot.ContainerItemSnapshot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** EventRecorder が変換した内容を確認する。Bukkit は使用しない。 */
class EventRecorderTest {

    @Test
    fun `参加と退出を連番付きで記録する`() {
        val session = startedSession(RecordingBuffer(8))
        val recorder = EventRecorder(session)

        recorder.playerJoin("Alice", "world")
        recorder.playerQuit("Alice", "world")

        val events = session.drain(10)
        assertEquals(listOf(0L, 1L), events.map { it.sequence })
        assertEquals(
            listOf(EventRecorder.TYPE_PLAYER_JOIN, EventRecorder.TYPE_PLAYER_QUIT),
            events.map { it.type },
        )
        assertEquals("Alice", events[0].fields["player"])
        assertEquals("world", events[0].world)
        assertEquals(42L, events[0].timestampNanos)
    }

    @Test
    fun `ブロック操作は種類と座標を記録する`() {
        val session = startedSession(RecordingBuffer(8))
        val recorder = EventRecorder(session)

        recorder.blockBreak("Bob", "world_nether", "STONE", 1, -2, 3)
        recorder.blockPlace("Bob", "world_nether", "DIRT", 4, 5, 6)

        val events = session.drain(10)
        assertEquals(
            listOf(EventRecorder.TYPE_BLOCK_BREAK, EventRecorder.TYPE_BLOCK_PLACE),
            events.map { it.type },
        )
        assertEquals("world_nether", events[0].world)
        assertEquals("STONE", events[0].fields["block_type"])
        assertEquals("1", events[0].fields["x"])
        assertEquals("-2", events[0].fields["y"])
        assertEquals("3", events[0].fields["z"])
        assertEquals("DIRT", events[1].fields["block_type"])
    }

    @Test
    fun `コンテナ変更は座標とスロット要約を記録する`() {
        val session = startedSession(RecordingBuffer(8))
        val recorder = EventRecorder(session)
        val items = listOf(
            ContainerItemSnapshot(0, "DIRT", 4),
            ContainerItemSnapshot(5, "DIAMOND_SWORD", 1),
        )

        recorder.containerChange("Alice", "world", "CHEST", 1, 63, -2, items)

        val event = session.drain(10).single()
        assertEquals(EventRecorder.TYPE_CONTAINER_CHANGE, event.type)
        assertEquals("world", event.world)
        assertEquals("Alice", event.fields["player"])
        assertEquals("CHEST", event.fields["block_type"])
        assertEquals("1", event.fields["x"])
        assertEquals("63", event.fields["y"])
        assertEquals("-2", event.fields["z"])
        assertEquals("2", event.fields["item_count"])
        assertEquals("0", event.fields["items[0].slot"])
        assertEquals("DIRT", event.fields["items[0].material"])
        assertEquals("4", event.fields["items[0].amount"])
        assertEquals("DIAMOND_SWORD", event.fields["items[1].material"])
        assertEquals(42L, event.timestampNanos)
    }

    @Test
    fun `コンテナ変更はアイテムメタデータを記録する`() {
        val session = startedSession(RecordingBuffer(8))
        val recorder = EventRecorder(session)
        val meta = ContainerItemMetaSnapshot(
            displayName = "名前",
            lore = listOf("説明"),
            customModelData = 3,
            enchants = listOf(ContainerItemEnchantmentSnapshot("minecraft:sharpness", 2)),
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

        recorder.containerChange("Alice", "world", "CHEST", 1, 63, -2, listOf(ContainerItemSnapshot(0, "ENCHANTED_BOOK", 1, meta)))

        val event = session.drain(10).single()
        assertEquals("名前", event.fields["items[0].meta.name"])
        assertEquals("1", event.fields["items[0].meta.lore_count"])
        assertEquals("説明", event.fields["items[0].meta.lore[0]"])
        assertEquals("3", event.fields["items[0].meta.custom_model_data"])
        assertEquals("minecraft:sharpness", event.fields["items[0].meta.enchants[0].key"])
        assertEquals("2", event.fields["items[0].meta.enchants[0].level"])
        assertEquals("minecraft:mending", event.fields["items[0].meta.stored_enchants[0].key"])
        assertEquals("1", event.fields["items[0].meta.stored_enchants[0].level"])
        assertEquals("true", event.fields["items[0].meta.hide_tooltip"])
        assertEquals("false", event.fields["items[0].meta.enchantment_glint_override"])
        assertEquals("true", event.fields["items[0].meta.fire_resistant"])
        assertEquals("16", event.fields["items[0].meta.max_stack_size"])
        assertEquals("EPIC", event.fields["items[0].meta.rarity"])
        assertEquals("minecraft:my_style", event.fields["items[0].meta.tooltip_style"])
        assertEquals("minecraft:custom_model", event.fields["items[0].meta.item_model"])
        assertEquals("250", event.fields["items[0].meta.max_damage"])
        assertEquals("true", event.fields["items[0].meta.glider"])
        assertEquals("15", event.fields["items[0].meta.enchantable"])
    }

    @Test
    fun `不正なコンテナ変更は記録しない`() {
        val session = startedSession(RecordingBuffer(8))
        val recorder = EventRecorder(session)

        assertFailsWith<IllegalArgumentException> {
            recorder.containerChange(
                "Alice", "world", "chest", 1, 63, -2,
                listOf(ContainerItemSnapshot(0, "DIRT", 4)),
            )
        }
        assertFailsWith<IllegalArgumentException> {
            recorder.containerChange(
                "Alice", "world", "CHEST", 1, 63, -2,
                listOf(ContainerItemSnapshot(0, "DIRT", 0)),
            )
        }
        assertFailsWith<IllegalArgumentException> {
            recorder.containerChange(
                "Alice", "world", "CHEST", 1, 63, -2,
                listOf(
                    ContainerItemSnapshot(0, "DIRT", 1),
                    ContainerItemSnapshot(0, "STONE", 1),
                ),
            )
        }
        recorder.containerChange(
            "Alice", "world", "CHEST", 1, 63, -2,
            listOf(ContainerItemSnapshot(0, "DIRT", 4)),
        )

        val events = session.drain(10)
        assertEquals(listOf(0L), events.map { it.sequence })
        assertEquals("4", events.single().fields["items[0].amount"])
    }

    @Test
    fun `チャット本文を発言者とワールドとともに記録する`() {
        val session = startedSession(RecordingBuffer(8))
        val recorder = EventRecorder(session)

        recorder.playerChat("Alice", "world", "こんにちは #42")

        val event = session.drain(10).single()
        assertEquals(EventRecorder.TYPE_PLAYER_CHAT, event.type)
        assertEquals("world", event.world)
        assertEquals("Alice", event.fields["player"])
        assertEquals("こんにちは #42", event.fields["message"])
        assertEquals(42L, event.timestampNanos)
    }

    @Test
    fun `不正なチャットは記録しない`() {
        val session = startedSession(RecordingBuffer(8))
        val recorder = EventRecorder(session)

        assertFailsWith<IllegalArgumentException> {
            recorder.playerChat("Alice", "world", "改行\n混入")
        }
        assertFailsWith<IllegalArgumentException> {
            recorder.playerChat("Alice", "world", "   ")
        }
        assertFailsWith<IllegalArgumentException> {
            recorder.playerChat("Alice", "world", "a".repeat(EventRecorder.MAX_MESSAGE_LENGTH + 1))
        }
        recorder.playerChat("Alice", "world", "正常")

        val events = session.drain(10)
        assertEquals(listOf(0L), events.map { it.sequence })
        assertEquals("正常", events.single().fields["message"])
        assertTrue(events.single().fields.keys.all { it == "player" || it == "message" })
    }

    @Test
    fun `移動サンプルを正規化して記録する`() {
        val session = startedSession(RecordingBuffer(8))
        val recorder = EventRecorder(session)

        recorder.playerMove(
            "Alice", "world", "00000000-0000-4000-8000-000000000001",
            1.5, 64.0, -2.25, 190.0f, -30.0f,
        )

        val event = session.drain(10).single()
        assertEquals(EventRecorder.TYPE_PLAYER_MOVE, event.type)
        assertEquals("world", event.world)
        assertEquals("Alice", event.fields["player"])
        assertEquals("00000000-0000-4000-8000-000000000001", event.fields["uuid"])
        assertEquals("1.5", event.fields["x"])
        assertEquals("64.0", event.fields["y"])
        assertEquals("-2.25", event.fields["z"])
        assertEquals("-170.0", event.fields["yaw"])
        assertEquals("-30.0", event.fields["pitch"])
        assertEquals(42L, event.timestampNanos)
    }

    @Test
    fun `不正な移動サンプルは記録しない`() {
        val session = startedSession(RecordingBuffer(16))
        val recorder = EventRecorder(session)
        val uuid = "00000000-0000-4000-8000-000000000001"

        assertFailsWith<IllegalArgumentException> {
            recorder.playerMove("Alice", "world", "not-a-uuid", 0.0, 64.0, 0.0, 0.0f, 0.0f)
        }
        assertFailsWith<IllegalArgumentException> {
            recorder.playerMove("Alice", "world", uuid, Double.NaN, 64.0, 0.0, 0.0f, 0.0f)
        }
        assertFailsWith<IllegalArgumentException> {
            recorder.playerMove("Alice", "world", uuid, 0.0, 320.0, 0.0, 0.0f, 0.0f)
        }
        assertFailsWith<IllegalArgumentException> {
            recorder.playerMove("Alice", "world", uuid, 0.0, 64.0, 0.0, 0.0f, 91.0f)
        }
        assertFailsWith<IllegalArgumentException> {
            recorder.playerMove("  ", "world", uuid, 0.0, 64.0, 0.0, 0.0f, 0.0f)
        }
        recorder.playerMove("Alice", "world", uuid, 0.0, 64.0, 0.0, 0.0f, 0.0f)

        val events = session.drain(10)
        assertEquals(listOf(0L), events.map { it.sequence })
        assertEquals(EventRecorder.TYPE_PLAYER_MOVE, events.single().type)
        assertTrue(events.single().fields.keys.all {
            it in setOf("player", "uuid", "x", "y", "z", "yaw", "pitch")
        })
    }

    @Test
    fun `エンティティ移動サンプルを正規化して記録する`() {
        val session = startedSession(RecordingBuffer(8))
        val recorder = EventRecorder(session)

        recorder.entityMove(
            "world", "00000000-0000-4000-8000-000000000002", "COW",
            1.5, 64.0, -2.25, 190.0f, -30.0f,
        )

        val event = session.drain(10).single()
        assertEquals(EventRecorder.TYPE_ENTITY_MOVE, event.type)
        assertEquals("world", event.world)
        assertEquals("00000000-0000-4000-8000-000000000002", event.fields["uuid"])
        assertEquals("COW", event.fields["type"])
        assertEquals("1.5", event.fields["x"])
        assertEquals("-170.0", event.fields["yaw"])
        assertEquals("-30.0", event.fields["pitch"])
        assertEquals(42L, event.timestampNanos)
    }

    @Test
    fun `不正なエンティティ移動サンプルは記録しない`() {
        val session = startedSession(RecordingBuffer(16))
        val recorder = EventRecorder(session)
        val uuid = "00000000-0000-4000-8000-000000000002"

        assertFailsWith<IllegalArgumentException> {
            recorder.entityMove("world", "not-a-uuid", "COW", 0.0, 64.0, 0.0, 0.0f, 0.0f)
        }
        assertFailsWith<IllegalArgumentException> {
            recorder.entityMove("world", uuid, "cow", 0.0, 64.0, 0.0, 0.0f, 0.0f)
        }
        assertFailsWith<IllegalArgumentException> {
            recorder.entityMove("world", uuid, "COW", Double.NaN, 64.0, 0.0, 0.0f, 0.0f)
        }
        assertFailsWith<IllegalArgumentException> {
            recorder.entityMove("world", uuid, "COW", 0.0, 64.0, 0.0, 0.0f, 91.0f)
        }
        recorder.entityMove("world", uuid, "COW", 0.0, 64.0, 0.0, 0.0f, 0.0f)

        val events = session.drain(10)
        assertEquals(listOf(0L), events.map { it.sequence })
        assertTrue(events.single().fields.keys.all {
            it in setOf("uuid", "type", "x", "y", "z", "yaw", "pitch")
        })
    }

    @Test
    fun `破棄されても連番は進む`() {
        val session = startedSession(RecordingBuffer(1))
        val recorder = EventRecorder(session)

        recorder.playerJoin("Alice", null)
        recorder.playerQuit("Alice", null)
        recorder.blockBreak("Bob", null, "STONE", 0, 0, 0)

        assertEquals(2L, session.droppedEvents())
        assertEquals(0L, session.drain(10).single().sequence)
    }

    private fun startedSession(buffer: RecordingBuffer): RecordingSession =
        RecordingSession("test-session", buffer, clock = { 42L }).also { it.start() }
}
