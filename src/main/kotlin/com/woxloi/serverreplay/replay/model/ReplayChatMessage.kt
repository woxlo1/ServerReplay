package com.woxloi.serverreplay.replay.model

import com.woxloi.serverreplay.recording.session.EventRecorder

/**
 * 再生するチャット 1 件。Bukkit のオブジェクトも NBT も保持しない。
 *
 * 記録層と同じ上限を使い、表示行に壊れやすい制御文字は受け付けない。
 */
data class ReplayChatMessage(
    val player: String,
    val message: String,
) {
    init {
        require(EventRecorder.isSafeText(player, MAX_PLAYER_LENGTH)) {
            "再生チャットの発言者名が不正です。"
        }
        require(EventRecorder.isSafeText(message, MAX_MESSAGE_LENGTH)) {
            "再生チャットの本文が不正です。"
        }
    }

    companion object {
        const val MAX_MESSAGES_PER_FRAME = 32
        const val MAX_PLAYER_LENGTH = EventRecorder.MAX_NAME_LENGTH
        const val MAX_MESSAGE_LENGTH = EventRecorder.MAX_MESSAGE_LENGTH
    }
}
