package com.woxloi.serverreplay.replay.playback

import com.woxloi.serverreplay.replay.model.ReplayEntityPose
import com.woxloi.serverreplay.replay.model.ReplayProjectedState
import com.woxloi.serverreplay.replay.model.ReplayWorldId
import com.woxloi.serverreplay.replay.model.ReplayWorldIdResult
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** エンティティ姿勢プランナーと port の server-free 契約を確認する。 */
class ReplayEntityPlaybackPlannerTest {

    @Test
    fun `種別と UUID の昇順で決定的にプランする`() {
        val first = "00000000-0000-0000-0000-000000000001"
        val second = "00000000-0000-0000-0000-000000000002"
        val third = "00000000-0000-0000-0000-000000000003"
        val state = projected(
            pose(third, "ZOMBIE", 2.0),
            pose(first, "COW", 1.0),
            pose(second, "COW", 3.0),
        )

        val result = ReplayEntityPlaybackPlanner.plan(state)

        assertTrue(result is ReplayEntityPlaybackPlanResult.Success)
        assertEquals(listOf(first, second, third), result.poses.map { it.uuid })
        assertEquals(listOf(1.0, 3.0, 2.0), result.poses.map { it.x })
        assertEquals(3, state.entityPoses.size)
    }

    @Test
    fun `空の投影状態なら空のプランを返す`() {
        val result = ReplayEntityPlaybackPlanner.plan(projected())

        assertTrue(result is ReplayEntityPlaybackPlanResult.Success)
        assertTrue(result.poses.isEmpty())
    }

    @Test
    fun `不正な UUID と種別は拒否する`() {
        assertFailureContains(
            ReplayEntityPlaybackPlanner.plan(projected(pose("not-a-uuid", "COW", 0.0))),
            "UUID",
        )
        assertFailureContains(
            ReplayEntityPlaybackPlanner.plan(projected(pose(uuid("cow"), "cow", 0.0))),
            "種別",
        )
    }

    @Test
    fun `不正な数値と範囲外の座標は拒否する`() {
        val id = uuid("cow")
        assertFailureContains(
            ReplayEntityPlaybackPlanner.plan(
                projected(pose(id, "COW", 0.0).copy(x = Double.NaN)),
            ),
            "数値",
        )
        assertFailureContains(
            ReplayEntityPlaybackPlanner.plan(
                projected(
                    pose(id, "COW", ReplayEntityPlaybackPlanner.MAX_COORDINATE + 1),
                ),
            ),
            "座標",
        )
    }

    @Test
    fun `範囲外のピッチと上限超過は拒否する`() {
        val id = uuid("cow")
        assertFailureContains(
            ReplayEntityPlaybackPlanner.plan(
                projected(
                    pose(id, "COW", 0.0).copy(pitch = ReplayEntityPlaybackPlanner.MAX_PITCH + 1),
                ),
            ),
            "視点",
        )

        val poses = (0..ReplayEntityPlaybackPlanner.MAX_ENTITIES_PER_FRAME).map { index ->
            pose(uuid("entity-$index"), "COW", index.toDouble())
        }
        assertFailureContains(
            ReplayEntityPlaybackPlanner.plan(projected(*poses.toTypedArray())),
            "上限",
        )
    }

    @Test
    fun `no-op target はエンティティに触れず成功を返す`() {
        val idResult = ReplayWorldId.fromFileName("server.srr")
        assertTrue(idResult is ReplayWorldIdResult.Success)

        assertEquals(
            ReplayPlaybackResult.Success(0),
            NoOpReplayPlaybackTarget.applyEntities(idResult.id, emptyList()),
        )
    }

    private fun uuid(name: String): String = UUID.nameUUIDFromBytes(name.toByteArray()).toString()

    private fun pose(uuid: String, type: String, x: Double) = ReplayEntityPose(
        uuid = uuid,
        type = type,
        x = x,
        y = 0.0,
        z = 0.0,
        yaw = 0f,
        pitch = 0f,
    )

    private fun projected(
        vararg poses: ReplayEntityPose,
    ): ReplayProjectedState = ReplayProjectedState(
        snapshotTimestampNanos = 0L,
        world = "world",
        timeTicks = 0L,
        raining = false,
        thundering = false,
        playerNames = emptySet(),
        playerPoses = emptyMap(),
        entityPoses = poses.associateBy { it.uuid },
        blockChanges = emptyMap(),
        appliedEventCount = 0,
        ignoredEventCount = 0,
    )

    private fun assertFailureContains(
        result: ReplayEntityPlaybackPlanResult,
        fragment: String,
    ) {
        assertTrue(result is ReplayEntityPlaybackPlanResult.Failure)
        assertTrue(result.reason.contains(fragment), "理由に '$fragment' がありません: ${result.reason}")
    }
}
