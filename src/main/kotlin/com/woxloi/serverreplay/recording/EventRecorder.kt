package com.woxloi.serverreplay.recording

/**
 * イベント取得側から渡された値を、記録セッションへ渡す変換層。
 *
 * Bukkit のオブジェクトは受け取らず、文字列と整数だけを受け取る。
 * これにより、記録内容をサーバーなしで検証できる。
 *
 * 現在の対象は参加・退出・ブロック破壊・ブロック設置と、opt-in のチャット本文である。
 * プレイヤー移動は高頻度のため未対象。
 */
class EventRecorder(private val session: RecordingSession) {

    fun playerJoin(playerName: String, world: String?) {
        session.record(
            type = TYPE_PLAYER_JOIN,
            world = world,
            fields = mapOf(FIELD_PLAYER to playerName),
        )
    }

    fun playerQuit(playerName: String, world: String?) {
        session.record(
            type = TYPE_PLAYER_QUIT,
            world = world,
            fields = mapOf(FIELD_PLAYER to playerName),
        )
    }

    /** チャット本文を記録する。空、制御文字、上限超過はすべて拒否する。 */
    fun playerChat(playerName: String, world: String?, message: String) {
        require(isSafeText(playerName, MAX_NAME_LENGTH)) {
            "チャット発言者名が不正です: $playerName"
        }
        require(world == null || isSafeText(world, MAX_WORLD_LENGTH)) {
            "チャットのワールド名が不正です: $world"
        }
        require(isSafeText(message, MAX_MESSAGE_LENGTH)) {
            "チャット本文が空、制御文字を含む、または上限を超えています。"
        }
        session.record(
            type = TYPE_PLAYER_CHAT,
            world = world,
            fields = mapOf(FIELD_PLAYER to playerName, FIELD_MESSAGE to message),
        )
    }

    fun blockBreak(playerName: String, world: String?, blockType: String, x: Int, y: Int, z: Int) {
        session.record(
            type = TYPE_BLOCK_BREAK,
            world = world,
            fields = blockFields(playerName, blockType, x, y, z),
        )
    }

    fun blockPlace(playerName: String, world: String?, blockType: String, x: Int, y: Int, z: Int) {
        session.record(
            type = TYPE_BLOCK_PLACE,
            world = world,
            fields = blockFields(playerName, blockType, x, y, z),
        )
    }

    private fun blockFields(playerName: String, blockType: String, x: Int, y: Int, z: Int) = mapOf(
        FIELD_PLAYER to playerName,
        FIELD_BLOCK_TYPE to blockType,
        FIELD_X to x.toString(),
        FIELD_Y to y.toString(),
        FIELD_Z to z.toString(),
    )

    companion object {
        const val TYPE_PLAYER_JOIN = "PLAYER_JOIN"
        const val TYPE_PLAYER_QUIT = "PLAYER_QUIT"
        const val TYPE_PLAYER_CHAT = "PLAYER_CHAT"
        const val TYPE_BLOCK_BREAK = "BLOCK_BREAK"
        const val TYPE_BLOCK_PLACE = "BLOCK_PLACE"

        const val FIELD_PLAYER = "player"
        const val FIELD_MESSAGE = "message"
        const val FIELD_BLOCK_TYPE = "block_type"
        const val FIELD_X = "x"
        const val FIELD_Y = "y"
        const val FIELD_Z = "z"

        const val MAX_NAME_LENGTH = 64
        const val MAX_WORLD_LENGTH = 64
        const val MAX_MESSAGE_LENGTH = 256

        /** 表示が壊れる制御文字と空文字を拒否する。前後の空白も保存しない。 */
        fun isSafeText(value: String, maxLength: Int): Boolean =
            value.isNotBlank() &&
                value.length <= maxLength &&
                !value.any { Character.isISOControl(it) }
    }
}
