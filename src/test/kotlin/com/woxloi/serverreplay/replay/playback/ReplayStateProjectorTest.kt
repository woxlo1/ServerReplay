package com.woxloi.serverreplay.replay.playback

import com.woxloi.serverreplay.replay.file.ReplaySession
import com.woxloi.serverreplay.replay.file.ReplayTimeline
import com.woxloi.serverreplay.replay.model.ReplayBlockPosition
import com.woxloi.serverreplay.replay.model.ReplayState
import com.woxloi.serverreplay.recording.session.EventRecorder
import com.woxloi.serverreplay.recording.session.RecordingEvent
import com.woxloi.serverreplay.recording.session.RecordingSnapshot
import com.woxloi.serverreplay.recording.snapshot.ContainerItemSnapshot
import com.woxloi.serverreplay.recording.snapshot.ContainerSnapshot
import com.woxloi.serverreplay.recording.snapshot.EntitySnapshot
import com.woxloi.serverreplay.recording.snapshot.PlayerSnapshot
import com.woxloi.serverreplay.recording.snapshot.SignSnapshot
import com.woxloi.serverreplay.recording.snapshot.SnapshotRecorder
import com.woxloi.serverreplay.recording.snapshot.TerrainBlockSnapshot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** スナップショットとイベントからの状態投影を確認する。 */
class ReplayStateProjectorTest {

    @Test
    fun `スナップショットから初期状態を構築する`() {
        val state = ReplayStateProjector.project(snapshot(), emptyList())

        assertEquals(10L, state.snapshotTimestampNanos)
        assertEquals("world", state.world)
        assertEquals(100L, state.timeTicks)
        assertTrue(state.raining)
        assertFalse(state.thundering)
        assertEquals(setOf("a", "b"), state.playerNames)
        assertEquals(setOf("uuid-a", "uuid-b"), state.playerPoses.keys)
        assertEquals("a", state.playerPoses["uuid-a"]!!.name)
        assertTrue(state.blockChanges.isEmpty())
        assertEquals(0, state.appliedEventCount)
        assertEquals(0, state.ignoredEventCount)
    }

    @Test
    fun `参加と退出でプレイヤー集合を更新する`() {
        val events = listOf(join(1L, 20L, "c"), quit(2L, 30L, "a"))
        val state = ReplayStateProjector.project(snapshot(), events)

        assertEquals(setOf("b", "c"), state.playerNames)
        assertEquals(setOf("uuid-b"), state.playerPoses.keys)
        assertEquals(2, state.appliedEventCount)
        assertEquals(0, state.ignoredEventCount)
    }

    @Test
    fun `配置と破壊でブロック変更を記録する`() {
        val events = listOf(
            place(1L, 20L, "STONE", 1, 2, 3),
            breakBlock(2L, 30L, 1, 2, 3),
            place(3L, 40L, "DIRT", 4, 5, 6),
        )
        val state = ReplayStateProjector.project(snapshot(), events)

        assertEquals(
            mapOf(
                ReplayBlockPosition(1, 2, 3) to null,
                ReplayBlockPosition(4, 5, 6) to "DIRT",
            ),
            state.blockChanges,
        )
        assertEquals(3, state.appliedEventCount)
    }

    @Test
    fun `他ワールド未知種別スナップショットは無視する`() {
        val base = snapshot()
        val events = listOf(
            join(1L, 20L, "other", world = "nether"),
            RecordingEvent(2L, 30L, "CUSTOM", "world"),
            snapshotEvent(3L, 40L, base),
        )
        val state = ReplayStateProjector.project(base, events)

        assertEquals(setOf("a", "b"), state.playerNames)
        assertTrue(state.blockChanges.isEmpty())
        assertEquals(0, state.appliedEventCount)
        assertEquals(3, state.ignoredEventCount)
    }

