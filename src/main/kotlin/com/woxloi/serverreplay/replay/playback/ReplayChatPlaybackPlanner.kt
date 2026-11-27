package com.woxloi.serverreplay.replay.playback

import com.woxloi.serverreplay.replay.model.ReplayChatMessage
import com.woxloi.serverreplay.core.message.ConsoleMessages
import com.woxloi.serverreplay.recording.session.EventRecorder
import com.woxloi.serverreplay.recording.session.RecordingEvent

/** チャット再生計画の結果。1 件でも不正なら Failure になり、1 件も表示しない。 */
sealed class ReplayChatPlaybackPlanResult {
    data class Success(val messages: List<ReplayChatMessage>) : ReplayChatPlaybackPlanResult()
    data class Failure(val reason: String) : ReplayChatPlaybackPlanResult()
}

/**
 * フレームのイベントから、専用ワールドへ表示するチャットだけを抽出して検証する server-free 処理。
 *
 * 対象ワールド以外のチャットは無視する。対象ワールドのチャットは、欠落フィールド、
 * 余分なフィールド、制御文字、空文字、上限超過をすべて拒否する。
 */
object ReplayChatPlaybackPlanner {

    const val MAX_MESSAGES_PER_FRAME = ReplayChatMessage.MAX_MESSAGES_PER_FRAME

    fun plan(events: List<RecordingEvent>, world: String): ReplayChatPlaybackPlanResult {
        val messages = ArrayList<ReplayChatMessage>()
        for (event in events) {
            if (event.type != EventRecorder.TYPE_PLAYER_CHAT || event.world != world) continue

            if (event.fields.size != 2 ||
                !event.fields.containsKey(EventRecorder.FIELD_PLAYER) ||
                !event.fields.containsKey(EventRecorder.FIELD_MESSAGE)
            ) {
                return ReplayChatPlaybackPlanResult.Failure(
                    ConsoleMessages.replayChatInvalid(event.sequence, "必須フィールドが不正です。"),
                )
            }
            val player = event.fields.getValue(EventRecorder.FIELD_PLAYER)
            val message = event.fields.getValue(EventRecorder.FIELD_MESSAGE)
            val validated = try {
                ReplayChatMessage(player, message)
            } catch (e: IllegalArgumentException) {
                return ReplayChatPlaybackPlanResult.Failure(
                    ConsoleMessages.replayChatInvalid(
                        event.sequence,
                        e.message ?: "チャット本文が不正です。",
                    ),
                )
            }
            messages += validated
        }

        if (messages.size > MAX_MESSAGES_PER_FRAME) {
            return ReplayChatPlaybackPlanResult.Failure(
                ConsoleMessages.replayChatTooMany(messages.size, MAX_MESSAGES_PER_FRAME),
            )
        }
        return ReplayChatPlaybackPlanResult.Success(messages.toList())
    }
}
