package com.woxloi.serverreplay.replay.playback

import com.woxloi.serverreplay.recording.session.EventRecorder
import com.woxloi.serverreplay.recording.session.RecordingEvent
import com.woxloi.serverreplay.recording.session.RecordingSnapshot
import com.woxloi.serverreplay.recording.snapshot.PlayerSnapshot
import com.woxloi.serverreplay.recording.snapshot.SnapshotRecorder
import com.woxloi.serverreplay.replay.file.ReplayTimeline
import com.woxloi.serverreplay.replay.model.ReplayPlayerPose
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** プレイヤー移動索引の抽出、補間、除外と上限を確認する。Bukkit は使用しない。 */
class ReplayPlayerMovementIndexTest {

    @Test
    fun `直前と直後のサンプルを時刻で補間する`() {
        val index = ReplayPlayerMovementIndex.from(
            ReplayTimeline(
                "session",
                0L,
                listOf(
                    snapshot(0L, 10L),
                    move(1L, 20L, x = 0.0, yaw = 170.0f),
                    move(2L, 40L, x = 10.0, yaw = -170.0f),
                ),
            ),
        )

        assertEquals(2, index.validEventCount)
        assertEquals(0, index.rejectedEventCount)
        assertEquals(2, index.sampleCount)

        // タイムライン開始はスナップショット時刻 10L なので、絶対時刻 30L は経過 20L。
        val pose = index.posesAt(20L, 0L, WORLD, setOf(NAME), fallback())[UUID]!!
        assertEquals(5.0, pose.x, 0.000001)
        assertEquals(64.0, pose.y, 0.000001)
        assertEquals(0.0, pose.z, 0.000001)
        // 170 -> -170 は -340 ではなく +20 として補間するため、中間は -180 になる。
        assertEquals(-180.0f, pose.yaw, 0.0001f)
        assertEquals(NAME, pose.name)
    }

    @Test
    fun `サンプルがない時刻と範囲外ではスナップショット姿勢を使う`() {
        val index = ReplayPlayerMovementIndex.from(
            ReplayTimeline(
                "session",
                0L,
                listOf(
                    snapshot(0L, 10L),
                    move(1L, 20L, x = 5.0),
                    move(2L, 40L, x = 8.0),
                ),
            ),
        )
        val before = fallback(x = 1.0)

        assertEquals(1.0, index.posesAt(5L, 0L, WORLD, setOf(NAME), before)[UUID]!!.x, 0.000001)
        // 経過 10L と 30L のサンプルの中間は経過 20L。
        assertEquals(6.5, index.posesAt(20L, 0L, WORLD, setOf(NAME), before)[UUID]!!.x, 0.000001)
        assertEquals(8.0, index.posesAt(60L, 0L, WORLD, setOf(NAME), before)[UUID]!!.x, 0.000001)
        // スナップショットより古いサンプルは使わない。
        assertEquals(1.0, index.posesAt(20L, 15L, WORLD, setOf(NAME), before)[UUID]!!.x, 0.000001)
        // 別ワールドのサンプルは使わない。
        assertEquals(1.0, index.posesAt(30L, 0L, "other", setOf(NAME), before)[UUID]!!.x, 0.000001)
    }

    @Test
    fun `不正なサンプルは再生を失敗させず索引から除外する`() {
        val invalid = listOf(
            rawMove(1L, 11L, mapOf("uuid" to "bad-uuid")),
            rawMove(2L, 12L, mapOf("x" to "NaN")),
            rawMove(3L, 13L, mapOf("y" to "320.0")),
            rawMove(4L, 14L, mapOf("pitch" to "91.0")),
            rawMove(5L, 15L, mapOf("player" to "  ")),
        )
        val index = ReplayPlayerMovementIndex.from(
            ReplayTimeline("session", 0L, listOf(snapshot(0L, 10L)) + invalid + move(6L, 20L, x = 4.0)),
        )

        assertEquals(1, index.validEventCount)
        assertEquals(5, index.rejectedEventCount)
        assertEquals(1, index.sampleCount)
        assertEquals(4.0, index.posesAt(20L, 0L, WORLD, setOf(NAME), fallback())[UUID]!!.x, 0.000001)
    }

