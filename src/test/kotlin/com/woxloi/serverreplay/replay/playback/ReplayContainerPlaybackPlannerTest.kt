package com.woxloi.serverreplay.replay.playback

import com.woxloi.serverreplay.replay.model.ReplayBlockPosition
import com.woxloi.serverreplay.replay.model.ReplayContainerItem
import com.woxloi.serverreplay.replay.model.ReplayContainerState
import com.woxloi.serverreplay.replay.model.ReplayProjectedState
import com.woxloi.serverreplay.replay.model.ReplayWorldId
import com.woxloi.serverreplay.replay.model.ReplayWorldIdResult
import com.woxloi.serverreplay.recording.snapshot.ContainerSnapshot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** コンテナ再生プランナーの server-free 契約を確認する。 */
class ReplayContainerPlaybackPlannerTest {

    @Test
    fun `空のコンテナ状態なら空のプランを返す`() {
        val result = ReplayContainerPlaybackPlanner.plan(state(emptyList()))

        assertTrue(result is ReplayContainerPlaybackPlanResult.Success)
        assertTrue(result.containers.isEmpty())
    }

    @Test
    fun `検証済みコンテナを記録順にプランする`() {
        val first = container(1, "CHEST", "DIRT")
        val second = container(2, "BARREL", "STONE")
        val result = ReplayContainerPlaybackPlanner.plan(state(listOf(first, second)))

        assertTrue(result is ReplayContainerPlaybackPlanResult.Success)
        assertEquals(listOf(first, second), result.containers)
    }

    @Test
    fun `重複座標は拒否する`() {
        val duplicate = container(1, "CHEST", "DIRT")

        val result = ReplayContainerPlaybackPlanner.plan(state(listOf(duplicate, duplicate)))

        assertTrue(result is ReplayContainerPlaybackPlanResult.Failure)
        assertTrue(result.reason.contains("座標"))
    }

    @Test
    fun `上限を超えるコンテナ状態は構築できない`() {
        val containers = (0 until ContainerSnapshot.MAX_PER_SNAPSHOT + 1).map { index ->
            container(index, "CHEST", "DIRT")
        }

        val error = assertFailsWith<IllegalArgumentException> { state(containers) }

        assertTrue(error.message!!.contains("上限"))
    }

    @Test
    fun `no-op target はコンテナへ触れず成功を返す`() {
        val worldResult = ReplayWorldId.fromFileName("container.srr")
        assertTrue(worldResult is ReplayWorldIdResult.Success)

        val result = NoOpReplayPlaybackTarget.applyContainers(
            worldResult.id,
            listOf(container(1, "CHEST", "DIRT")),
        )

        assertTrue(result is ReplayPlaybackResult.Success)
        assertEquals(0, result.appliedCount)
    }

    private fun state(
        containers: List<ReplayContainerState>,
    ) = ReplayProjectedState(
        snapshotTimestampNanos = 100L,
        world = "world",
        timeTicks = 0L,
        raining = false,
        thundering = false,
        playerNames = emptySet(),
        blockChanges = emptyMap(),
        appliedEventCount = 0,
        ignoredEventCount = 0,
        initialContainers = containers,
    )

    private fun container(
        x: Int,
        type: String,
        material: String,
    ) = ReplayContainerState(
        position = ReplayBlockPosition(x, 63, 0),
        type = type,
        items = listOf(ReplayContainerItem(0, material, 1)),
    )
}
