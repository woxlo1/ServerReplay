package com.woxloi.serverreplay.replay.playback

import com.woxloi.serverreplay.replay.model.ReplayChatMessage
import com.woxloi.serverreplay.replay.model.ReplayWorldId
import com.woxloi.serverreplay.replay.model.ReplayWorldIdResult
import com.woxloi.serverreplay.recording.session.EventRecorder
import com.woxloi.serverreplay.recording.session.RecordingEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** チャット再生プランナーの server-free 契約を確認する。 */
class ReplayChatPlaybackPlannerTest {

    @Test
    fun `対象ワールドのチャットだけを記録順にプランする`() {
        val events = listOf(
            chat(0L, "Alice", "最初"),
            RecordingEvent(1L, 1L, "PLAYER_JOIN", "world", mapOf("player" to "Bob")),
            chat(2L, "Bob", "別ワールド", world = "nether"),
            chat(3L, "Bob", "次"),
        )

        val result = ReplayChatPlaybackPlanner.plan(events, "world")

        assertTrue(result is ReplayChatPlaybackPlanResult.Success)
        assertEquals(
            listOf(
                ReplayChatMessage("Alice", "最初"),
                ReplayChatMessage("Bob", "次"),
            ),
            result.messages,
        )
    }

    @Test
    fun `フィールドが欠落または過剰なら失敗する`() {
        val missing = RecordingEvent(
            4L,
            4L,
            EventRecorder.TYPE_PLAYER_CHAT,
            "world",
            mapOf("player" to "Alice"),
        )
        val missingResult = ReplayChatPlaybackPlanner.plan(listOf(missing), "world")
        assertTrue(missingResult is ReplayChatPlaybackPlanResult.Failure)
        assertTrue(missingResult.reason.contains("4"))

        val extra = RecordingEvent(
            5L,
            5L,
            EventRecorder.TYPE_PLAYER_CHAT,
            "world",
            mapOf("player" to "Alice", "message" to "本文", "extra" to "x"),
        )
        val extraResult = ReplayChatPlaybackPlanner.plan(listOf(extra), "world")
        assertTrue(extraResult is ReplayChatPlaybackPlanResult.Failure)
        assertTrue(extraResult.reason.contains("必須フィールド"))
    }

    @Test
    fun `空文字と制御文字と過長本文は失敗する`() {
        listOf("   ", "改行\n混入", "a".repeat(ReplayChatMessage.MAX_MESSAGE_LENGTH + 1))
            .forEachIndexed { index, message ->
                val result = ReplayChatPlaybackPlanner.plan(
                    listOf(chat(index.toLong(), "Alice", message)),
                    "world",
                )
                assertTrue(result is ReplayChatPlaybackPlanResult.Failure)
                assertTrue(result.reason.contains("不正"))
            }
    }

    @Test
    fun `1 フレームの上限を超えると失敗する`() {
        val events = (0..ReplayChatPlaybackPlanner.MAX_MESSAGES_PER_FRAME).map { index ->
            chat(index.toLong(), "Alice", "$index")
        }

        val result = ReplayChatPlaybackPlanner.plan(events, "world")

        assertTrue(result is ReplayChatPlaybackPlanResult.Failure)
        assertTrue(result.reason.contains("上限"))
    }

    @Test
    fun `no-op target はワールドへ触れず成功を返す`() {
        val worldResult = ReplayWorldId.fromFileName("chat.srr")
        assertTrue(worldResult is ReplayWorldIdResult.Success)
        val result = NoOpReplayPlaybackTarget.applyChat(
            worldResult.id,
            listOf(ReplayChatMessage("Alice", "本文")),
        )

        assertTrue(result is ReplayPlaybackResult.Success)
        assertEquals(0, result.appliedCount)
    }

    private fun chat(
        sequence: Long,
        player: String,
        message: String,
        world: String = "world",
    ) = RecordingEvent(
        sequence = sequence,
        timestampNanos = sequence,
        type = EventRecorder.TYPE_PLAYER_CHAT,
        world = world,
        fields = mapOf("player" to player, "message" to message),
    )
}
