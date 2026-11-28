package com.woxloi.serverreplay.replay.file

import com.woxloi.serverreplay.replay.model.ReplayFrame
import com.woxloi.serverreplay.replay.model.ReplayState
import com.woxloi.serverreplay.recording.session.EventRecorder
import com.woxloi.serverreplay.recording.session.RecordingEvent
import com.woxloi.serverreplay.recording.session.RecordingSnapshot
import com.woxloi.serverreplay.recording.snapshot.EntitySnapshot
import com.woxloi.serverreplay.recording.snapshot.PlayerSnapshot
import com.woxloi.serverreplay.recording.snapshot.SnapshotRecorder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** ReplaySession と ReplayFrame の統合動作を確認する。 */
class ReplaySessionTest {

    @Test
    fun `初期状態は未再生で現在スナップショットがない`() {
        val session = ReplaySession(timeline())

        assertEquals(ReplayState.IDLE, session.state)
        assertEquals(-1, session.currentIndex())
        assertNull(session.current())
        assertNull(session.currentSnapshot())
        assertNull(session.advanceTo(0L))

        assertEquals(100L, session.snapshotAt(0L)?.timeTicks)
        assertEquals(100L, session.snapshotAt(10L)?.timeTicks)
        assertEquals(300L, session.snapshotAt(20L)?.timeTicks)

        session.start()
        assertEquals(ReplayState.PLAYING, session.state)
    }

    @Test
    fun `指定時刻までのイベントとスナップショットを返す`() {
        val session = ReplaySession(timeline())
        session.start()

        val first = session.advanceTo(5L)!!
        assertEquals(5L, first.elapsedNanos)
        assertEquals(listOf(0L), first.events.map { it.sequence })
        assertEquals(100L, first.snapshot?.timeTicks)
        assertEquals(100L, session.currentSnapshot()?.timeTicks)

        val second = session.advanceTo(15L)!!
        assertEquals(listOf(1L), second.events.map { it.sequence })
        assertEquals(100L, second.snapshot?.timeTicks)

        val third = session.advanceTo(25L)!!
        assertEquals(listOf(2L), third.events.map { it.sequence })
        assertEquals(300L, third.snapshot?.timeTicks)
        assertEquals(300L, session.currentSnapshot()?.timeTicks)

        val fourth = session.advanceTo(30L)!!
        assertEquals(listOf(3L), fourth.events.map { it.sequence })
        assertEquals(300L, fourth.snapshot?.timeTicks)
        assertEquals(ReplayState.ENDED, session.state)
    }

    @Test
    fun `再生中でなければフレームを返さない`() {
        val session = ReplaySession(timeline())
        session.start()
        val first = session.advanceTo(0L)
        assertEquals(listOf(0L), first?.events?.map { it.sequence })

        session.pause()
        assertEquals(ReplayState.PAUSED, session.state)
        assertNull(session.advanceTo(10L))
        assertEquals(0, session.currentIndex())

        session.start()
        val resumed = session.advanceTo(10L)
        assertEquals(listOf(1L), resumed?.events?.map { it.sequence })
    }

    @Test
    fun `シークとリセットで現在状態を更新する`() {
        val session = ReplaySession(timeline())

        session.seekElapsed(15L)
        assertEquals(ReplayState.PAUSED, session.state)
        assertEquals(1, session.currentIndex())
        assertEquals(100L, session.currentSnapshot()?.timeTicks)
        assertNull(session.advanceTo(20L))

        session.reset()
        assertEquals(ReplayState.IDLE, session.state)
        assertEquals(-1, session.currentIndex())
        assertNull(session.currentSnapshot())

        session.seek(2)
        assertEquals(ReplayState.PAUSED, session.state)
        assertEquals(2L, session.current()?.sequence)
        assertEquals(300L, session.currentSnapshot()?.timeTicks)
    }

    @Test
    fun `終了後はリセットしてから再開できる`() {
        val session = ReplaySession(timeline())
        session.start()
        session.advanceTo(0L)
        session.advanceTo(10L)
        session.advanceTo(20L)
        session.advanceTo(30L)
        assertEquals(ReplayState.ENDED, session.state)

        assertFailsWith<IllegalStateException> { session.start() }

        session.reset()
        session.start()
        assertEquals(listOf(0L), session.advanceTo(0L)?.events?.map { it.sequence })
    }

    @Test
    fun `空タイムラインでは空フレームを返して終了する`() {
        val session = ReplaySession(ReplayTimeline("empty", 0L, emptyList()))
        assertNull(session.currentSnapshot())

        session.start()
        val frame = session.advanceTo(0L)!!

        assertEquals(0L, frame.elapsedNanos)
        assertTrue(frame.events.isEmpty())
        assertNull(frame.snapshot)
        assertEquals(ReplayState.ENDED, session.state)
    }

