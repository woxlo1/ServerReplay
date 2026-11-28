package com.woxloi.serverreplay.replay.playback

import com.woxloi.serverreplay.recording.session.EventRecorder
import com.woxloi.serverreplay.recording.session.RecordingEvent
import com.woxloi.serverreplay.recording.session.RecordingSnapshot
import com.woxloi.serverreplay.recording.snapshot.EntitySnapshot
import com.woxloi.serverreplay.recording.snapshot.SnapshotRecorder
import com.woxloi.serverreplay.replay.file.ReplayTimeline
import com.woxloi.serverreplay.replay.model.ReplayEntityPose
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** エンティティ移動索引の抽出、補間、除外と上限を確認する。Bukkit は使用しない。 */
class ReplayEntityMovementIndexTest {

    @Test
    fun `直前と直後のサンプルを時刻で補間する`() {
        val index = ReplayEntityMovementIndex.from(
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
        val pose = index.posesAt(20L, 0L, WORLD, fallback())[UUID]!!
        assertEquals(5.0, pose.x, 0.000001)
        assertEquals(64.0, pose.y, 0.000001)
        assertEquals(0.0, pose.z, 0.000001)
        assertEquals(-180.0f, pose.yaw, 0.0001f)
        assertEquals(TYPE, pose.type)
    }

    @Test
    fun `サンプルがない時刻と範囲外ではスナップショット姿勢を使う`() {
        val index = ReplayEntityMovementIndex.from(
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

        assertEquals(1.0, index.posesAt(5L, 0L, WORLD, before)[UUID]!!.x, 0.000001)
        assertEquals(6.5, index.posesAt(20L, 0L, WORLD, before)[UUID]!!.x, 0.000001)
        assertEquals(8.0, index.posesAt(60L, 0L, WORLD, before)[UUID]!!.x, 0.000001)
        // スナップショットより古いサンプルは使わない。
        assertEquals(1.0, index.posesAt(20L, 15L, WORLD, before)[UUID]!!.x, 0.000001)
        // 別ワールドのサンプルは使わない。
        assertEquals(1.0, index.posesAt(30L, 0L, "other", before)[UUID]!!.x, 0.000001)
    }

    @Test
    fun `スナップショットに存在しない UUID は追加しない`() {
        val other = "00000000-0000-4000-8000-000000000009"
        val index = ReplayEntityMovementIndex.from(
            ReplayTimeline("session", 0L, listOf(snapshot(0L, 10L), move(1L, 20L, uuid = other, x = 5.0))),
        )

        assertEquals(1, index.validEventCount)
        assertEquals(setOf(UUID), index.posesAt(30L, 0L, WORLD, fallback()).keys)
    }

    @Test
    fun `不正なサンプルは再生を失敗させず索引から除外する`() {
        val invalid = listOf(
            rawMove(1L, 11L, mapOf("uuid" to "bad-uuid")),
            rawMove(2L, 12L, mapOf("type" to "cow")),
            rawMove(3L, 13L, mapOf("x" to "NaN")),
            rawMove(4L, 14L, mapOf("y" to "320.0")),
            rawMove(5L, 15L, mapOf("pitch" to "91.0")),
        )
        val index = ReplayEntityMovementIndex.from(
            ReplayTimeline("session", 0L, listOf(snapshot(0L, 10L)) + invalid + move(6L, 20L, x = 4.0)),
        )

        assertEquals(1, index.validEventCount)
        assertEquals(5, index.rejectedEventCount)
        assertEquals(1, index.sampleCount)
        assertEquals(4.0, index.posesAt(20L, 0L, WORLD, fallback())[UUID]!!.x, 0.000001)
    }

    @Test
    fun `個体単位と全体の上限で古いサンプルから破棄する`() {
        val moves = ArrayList<RecordingEvent>()
        repeat(ReplayEntityMovementIndex.MAX_SAMPLES_PER_ENTITY + 2) { index ->
            moves += move(index.toLong() + 1L, index.toLong() + 11L, x = index.toDouble())
        }
        val perEntity = ReplayEntityMovementIndex.from(
            ReplayTimeline("session", 0L, listOf(snapshot(0L, 10L)) + moves),
        )
        assertEquals(ReplayEntityMovementIndex.MAX_SAMPLES_PER_ENTITY, perEntity.sampleCount)
        assertEquals(2, perEntity.trimmedEventCount)
        assertEquals(
            2.0,
            perEntity.posesAt(3L, 0L, WORLD, fallback())[UUID]!!.x,
            0.000001,
        )

        val all = ArrayList<RecordingEvent>()
        repeat(9) { entity ->
            repeat(ReplayEntityMovementIndex.MAX_SAMPLES_PER_ENTITY) { index ->
                all += move(
                    sequence = (entity * ReplayEntityMovementIndex.MAX_SAMPLES_PER_ENTITY + index).toLong() + 1L,
                    timestampNanos = (entity * ReplayEntityMovementIndex.MAX_SAMPLES_PER_ENTITY + index).toLong() + 11L,
                    uuid = "00000000-0000-4000-8000-${"%012d".format(entity + 1)}",
                    x = index.toDouble(),
                )
            }
        }
        val global = ReplayEntityMovementIndex.from(
            ReplayTimeline("session", 0L, listOf(snapshot(0L, 10L)) + all),
        )
        assertEquals(ReplayEntityMovementIndex.MAX_TOTAL_SAMPLES, global.sampleCount)
        assertEquals(all.size - ReplayEntityMovementIndex.MAX_TOTAL_SAMPLES, global.trimmedEventCount)
        assertTrue(global.validEventCount == all.size)
    }

    private fun fallback(x: Double = 0.0) = mapOf(
        UUID to ReplayEntityPose(UUID, TYPE, x, 64.0, 0.0, 0.0f, 0.0f),
    )

    private fun snapshot(sequence: Long, timestampNanos: Long): RecordingEvent {
        val snapshot = RecordingSnapshot(
            timestampNanos,
            WORLD,
            100L,
            false,
            false,
            emptyList(),
            listOf(EntitySnapshot(UUID, TYPE, 0.0, 64.0, 0.0, 0.0f, 0.0f)),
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
        yaw: Float = 0.0f,
        world: String? = WORLD,
    ): RecordingEvent = rawMove(
        sequence,
        timestampNanos,
        mapOf(
            "uuid" to uuid,
            "type" to TYPE,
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
            "uuid" to UUID,
            "type" to TYPE,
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
            type = EventRecorder.TYPE_ENTITY_MOVE,
            world = world,
            fields = fields,
        )
    }

    private companion object {
        const val UUID = "00000000-0000-4000-8000-000000000001"
        const val TYPE = "COW"
        const val WORLD = "world"
    }
}