    @Test
    fun `必須情報不足と不正値は連番を含む日本語エラーを返す`() {
        val base = snapshot()

        val missingPlayer = assertFailsWith<IllegalArgumentException> {
            ReplayStateProjector.project(
                base,
                listOf(join(7L, 20L, "")),
            )
        }
        assertTrue(missingPlayer.message!!.contains("player"))
        assertTrue(missingPlayer.message!!.contains("7"))

        val missingType = assertFailsWith<IllegalArgumentException> {
            ReplayStateProjector.project(
                base,
                listOf(
                    RecordingEvent(
                        8L,
                        20L,
                        EventRecorder.TYPE_BLOCK_PLACE,
                        "world",
                        mapOf("x" to "1", "y" to "2", "z" to "3"),
                    ),
                ),
            )
        }
        assertTrue(missingType.message!!.contains("block_type"))
        assertTrue(missingType.message!!.contains("8"))

        val badCoordinate = assertFailsWith<IllegalArgumentException> {
            ReplayStateProjector.project(
                base,
                listOf(
                    RecordingEvent(
                        9L,
                        20L,
                        EventRecorder.TYPE_BLOCK_BREAK,
                        "world",
                        mapOf("x" to "oops", "y" to "2", "z" to "3"),
                    ),
                ),
            )
        }
        assertTrue(badCoordinate.message!!.contains("座標"))
        assertTrue(badCoordinate.message!!.contains("9"))
    }

    @Test
    fun `連番が単調でないイベント列は拒否する`() {
        val error = assertFailsWith<IllegalArgumentException> {
            ReplayStateProjector.project(
                snapshot(),
                listOf(join(2L, 20L, "c"), quit(1L, 30L, "a")),
            )
        }

        assertTrue(error.message!!.contains("連番"))
        assertTrue(error.message!!.contains("1"))
    }

    @Test
    fun `入力リストを変更しても投影状態は変わらない`() {
        val players = mutableListOf(player("a"))
        val base = RecordingSnapshot(10L, "world", 100L, false, false, players)
        val events = mutableListOf(join(1L, 20L, "b"))

        val state = ReplayStateProjector.project(base, events)
        players.clear()
        events.clear()

        assertEquals(setOf("a", "b"), state.playerNames)
        assertEquals(setOf("uuid-a"), state.playerPoses.keys)
        assertEquals(1, state.appliedEventCount)
    }

    @Test
    fun `stateAt は対象スナップショット以降のイベントを適用しカーソルを動かさない`() {
        val first = snapshot()
        val second = RecordingSnapshot(40L, "world", 200L, false, true, listOf(player("b")))
        val timeline = ReplayTimeline(
            "session",
            0L,
            listOf(
                snapshotEvent(0L, 10L, first),
                join(1L, 20L, "c"),
                place(2L, 30L, "STONE", 1, 2, 3),
                snapshotEvent(3L, 40L, second),
                quit(4L, 50L, "b"),
            ),
        )
        val session = ReplaySession(timeline)

        val early = session.stateAt(15L)!!
        assertEquals(setOf("a", "b", "c"), early.playerNames)
        assertTrue(early.blockChanges.isEmpty())
        assertEquals(1, early.appliedEventCount)
        assertEquals(1, early.ignoredEventCount)

        val middle = session.stateAt(25L)!!
        assertEquals(setOf("a", "b", "c"), middle.playerNames)
        assertEquals("STONE", middle.blockChanges[ReplayBlockPosition(1, 2, 3)])
        assertEquals(2, middle.appliedEventCount)

        val afterSecond = session.stateAt(45L)!!
        assertEquals(40L, afterSecond.snapshotTimestampNanos)
        assertEquals(200L, afterSecond.timeTicks)
        assertTrue(afterSecond.playerNames.isEmpty())
        assertTrue(afterSecond.blockChanges.isEmpty())
        assertTrue(afterSecond.initialTerrain.isEmpty())
        assertEquals(1, afterSecond.appliedEventCount)
        assertEquals(1, afterSecond.ignoredEventCount)

        assertTrue(session.stateAt(55L)!!.playerNames.isEmpty())
        assertEquals(ReplayState.IDLE, session.state)
        assertEquals(-1, session.currentIndex())
        assertFailsWith<IllegalArgumentException> { session.stateAt(-1L) }
    }

    @Test
    fun `スナップショットのエンティティ姿勢を保持する`() {
        val state = ReplayStateProjector.project(
            snapshot(
                entities = listOf(
                    EntitySnapshot("uuid-cow", "COW", 1.0, 2.0, 3.0, 90f, 0f),
                    EntitySnapshot("uuid-zombie", "ZOMBIE", 4.0, 5.0, 6.0, 0f, 0f),
                ),
            ),
            emptyList(),
        )

        assertEquals(setOf("uuid-cow", "uuid-zombie"), state.entityPoses.keys)
        assertEquals("COW", state.entityPoses["uuid-cow"]!!.type)
        assertEquals(3.0, state.entityPoses["uuid-cow"]!!.z)
    }

