package com.woxloi.serverreplay.recording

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
}