    @Test
    fun `プレイヤー単位の上限で古いサンプルから破棄する`() {
        val moves = ArrayList<RecordingEvent>()
        repeat(ReplayPlayerMovementIndex.MAX_SAMPLES_PER_PLAYER + 2) { index ->
            moves += move(index.toLong() + 1L, index.toLong() + 11L, x = index.toDouble())
        }
        val index = ReplayPlayerMovementIndex.from(
            ReplayTimeline("session", 0L, listOf(snapshot(0L, 10L)) + moves),
        )

        assertEquals(ReplayPlayerMovementIndex.MAX_SAMPLES_PER_PLAYER, index.sampleCount)
        assertEquals(2, index.trimmedEventCount)
        assertEquals(
            2.0,
            index.posesAt(3L, 0L, WORLD, setOf(NAME), fallback())[UUID]!!.x,
            0.000001,
        )
    }

    @Test
    fun `全体の上限で古いサンプルから破棄する`() {
        val moves = ArrayList<RecordingEvent>()
        repeat(9) { player ->
            repeat(ReplayPlayerMovementIndex.MAX_SAMPLES_PER_PLAYER) { index ->
                moves += move(
                    sequence = (player * ReplayPlayerMovementIndex.MAX_SAMPLES_PER_PLAYER + index).toLong() + 1L,
                    timestampNanos = (player * ReplayPlayerMovementIndex.MAX_SAMPLES_PER_PLAYER + index).toLong() + 11L,
                    uuid = "00000000-0000-4000-8000-${"%012d".format(player + 1)}",
                    x = index.toDouble(),
                )
            }
        }
        val index = ReplayPlayerMovementIndex.from(
            ReplayTimeline("session", 0L, listOf(snapshot(0L, 10L)) + moves),
        )

        assertEquals(ReplayPlayerMovementIndex.MAX_TOTAL_SAMPLES, index.sampleCount)
        assertEquals(moves.size - ReplayPlayerMovementIndex.MAX_TOTAL_SAMPLES, index.trimmedEventCount)
        assertTrue(index.validEventCount == moves.size)
    }

    private fun fallback(x: Double = 0.0) = mapOf(
        UUID to ReplayPlayerPose(UUID, NAME, x, 64.0, 0.0, 0.0f, 0.0f),
    )

    private fun snapshot(sequence: Long, timestampNanos: Long): RecordingEvent {
        val snapshot = RecordingSnapshot(
            timestampNanos,
            WORLD,
            100L,
            false,
            false,
            listOf(PlayerSnapshot(UUID, NAME, 0.0, 64.0, 0.0, 0.0f, 0.0f)),
        )
        return RecordingEvent(
            sequence = sequence,
            timestampNanos = timestampNanos,
            type = SnapshotRecorder.TYPE_SNAPSHOT,
            world = WORLD,
            fields = snapshot.toFields(),
        )
    }

    private fun move(
        sequence: Long,
        timestampNanos: Long,
        x: Double,
        uuid: String = UUID,
        name: String = NAME,
        yaw: Float = 0.0f,
        world: String? = WORLD,
    ): RecordingEvent = rawMove(
        sequence,
        timestampNanos,
        mapOf(
            "player" to name,
            "uuid" to uuid,
            "x" to x.toString(),
            "y" to "64.0",
            "z" to "0.0",
            "yaw" to yaw.toString(),
            "pitch" to "0.0",
        ),
        world,
    )

    private fun rawMove(
        sequence: Long,
        timestampNanos: Long,
        overrides: Map<String, String>,
        world: String? = WORLD,
    ): RecordingEvent {
        val fields = linkedMapOf(
            "player" to NAME,
            "uuid" to UUID,
            "x" to "0.0",
            "y" to "64.0",
            "z" to "0.0",
            "yaw" to "0.0",
            "pitch" to "0.0",
        )
        fields.putAll(overrides)
        return RecordingEvent(
            sequence = sequence,
            timestampNanos = timestampNanos,
            type = EventRecorder.TYPE_PLAYER_MOVE,
            world = world,
            fields = fields,
        )
    }

    private companion object {
        const val UUID = "00000000-0000-4000-8000-000000000001"
        const val NAME = "Alice"
        const val WORLD = "world"
    }
}