    @Test
    fun `スナップショットの初期地形を保持する`() {
        val state = ReplayStateProjector.project(
            snapshot(
                terrain = listOf(
                    TerrainBlockSnapshot(-4, 63, -4, "STONE"),
                    TerrainBlockSnapshot(3, 63, 3, "DIRT"),
                ),
            ),
            emptyList(),
        )

        assertEquals(
            mapOf(
                ReplayBlockPosition(-4, 63, -4) to "STONE",
                ReplayBlockPosition(3, 63, 3) to "DIRT",
            ),
            state.initialTerrain,
        )
        assertTrue(state.blockChanges.isEmpty())
    }

    @Test
    fun `スナップショットのコンテナ初期状態を保持する`() {
        val state = ReplayStateProjector.project(
            snapshot(
                containers = listOf(
                    ContainerSnapshot(
                        1, 63, -2, "CHEST",
                        listOf(ContainerItemSnapshot(0, "DIRT", 8)),
                    ),
                ),
            ),
            emptyList(),
        )

        assertEquals(1, state.initialContainers.size)
        assertEquals(ReplayBlockPosition(1, 63, -2), state.initialContainers.single().position)
        assertEquals("CHEST", state.initialContainers.single().type)
        assertEquals(8, state.initialContainers.single().items.single().amount)
    }

    @Test
    fun `同じ座標のブロック変更はコンテナ初期状態から外す`() {
        val state = ReplayStateProjector.project(
            snapshot(
                containers = listOf(
                    ContainerSnapshot(
                        1, 63, 2, "CHEST",
                        listOf(ContainerItemSnapshot(0, "DIRT", 8)),
                    ),
                ),
            ),
            listOf(place(1L, 20L, "STONE", 1, 63, 2)),
        )

        assertTrue(state.initialContainers.isEmpty())
        assertEquals("STONE", state.blockChanges[ReplayBlockPosition(1, 63, 2)])
    }

    @Test
    fun `コンテナ変更イベントは座標ごとの最新内容を保持する`() {
        val state = ReplayStateProjector.project(
            snapshot(),
            listOf(
                containerChangeEvent(1L, 20L, listOf(ContainerItemSnapshot(0, "DIRT", 4))),
                containerChangeEvent(2L, 30L, listOf(ContainerItemSnapshot(0, "DIRT", 8))),
            ),
        )

        assertEquals(1, state.containerChanges.size)
        assertEquals(ReplayBlockPosition(1, 64, -2), state.containerChanges.single().position)
        assertEquals("CHEST", state.containerChanges.single().type)
        assertEquals(8, state.containerChanges.single().items.single().amount)
    }

    @Test
    fun `同じ座標のブロック変更はコンテナ変更から外す`() {
        val state = ReplayStateProjector.project(
            snapshot(),
            listOf(
                containerChangeEvent(1L, 20L, listOf(ContainerItemSnapshot(0, "DIRT", 4))),
                place(2L, 30L, "STONE", 1, 64, -2),
            ),
        )

        assertTrue(state.containerChanges.isEmpty())
        assertEquals("STONE", state.blockChanges[ReplayBlockPosition(1, 64, -2)])
    }

    @Test
    fun `不正なコンテナ変更イベントは拒否する`() {
        val broken = RecordingEvent(
            sequence = 1L,
            timestampNanos = 20L,
            type = EventRecorder.TYPE_CONTAINER_CHANGE,
            world = "world",
            fields = mapOf(
                EventRecorder.FIELD_X to "1",
                EventRecorder.FIELD_Y to "64",
                EventRecorder.FIELD_Z to "-2",
                EventRecorder.FIELD_BLOCK_TYPE to "CHEST",
                EventRecorder.FIELD_ITEM_COUNT to "1",
            ),
        )

        val error = assertFailsWith<IllegalArgumentException> {
            ReplayStateProjector.project(snapshot(), listOf(broken))
        }
        assertTrue(error.message!!.contains("コンテナ変更"))

        val extra = containerChangeEvent(1L, 20L, listOf(ContainerItemSnapshot(0, "DIRT", 4)))
            .copy(fields = EventRecorder.containerChangeFields(
                "Alice", "CHEST", 1, 64, -2,
                listOf(ContainerItemSnapshot(0, "DIRT", 4)),
            ) + ("items[1].slot" to "1"))
        val extraError = assertFailsWith<IllegalArgumentException> {
            ReplayStateProjector.project(snapshot(), listOf(extra))
        }
        assertTrue(extraError.message!!.contains("一致しません"))
    }

