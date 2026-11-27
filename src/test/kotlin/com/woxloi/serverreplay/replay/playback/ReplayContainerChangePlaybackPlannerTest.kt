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

/** コンテナ変更再生プランナーの server-free 契約を確認する。 */
class ReplayContainerChangePlaybackPlannerTest {

    @Test
    fun `空のコンテナ変更なら空のプランを返す`() {
        val result = ReplayContainerChangePlaybackPlanner.plan(state(emptyList()))

        assertTrue(result is ReplayContainerChangePlaybackPlanResult.Success)
        assertTrue(result.changes.isEmpty())
    }

    @Test
    fun `検証済みコンテナ変更を記録順にプランする`() {
        val first = change(1, "CHEST", "DIRT")
        val second = change(2, "BARREL", "STONE")
        val result = ReplayContainerChangePlaybackPlanner.plan(state(listOf(first, second)))

        assertTrue(result is ReplayContainerChangePlaybackPlanResult.Success)
        assertEquals(listOf(first, second), result.changes)
    }

    @Test
    fun `重複座標は拒否する`() {
        val duplicate = change(1, "CHEST", "DIRT")

        val result = ReplayContainerChangePlaybackPlanner.plan(state(listOf(duplicate, duplicate)))

        assertTrue(result is ReplayContainerChangePlaybackPlanResult.Failure)
        assertTrue(result.reason.contains("座標"))
    }

    @Test
    fun `不正な座標と種別は構築できない`() {
        val outside = assertFailsWith<IllegalArgumentException> {
            change(1, "CHEST", "DIRT").copy(
                position = ReplayBlockPosition(
                    ReplayBlockPlaybackPlanner.MAX_COORDINATE + 1,
                    63,
                    0,
                ),
            )
        }
        val wrongType = assertFailsWith<IllegalArgumentException> {
            change(1, "chest", "DIRT")
        }

        assertTrue(outside.message!!.contains("座標"))
        assertTrue(wrongType.message!!.contains("種別"))
    }

    @Test
    fun `上限を超えるコンテナ変更は構築できない`() {
        val changes = (0 until ContainerSnapshot.MAX_PER_SNAPSHOT + 1).map { index ->
            change(index, "CHEST", "DIRT")
        }

        val error = assertFailsWith<IllegalArgumentException> { state(changes) }

        assertTrue(error.message!!.contains("上限"))
    }

    @Test
    fun `no-op target はコンテナ変更へ触れず成功を返す`() {
        val worldResult = ReplayWorldId.fromFileName("container-change.srr")
        assertTrue(worldResult is ReplayWorldIdResult.Success)

        val result = NoOpReplayPlaybackTarget.applyContainerChanges(
            worldResult.id,
            listOf(change(1, "CHEST", "DIRT")),
        )

        assertTrue(result is ReplayPlaybackResult.Success)
        assertEquals(0, result.appliedCount)
    }

    private fun state(
        changes: List<ReplayContainerState>,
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
        containerChanges = changes,
    )

    private fun change(
        x: Int,
        type: String,
        material: String,
    ) = ReplayContainerState(
        position = ReplayBlockPosition(x, 63, 0),
        type = type,
        items = listOf(ReplayContainerItem(0, material, 1)),
    )
}
