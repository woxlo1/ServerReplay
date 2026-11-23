package com.woxloi.serverreplay.recording

/**
 * イベント取得側から渡された値を、記録セッションへ渡す変換層。
 *
 * Bukkit のオブジェクトは受け取らず、文字列と整数だけを受け取る。
 * これにより、記録内容をサーバーなしで検証できる。
 *
 * 現在の対象は参加・退出・ブロック破壊・ブロック設置のみ。
 * チャット本文はプライバシー保護のため、プレイヤー移動は高頻度のため未対象。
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
        const val TYPE_BLOCK_BREAK = "BLOCK_BREAK"
        const val TYPE_BLOCK_PLACE = "BLOCK_PLACE"

        private const val FIELD_PLAYER = "player"
        private const val FIELD_BLOCK_TYPE = "block_type"
        private const val FIELD_X = "x"
        private const val FIELD_Y = "y"
        private const val FIELD_Z = "z"
    }
}
