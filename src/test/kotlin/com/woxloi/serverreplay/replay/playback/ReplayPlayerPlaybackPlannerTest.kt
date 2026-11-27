package com.woxloi.serverreplay.replay.playback

import com.woxloi.serverreplay.replay.model.ReplayPlayerPose
import com.woxloi.serverreplay.replay.model.ReplayProjectedState
import com.woxloi.serverreplay.replay.model.ReplayWorldId
import com.woxloi.serverreplay.replay.model.ReplayWorldIdResult
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** プレイヤー姿勢プランナーと port の server-free 契約を確認する。 */
class ReplayPlayerPlaybackPlannerTest {

    @Test
    fun `参加者の姿勢だけを名前順でプランする`() {
        val alice = uuid("alice")
        val bob = uuid("bob")
        val other = uuid("other")
        val state = projected(
            pose("bob", bob, 2.0),
            pose("alice", alice, 1.0),
            pose("other", other, 3.0),
        )

        val result = ReplayPlayerPlaybackPlanner.plan(state, setOf(alice, bob))

        assertTrue(result is ReplayPlayerPlaybackPlanResult.Success)
        assertEquals(listOf("alice", "bob"), result.poses.map { it.name })
        assertEquals(listOf(1.0, 2.0), result.poses.map { it.x })
        assertEquals(3, state.playerPoses.size)
    }

    @Test
    fun `参加者がいなければ空のプランを返す`() {
        val result = ReplayPlayerPlaybackPlanner.plan(
            projected(pose("alice", uuid("alice"), 0.0)),
            emptySet(),
        )

        assertTrue(result is ReplayPlayerPlaybackPlanResult.Success)
        assertTrue(result.poses.isEmpty())
    }

    @Test
    fun `不正な UUID と数値は拒否する`() {
        val invalidUuid = ReplayPlayerPlaybackPlanner.plan(
            projected(
                ReplayPlayerPose("not-a-uuid", "alice", 0.0, 0.0, 0.0, 0f, 0f),
            ),
            setOf("not-a-uuid"),
        )
        assertFailureContains(invalidUuid, "UUID")

        val nonFinite = ReplayPlayerPlaybackPlanner.plan(
            projected(
                ReplayPlayerPose(uuid("alice"), "alice", Double.NaN, 0.0, 0.0, 0f, 0f),
            ),
            setOf(uuid("alice")),
        )
        assertFailureContains(nonFinite, "数値")
    }

    @Test
    fun `範囲外の座標と視点角度は拒否する`() {
        val alice = uuid("alice")
        val outside = ReplayPlayerPlaybackPlanner.plan(
            projected(
                ReplayPlayerPose(
                    alice,
                    "alice",
                    ReplayPlayerPlaybackPlanner.MAX_COORDINATE + 1,
                    0.0,
                    0.0,
                    0f,
                    0f,
                ),
            ),
            setOf(alice),
        )
        assertFailureContains(outside, "座標")

        val badPitch = ReplayPlayerPlaybackPlanner.plan(
            projected(
                ReplayPlayerPose(
                    alice,
                    "alice",
                    0.0,
                    0.0,
                    0.0,
                    0f,
                    ReplayPlayerPlaybackPlanner.MAX_PITCH + 1,
                ),
            ),
            setOf(alice),
        )
        assertFailureContains(badPitch, "視点")
    }

    @Test
    fun `上限を超える参加者姿勢は拒否する`() {
        val poses = (0..ReplayPlayerPlaybackPlanner.MAX_POSES_PER_FRAME).map { index ->
            pose("player-$index", uuid("player-$index"), index.toDouble())
        }

        val result = ReplayPlayerPlaybackPlanner.plan(
            projected(*poses.toTypedArray()),
            poses.map { it.uuid }.toSet(),
        )

        assertFailureContains(result, "上限")
    }

    @Test
    fun `no-op target はプレイヤーに触れず成功を返す`() {
        val idResult = ReplayWorldId.fromFileName("server.srr")
        assertTrue(idResult is ReplayWorldIdResult.Success)

        assertEquals(
            ReplayPlaybackResult.Success(0),
            NoOpReplayPlaybackTarget.applyPlayers(idResult.id, emptyList()),
        )
    }

    private fun uuid(name: String): String = UUID.nameUUIDFromBytes(name.toByteArray()).toString()

    private fun pose(
        name: String,
        uuid: String,
        x: Double,
    ) = ReplayPlayerPose(uuid, name, x, 0.0, 0.0, 0f, 0f)

    private fun projected(
        vararg poses: ReplayPlayerPose,
    ): ReplayProjectedState = ReplayProjectedState(
        snapshotTimestampNanos = 0L,
        world = "world",
        timeTicks = 0L,
        raining = false,
        thundering = false,
        playerNames = poses.map { it.name }.toSet(),
        playerPoses = poses.associateBy { it.uuid },
        blockChanges = emptyMap(),
        appliedEventCount = 0,
        ignoredEventCount = 0,
    )

    private fun assertFailureContains(
        result: ReplayPlayerPlaybackPlanResult,
        fragment: String,
    ) {
        assertTrue(result is ReplayPlayerPlaybackPlanResult.Failure)
        assertTrue(result.reason.contains(fragment), "理由に '$fragment' がありません: ${result.reason}")
    }
}