    @Test
    fun `スナップショットの看板初期状態を保持する`() {
        val state = ReplayStateProjector.project(
            snapshot(
                signs = listOf(
                    SignSnapshot(1, 64, -2, "OAK_SIGN", listOf("first", "", "third", "fourth")),
                ),
            ),
            emptyList(),
        )

        assertEquals(1, state.initialSigns.size)
        assertEquals(ReplayBlockPosition(1, 64, -2), state.initialSigns.single().position)
        assertEquals("OAK_SIGN", state.initialSigns.single().type)
        assertEquals(listOf("first", "", "third", "fourth"), state.initialSigns.single().lines)
    }

    @Test
    fun `同じ座標のブロック変更は看板初期状態から外す`() {
        val state = ReplayStateProjector.project(
            snapshot(
                signs = listOf(SignSnapshot(1, 64, 2, "OAK_SIGN", listOf("hello"))),
            ),
            listOf(place(1L, 20L, "STONE", 1, 64, 2)),
        )

        assertTrue(state.initialSigns.isEmpty())
        assertEquals("STONE", state.blockChanges[ReplayBlockPosition(1, 64, 2)])
    }

    private fun player(name: String) = PlayerSnapshot(
        uuid = "uuid-$name",
        name = name,
        x = 0.0,
        y = 0.0,
        z = 0.0,
        yaw = 0f,
        pitch = 0f,
    )

    private fun snapshot(
        players: List<PlayerSnapshot> = listOf(player("a"), player("b")),
        entities: List<EntitySnapshot> = emptyList(),
        terrain: List<TerrainBlockSnapshot> = emptyList(),
        containers: List<ContainerSnapshot> = emptyList(),
        signs: List<SignSnapshot> = emptyList(),
    ) = RecordingSnapshot(10L, "world", 100L, true, false, players, entities, terrain, containers, signs)

    private fun join(
        sequence: Long,
        timestampNanos: Long,
        name: String,
        world: String? = "world",
    ) = RecordingEvent(
        sequence,
        timestampNanos,
        EventRecorder.TYPE_PLAYER_JOIN,
        world,
        mapOf("player" to name),
    )

    private fun quit(
        sequence: Long,
        timestampNanos: Long,
        name: String,
        world: String? = "world",
    ) = RecordingEvent(
        sequence,
        timestampNanos,
        EventRecorder.TYPE_PLAYER_QUIT,
        world,
        mapOf("player" to name),
    )

    private fun place(
        sequence: Long,
        timestampNanos: Long,
        type: String,
        x: Int,
        y: Int,
        z: Int,
    ) = RecordingEvent(
        sequence,
        timestampNanos,
        EventRecorder.TYPE_BLOCK_PLACE,
        "world",
        mapOf("block_type" to type, "x" to x.toString(), "y" to y.toString(), "z" to z.toString()),
    )

    private fun containerChangeEvent(
        sequence: Long,
        timestampNanos: Long,
        items: List<ContainerItemSnapshot>,
    ) = RecordingEvent(
        sequence,
        timestampNanos,
        EventRecorder.TYPE_CONTAINER_CHANGE,
        "world",
        EventRecorder.containerChangeFields("Alice", "CHEST", 1, 64, -2, items),
    )

    private fun breakBlock(
        sequence: Long,
        timestampNanos: Long,
        x: Int,
        y: Int,
        z: Int,
    ) = RecordingEvent(
        sequence,
        timestampNanos,
        EventRecorder.TYPE_BLOCK_BREAK,
        "world",
        mapOf("x" to x.toString(), "y" to y.toString(), "z" to z.toString()),
    )

    private fun snapshotEvent(
        sequence: Long,
        timestampNanos: Long,
        snapshot: RecordingSnapshot,
    ) = RecordingEvent(
        sequence,
        timestampNanos,
        SnapshotRecorder.TYPE_SNAPSHOT,
        snapshot.world,
        snapshot.toFields(),
    )
}
