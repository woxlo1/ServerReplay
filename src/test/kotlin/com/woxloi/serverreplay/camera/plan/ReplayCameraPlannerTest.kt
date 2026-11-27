package com.woxloi.serverreplay.camera.plan

import com.woxloi.serverreplay.recording.session.RecordingEvent
import com.woxloi.serverreplay.recording.session.RecordingSnapshot
import com.woxloi.serverreplay.recording.snapshot.EntitySnapshot
import com.woxloi.serverreplay.recording.snapshot.PlayerSnapshot
import com.woxloi.serverreplay.recording.snapshot.SnapshotRecorder
import com.woxloi.serverreplay.replay.file.ReplaySession
import com.woxloi.serverreplay.replay.file.ReplayTimeline
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** カメラ経路が既存スナップショットだけから決定論的に作られることを確認する。 */
class ReplayCameraPlannerTest {

    @Test
    fun `既定では辞書順最初のプレイヤーを間隔ごとに追跡する`() {
        val session = session(
            snapshot(0L, players(0.0)),
            snapshot(SAMPLE_NANOS, players(1.0)),
            snapshot(2 * SAMPLE_NANOS, players(2.0)),
        )

        val result = ReplayCameraPlanner.plan(session)

        assertTrue(result is ReplayCameraPlanResult.Success, result.toString())
        assertEquals(
            listOf(0L, SAMPLE_NANOS, 2 * SAMPLE_NANOS),
            result.path.frames.map { it.elapsedNanos },
        )
        assertEquals(listOf("Alice", "Alice", "Alice"), result.path.frames.map { it.targetName })
        assertEquals(1.0, result.path.frames[1].x)
        assertEquals("world", result.path.frames[0].world)
    }

    @Test
    fun `UUID を指定すると該当プレイヤーを追跡する`() {
        val session = session(snapshot(0L, players(0.0)))

        val result = ReplayCameraPlanner.plan(session, BOB_UUID)

        assertTrue(result is ReplayCameraPlanResult.Success, result.toString())
        assertEquals("Bob", result.path.frames.single().targetName)
        assertEquals(BOB_UUID, result.path.frames.single().targetUuid)
    }

    @Test
    fun `エンティティ種別を指定するとエンティティを追跡する`() {
        val entity = EntitySnapshot(ENTITY_UUID, "ZOMBIE", 3.0, 64.0, -4.0, 10f, -5f)
        val session = session(snapshot(0L, emptyList(), listOf(entity)))

        val result = ReplayCameraPlanner.plan(session, "ZOMBIE")

        assertTrue(result is ReplayCameraPlanResult.Success, result.toString())
        assertEquals(ENTITY_UUID, result.path.frames.single().targetUuid)
        assertEquals("ZOMBIE", result.path.frames.single().targetType)
        assertEquals(null, result.path.frames.single().targetName)
    }

    @Test
    fun `不正な間隔と追跡対象は失敗として返す`() {
        val session = session(snapshot(0L, players(0.0)))

        listOf(0L, -1L, Long.MAX_VALUE).forEach { interval ->
            val result = ReplayCameraPlanner.plan(session, intervalMillis = interval)
            assertTrue(result is ReplayCameraPlanResult.Failure, "間隔: $interval")
            assertTrue(result.reason.isNotBlank())
        }
        val blankFocus = ReplayCameraPlanner.plan(session, "  ")
        assertTrue(blankFocus is ReplayCameraPlanResult.Failure)
        assertTrue(blankFocus.reason.isNotBlank())
    }

    @Test
    fun `スナップショットや追跡対象がなければ失敗する`() {
        val noSnapshot = session(
            RecordingEvent(0L, 0L, "PLAYER_JOIN", "world"),
        )
        assertTrue(ReplayCameraPlanner.plan(noSnapshot) is ReplayCameraPlanResult.Failure)

        val noPose = session(snapshot(0L, emptyList()))
        val result = ReplayCameraPlanner.plan(noPose)
        assertTrue(result is ReplayCameraPlanResult.Failure)
        assertTrue(result.reason.contains("スナップショット"))
    }

    @Test
    fun `上限を超えるスナップショットは失敗する`() {
        val snapshots = (0..CameraLimits.MAX_FRAMES).map { index ->
            snapshot(index * MILLIS, players(index.toDouble()))
        }

        val result = ReplayCameraPlanner.plan(session(*snapshots.toTypedArray()), intervalMillis = 1L)

        assertTrue(result is ReplayCameraPlanResult.Failure)
        assertTrue(result.reason.contains("上限"))
    }

    @Test
    fun `有限でない姿勢は失敗として返す`() {
        val invalid = PlayerSnapshot("uuid-alice", "Alice", Double.NaN, 64.0, 0.0, 0f, 0f)

        val result = ReplayCameraPlanner.plan(session(snapshot(0L, listOf(invalid))))

        assertTrue(result is ReplayCameraPlanResult.Failure)
        assertTrue(result.reason.contains("有限"))
    }

    @Test
    fun `経路は時刻以前のフレームを返し、検査してもカーソルは動かない`() {
        val session = session(snapshot(0L, players(0.0)), snapshot(SAMPLE_NANOS, players(1.0)))
        val before = session.currentIndex()

        val result = ReplayCameraPlanner.plan(session)
        assertTrue(result is ReplayCameraPlanResult.Success, result.toString())
        val path = result.path

        assertEquals(0L, path.atOrBefore(SAMPLE_NANOS - 1)!!.elapsedNanos)
        assertEquals(SAMPLE_NANOS, path.atOrBefore(SAMPLE_NANOS)!!.elapsedNanos)
        assertEquals(before, session.currentIndex())
        assertFailsWith<IllegalArgumentException> { path.atOrBefore(-1L) }
    }

    private fun session(vararg events: RecordingEvent): ReplaySession =
        ReplaySession(ReplayTimeline("session", 0L, events.toList()))

    private fun session(vararg snapshots: RecordingSnapshot): ReplaySession =
        ReplaySession(
            ReplayTimeline(
                "session",
                0L,
                snapshots.mapIndexed { index, snapshot ->
                    RecordingEvent(
                        index.toLong(),
                        snapshot.timestampNanos,
                        SnapshotRecorder.TYPE_SNAPSHOT,
                        snapshot.world,
                        snapshot.toFields(),
                    )
                },
            ),
        )

    private fun snapshot(
        timestampNanos: Long,
        players: List<PlayerSnapshot>,
        entities: List<EntitySnapshot> = emptyList(),
    ): RecordingSnapshot = RecordingSnapshot(
        timestampNanos,
        "world",
        timestampNanos / MILLIS,
        false,
        false,
        players,
        entities,
    )

    private fun players(x: Double): List<PlayerSnapshot> = listOf(
        PlayerSnapshot("uuid-alice", "Alice", x, 64.0, 0.0, 0f, 0f),
        PlayerSnapshot(BOB_UUID, "Bob", -x, 64.0, 1.0, 0f, 0f),
    )

    private companion object {
        const val MILLIS = 1_000_000L
        const val SAMPLE_NANOS = ReplayCameraPlanner.DEFAULT_INTERVAL_MILLIS * MILLIS
        const val BOB_UUID = "uuid-bob"
        const val ENTITY_UUID = "uuid-entity"
    }
}