    @Test
    fun `不正な時刻と不正なフレームは拒否する`() {
        val session = ReplaySession(timeline())
        session.start()

        assertFailsWith<IllegalArgumentException> { session.advanceTo(-1L) }

        val events = mutableListOf(RecordingEvent(0, 0L, "TICK"))
        val frame = ReplayFrame(0L, events, null)
        events.clear()

        assertEquals(1, frame.events.size)
        assertFailsWith<IllegalArgumentException> { ReplayFrame(-1L, emptyList(), null) }
    }

    @Test
    fun `指定時刻の投影状態は補間したプレイヤー姿勢を含む`() {
        val uuid = "00000000-0000-4000-8000-000000000001"
        val snapshot = RecordingSnapshot(
            10L,
            "world",
            100L,
            false,
            false,
            listOf(PlayerSnapshot(uuid, "Alice", 0.0, 64.0, 0.0, 0.0f, 0.0f)),
        )
        val move = { sequence: Long, timestamp: Long, x: Double ->
            RecordingEvent(
                sequence = sequence,
                timestampNanos = timestamp,
                type = EventRecorder.TYPE_PLAYER_MOVE,
                world = "world",
                fields = mapOf(
                    "player" to "Alice",
                    "uuid" to uuid,
                    "x" to x.toString(),
                    "y" to "64.0",
                    "z" to "0.0",
                    "yaw" to "0.0",
                    "pitch" to "0.0",
                ),
            )
        }
        val session = ReplaySession(
            ReplayTimeline(
                "session",
                0L,
                listOf(snapshotEvent(0, 10L, snapshot), move(1, 20L, 0.0), move(2, 40L, 10.0)),
            ),
        )

        assertEquals(2, session.movementIndex.sampleCount)
        val atStart = session.stateAt(0L)!!.playerPoses[uuid]!!
        assertEquals(0.0, atStart.x, 0.000001)

        val atMiddle = session.stateAt(20L)!!.playerPoses[uuid]!!
        assertEquals(5.0, atMiddle.x, 0.000001)
        assertEquals("Alice", atMiddle.name)
    }

    @Test
    fun `stateAt はエンティティ移動サンプルを補間して反映する`() {
        val uuid = "00000000-0000-4000-8000-000000000002"
        val snapshot = RecordingSnapshot(
            10L,
            "world",
            100L,
            false,
            false,
            emptyList(),
            listOf(EntitySnapshot(uuid, "COW", 0.0, 64.0, 0.0, 0.0f, 0.0f)),
        )
        val move = { sequence: Long, timestamp: Long, x: Double ->
            RecordingEvent(
                sequence = sequence,
                timestampNanos = timestamp,
                type = EventRecorder.TYPE_ENTITY_MOVE,
                world = "world",
                fields = mapOf(
                    "uuid" to uuid,
                    "type" to "COW",
                    "x" to x.toString(),
                    "y" to "64.0",
                    "z" to "0.0",
                    "yaw" to "0.0",
                    "pitch" to "0.0",
                ),
            )
        }
        val session = ReplaySession(
            ReplayTimeline(
                "session",
                0L,
                listOf(snapshotEvent(0, 10L, snapshot), move(1, 20L, 0.0), move(2, 40L, 10.0)),
            ),
        )

        assertEquals(2, session.entityMovementIndex.sampleCount)
        val atStart = session.stateAt(0L)!!.entityPoses[uuid]!!
        assertEquals(0.0, atStart.x, 0.000001)
        val atMiddle = session.stateAt(20L)!!.entityPoses[uuid]!!
        assertEquals(5.0, atMiddle.x, 0.000001)
        assertEquals("COW", atMiddle.type)
    }

    private fun timeline(): ReplayTimeline {
        val first = RecordingSnapshot(10L, "world", 100L, false, false, emptyList())
        val second = RecordingSnapshot(30L, "world", 300L, true, false, emptyList())
        return ReplayTimeline(
            "session",
            0L,
            listOf(
                snapshotEvent(0, 10L, first),
                RecordingEvent(1, 20L, "PLAYER_JOIN", "world"),
                snapshotEvent(2, 30L, second),
                RecordingEvent(3, 40L, "PLAYER_QUIT", "world"),
            ),
        )
    }

    private fun snapshotEvent(sequence: Long, timestampNanos: Long, snapshot: RecordingSnapshot) =
        RecordingEvent(
            sequence = sequence,
            timestampNanos = timestampNanos,
            type = SnapshotRecorder.TYPE_SNAPSHOT,
            world = snapshot.world,
            fields = snapshot.toFields(),
        )
}
