package com.woxloi.serverreplay.recording

/**
 * ある時点のワールド状態とプレイヤー姿勢をまとめた不変データ。
 *
 * Bukkit に依存しないため、変換結果をサーバーなしで検証できる。
 */
data class RecordingSnapshot(
    val timestampNanos: Long,
    val world: String,
    val timeTicks: Long,
    val raining: Boolean,
    val thundering: Boolean,
    val players: List<PlayerSnapshot>,
) {
    init {
        require(world.isNotBlank()) { "ワールド名は空にできません。" }
    }

    /** 既存の [RecordingEvent.fields] へ格納できる平坦なマップへ変換する。 */
    fun toFields(): Map<String, String> {
        val fields = linkedMapOf(
            FIELD_TIMESTAMP to timestampNanos.toString(),
            FIELD_TIME_TICKS to timeTicks.toString(),
            FIELD_RAINING to raining.toString(),
            FIELD_THUNDERING to thundering.toString(),
            FIELD_PLAYER_COUNT to players.size.toString(),
        )
        players.forEachIndexed { index, player ->
            val prefix = "players[$index]."
            fields[prefix + FIELD_PLAYER_UUID] = player.uuid
            fields[prefix + FIELD_PLAYER_NAME] = player.name
            fields[prefix + FIELD_PLAYER_X] = player.x.toString()
            fields[prefix + FIELD_PLAYER_Y] = player.y.toString()
            fields[prefix + FIELD_PLAYER_Z] = player.z.toString()
            fields[prefix + FIELD_PLAYER_YAW] = player.yaw.toString()
            fields[prefix + FIELD_PLAYER_PITCH] = player.pitch.toString()
        }
        return fields
    }

    companion object {
        private const val FIELD_TIMESTAMP = "timestamp_nanos"
        private const val FIELD_TIME_TICKS = "time_ticks"
        private const val FIELD_RAINING = "raining"
        private const val FIELD_THUNDERING = "thundering"
        private const val FIELD_PLAYER_COUNT = "player_count"

        private const val FIELD_PLAYER_UUID = "uuid"
        private const val FIELD_PLAYER_NAME = "name"
        private const val FIELD_PLAYER_X = "x"
        private const val FIELD_PLAYER_Y = "y"
        private const val FIELD_PLAYER_Z = "z"
        private const val FIELD_PLAYER_YAW = "yaw"
        private const val FIELD_PLAYER_PITCH = "pitch"
    }
}
