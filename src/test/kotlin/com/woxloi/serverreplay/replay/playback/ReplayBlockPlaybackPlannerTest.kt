package com.woxloi.serverreplay.replay.playback

import com.woxloi.serverreplay.replay.model.ReplayBlockChange
import com.woxloi.serverreplay.replay.model.ReplayBlockPosition
import com.woxloi.serverreplay.replay.model.ReplayProjectedState
import com.woxloi.serverreplay.replay.model.ReplayWorldId
import com.woxloi.serverreplay.replay.model.ReplayWorldIdResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** ブロック再生プランナーと no-op target の server-free 契約を確認する。 */
class ReplayBlockPlaybackPlannerTest {

    @Test
    fun `配置と破壊を決定的な順序でプランする`() {
        val input = linkedMapOf(
            ReplayBlockPosition(4, 5, 6) to "DIRT",
            ReplayBlockPosition(2, 1, 0) to null,
            ReplayBlockPosition(1, 1, 0) to "STONE",
        )
        val state = projected(input)

        val result = ReplayBlockPlaybackPlanner.plan(state)

        assertTrue(result is ReplayBlockPlaybackPlanResult.Success)
        assertEquals(
            listOf(
                ReplayBlockChange(ReplayBlockPosition(1, 1, 0), "STONE"),
                ReplayBlockChange(ReplayBlockPosition(2, 1, 0), null),
                ReplayBlockChange(ReplayBlockPosition(4, 5, 6), "DIRT"),
            ),
            result.changes,
        )
        // プランナーは入力状態を変更しない。
        assertEquals(input, state.blockChanges)
    }

    @Test
    fun `初期地形を先に置き同じ座標のイベント変更で上書きする`() {
        val terrain = linkedMapOf(
            ReplayBlockPosition(4, 5, 6) to "DIRT",
            ReplayBlockPosition(1, 1, 0) to "STONE",
        )
        val changes = linkedMapOf(
            ReplayBlockPosition(1, 1, 0) to "GRASS_BLOCK",
            ReplayBlockPosition(2, 1, 0) to null,
        )
        val state = projected(changes, terrain)

        val result = ReplayBlockPlaybackPlanner.plan(state)

        assertTrue(result is ReplayBlockPlaybackPlanResult.Success)
        assertEquals(
            listOf(
                ReplayBlockChange(ReplayBlockPosition(1, 1, 0), "GRASS_BLOCK"),
                ReplayBlockChange(ReplayBlockPosition(2, 1, 0), null),
                ReplayBlockChange(ReplayBlockPosition(4, 5, 6), "DIRT"),
            ),
            result.changes,
        )
        assertEquals(terrain, state.initialTerrain)
        assertEquals(changes, state.blockChanges)
    }

    @Test
    fun `変更がない場合は空のプランを返す`() {
        val result = ReplayBlockPlaybackPlanner.plan(projected(emptyMap()))

        assertTrue(result is ReplayBlockPlaybackPlanResult.Success)
        assertTrue(result.changes.isEmpty())
    }

    @Test
    fun `変更数が上限を超える場合は失敗する`() {
        val changes = (0 until ReplayBlockPlaybackPlanner.MAX_CHANGES_PER_FRAME + 1)
            .associate { ReplayBlockPosition(it, 0, 0) to "STONE" }

        val result = ReplayBlockPlaybackPlanner.plan(projected(changes))

        assertFailureContains(result, "上限")
    }

    @Test
    fun `初期地形とイベント変更の合計が上限を超える場合は失敗する`() {
        val terrain = (0 until 64).associate {
            ReplayBlockPosition(10_000 + it, 0, 0) to "STONE"
        }
        val changes = (0 until ReplayBlockPlaybackPlanner.MAX_CHANGES_PER_FRAME + 1).associate {
            ReplayBlockPosition(it, 0, 0) to "DIRT"
        }

        val result = ReplayBlockPlaybackPlanner.plan(projected(changes, terrain))

        assertFailureContains(result, "上限")
    }

    @Test
    fun `初期地形の種別と座標が不正なら失敗する`() {
        val blank = ReplayBlockPlaybackPlanner.plan(
            projected(emptyMap(), mapOf(ReplayBlockPosition(0, 0, 0) to "   ")),
        )
        assertFailureContains(blank, "空")

        val invalidPosition = ReplayBlockPlaybackPlanner.plan(
            projected(
                emptyMap(),
                mapOf(
                    ReplayBlockPosition(
                        0,
                        ReplayBlockPlaybackPlanner.MAX_BLOCK_Y + 1,
                        0,
                    ) to "STONE",
                ),
            ),
        )
        assertFailureContains(invalidPosition, "座標")
    }

    @Test
    fun `座標が範囲外の場合は失敗する`() {
        val invalidPositions = listOf(
            ReplayBlockPosition(ReplayBlockPlaybackPlanner.MAX_COORDINATE + 1, 0, 0),
            ReplayBlockPosition(0, 0, ReplayBlockPlaybackPlanner.MIN_COORDINATE - 1),
            ReplayBlockPosition(0, ReplayBlockPlaybackPlanner.MAX_BLOCK_Y + 1, 0),
            ReplayBlockPosition(0, ReplayBlockPlaybackPlanner.MIN_BLOCK_Y - 1, 0),
        )

        for (position in invalidPositions) {
            val result = ReplayBlockPlaybackPlanner.plan(projected(mapOf(position to "STONE")))
            assertFailureContains(result, "座標")
        }
    }

    @Test
    fun `ブロック種別が空または過長の場合は失敗する`() {
        val blank = ReplayBlockPlaybackPlanner.plan(
            projected(mapOf(ReplayBlockPosition(0, 0, 0) to "   ")),
        )
        assertFailureContains(blank, "空")

        val tooLong = ReplayBlockPlaybackPlanner.plan(
            projected(
                mapOf(
                    ReplayBlockPosition(0, 0, 0) to
                        "X".repeat(ReplayBlockPlaybackPlanner.MAX_BLOCK_TYPE_LENGTH + 1),
                ),
            ),
        )
        assertFailureContains(tooLong, "上限")
    }

    @Test
    fun `no-op target はワールドに触れず成功を返す`() {
        val idResult = ReplayWorldId.fromFileName("server.srr")
        assertTrue(idResult is ReplayWorldIdResult.Success)
        val changes = listOf(ReplayBlockChange(ReplayBlockPosition(0, 0, 0), null))

        assertEquals(
            ReplayPlaybackResult.Success(0),
            NoOpReplayPlaybackTarget.apply(idResult.id, changes),
        )
        assertEquals(
            ReplayPlaybackResult.Success(0),
            NoOpReplayPlaybackTarget.reset(idResult.id),
        )
        assertEquals(0, ReplayPlaybackResult.Failure("失敗").appliedCount)
    }

    private fun projected(
        changes: Map<ReplayBlockPosition, String?>,
        initialTerrain: Map<ReplayBlockPosition, String> = emptyMap(),
    ): ReplayProjectedState = ReplayProjectedState(
        snapshotTimestampNanos = 0L,
        world = "world",
        timeTicks = 0L,
        raining = false,
        thundering = false,
        playerNames = emptySet(),
        blockChanges = changes,
        appliedEventCount = changes.size,
        ignoredEventCount = 0,
        initialTerrain = initialTerrain,
    )

    private fun assertFailureContains(
        result: ReplayBlockPlaybackPlanResult,
        fragment: String,
    ) {
        assertTrue(result is ReplayBlockPlaybackPlanResult.Failure)
        assertTrue(result.reason.contains(fragment), "理由に '$fragment' がありません: ${result.reason}")
    }
}
