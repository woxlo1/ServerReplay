package com.woxloi.serverreplay.replay.playback

import com.woxloi.serverreplay.replay.model.ReplayBlockPosition
import com.woxloi.serverreplay.replay.model.ReplayProjectedState
import com.woxloi.serverreplay.replay.model.ReplaySignState
import com.woxloi.serverreplay.replay.model.ReplayWorldId
import com.woxloi.serverreplay.replay.model.ReplayWorldIdResult
import com.woxloi.serverreplay.recording.snapshot.SignSnapshot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** 看板再生プランナーの server-free 契約を確認する。 */
class ReplaySignPlaybackPlannerTest {

    @Test
    fun `空の看板状態なら空のプランを返す`() {
        val result = ReplaySignPlaybackPlanner.plan(state(emptyList()))

        assertTrue(result is ReplaySignPlaybackPlanResult.Success)
        assertTrue(result.signs.isEmpty())
    }

    @Test
    fun `検証済み看板を記録順にプランする`() {
        val first = sign(1, "OAK_SIGN", listOf("first"))
        val second = sign(2, "SPRUCE_SIGN", listOf("second", "third"))
        val result = ReplaySignPlaybackPlanner.plan(state(listOf(first, second)))

        assertTrue(result is ReplaySignPlaybackPlanResult.Success)
        assertEquals(listOf(first, second), result.signs)
    }

    @Test
    fun `重複座標は拒否する`() {
        val duplicate = sign(1, "OAK_SIGN", listOf("hello"))

        val result = ReplaySignPlaybackPlanner.plan(state(listOf(duplicate, duplicate)))

        assertTrue(result is ReplaySignPlaybackPlanResult.Failure)
        assertTrue(result.reason.contains("座標"))
    }

    @Test
    fun `範囲外の座標と不正な種別は構築できない`() {
        val outside = assertFailsWith<IllegalArgumentException> {
            sign(1, "OAK_SIGN", listOf("hello")).copy(
                position = ReplayBlockPosition(0, ReplayBlockPlaybackPlanner.MAX_BLOCK_Y + 1, 0),
            )
        }
        val wrongType = assertFailsWith<IllegalArgumentException> {
            sign(1, "oak_sign", listOf("hello"))
        }

        assertTrue(outside.message!!.contains("座標"))
        assertTrue(wrongType.message!!.contains("種別"))
    }

    @Test
    fun `不正な行は構築できない`() {
        val control = assertFailsWith<IllegalArgumentException> {
            sign(1, "OAK_SIGN", listOf("bad\nline"))
        }
        val tooLong = assertFailsWith<IllegalArgumentException> {
            sign(1, "OAK_SIGN", listOf("x".repeat(SignSnapshot.MAX_LINE_LENGTH + 1)))
        }

        assertTrue(control.message!!.contains("行目"))
        assertTrue(tooLong.message!!.contains("行目"))
    }

    @Test
    fun `上限を超える看板状態は構築できない`() {
        val signs = (0 until SignSnapshot.MAX_PER_SNAPSHOT + 1).map { index ->
            sign(index, "OAK_SIGN", listOf("hello"))
        }

        val error = assertFailsWith<IllegalArgumentException> { state(signs) }

        assertTrue(error.message!!.contains("上限"))
    }

    @Test
    fun `no-op target は看板へ触れず成功を返す`() {
        val worldResult = ReplayWorldId.fromFileName("sign.srr")
        assertTrue(worldResult is ReplayWorldIdResult.Success)

        val result = NoOpReplayPlaybackTarget.applySigns(
            worldResult.id,
            listOf(sign(1, "OAK_SIGN", listOf("hello"))),
        )

        assertTrue(result is ReplayPlaybackResult.Success)
        assertEquals(0, result.appliedCount)
    }

    private fun state(
        signs: List<ReplaySignState>,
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
        initialSigns = signs,
    )

    private fun sign(
        x: Int,
        type: String,
        lines: List<String>,
    ) = ReplaySignState(
        position = ReplayBlockPosition(x, 63, 0),
        type = type,
        lines = lines,
    )
}
