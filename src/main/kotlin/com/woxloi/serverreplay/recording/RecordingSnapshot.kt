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

        /**
         * [toFields] で平坦化された追加情報からスナップショットを復元する。
         *
         * 必須キーが不足している場合はスナップショットではないと判断して null を返す。
         * 数値・真偽値・プレイヤー情報が不正な場合は日本語の [IllegalArgumentException] を投げる。
         */
        fun fromFields(world: String?, fields: Map<String, String>): RecordingSnapshot? {
            if (world.isNullOrBlank()) return null

            val timestampText = fields[FIELD_TIMESTAMP] ?: return null
            val timeTicksText = fields[FIELD_TIME_TICKS] ?: return null
            val rainingText = fields[FIELD_RAINING] ?: return null
            val thunderingText = fields[FIELD_THUNDERING] ?: return null
            val playerCountText = fields[FIELD_PLAYER_COUNT] ?: return null

            val timestampNanos = timestampText.toLongOrNull()
                ?: throw IllegalArgumentException("スナップショットの記録時刻が不正です: $timestampText")
            val timeTicks = timeTicksText.toLongOrNull()
                ?: throw IllegalArgumentException("スナップショットのワールド時刻が不正です: $timeTicksText")
            val raining = rainingText.toBooleanStrictOrNull()
                ?: throw IllegalArgumentException("スナップショットの降雨状態が不正です: $rainingText")
            val thundering = thunderingText.toBooleanStrictOrNull()
                ?: throw IllegalArgumentException("スナップショットの雷雨状態が不正です: $thunderingText")
            val playerCount = playerCountText.toIntOrNull()
                ?: throw IllegalArgumentException("スナップショットのプレイヤー数が不正です: $playerCountText")
            require(playerCount >= 0) { "スナップショットのプレイヤー数が不正です: $playerCount" }

            val players = ArrayList<PlayerSnapshot>(playerCount)
            repeat(playerCount) { index ->
                val prefix = "players[$index]."
                fun required(key: String): String = fields[prefix + key]
                    ?: throw IllegalArgumentException("スナップショットのプレイヤー情報が不足しています: $prefix$key")

                val uuid = required(FIELD_PLAYER_UUID)
                val name = required(FIELD_PLAYER_NAME)
                val x = required(FIELD_PLAYER_X).toDoubleOrNull()
                    ?: throw IllegalArgumentException("スナップショットの X 座標が不正です: $prefix$FIELD_PLAYER_X")
                val y = required(FIELD_PLAYER_Y).toDoubleOrNull()
                    ?: throw IllegalArgumentException("スナップショットの Y 座標が不正です: $prefix$FIELD_PLAYER_Y")
                val z = required(FIELD_PLAYER_Z).toDoubleOrNull()
                    ?: throw IllegalArgumentException("スナップショットの Z 座標が不正です: $prefix$FIELD_PLAYER_Z")
                val yaw = required(FIELD_PLAYER_YAW).toFloatOrNull()
                    ?: throw IllegalArgumentException("スナップショットのヨーが不正です: $prefix$FIELD_PLAYER_YAW")
                val pitch = required(FIELD_PLAYER_PITCH).toFloatOrNull()
                    ?: throw IllegalArgumentException("スナップショットのピッチが不正です: $prefix$FIELD_PLAYER_PITCH")
                players.add(PlayerSnapshot(uuid, name, x, y, z, yaw, pitch))
            }

            if (fields.containsKey("players[$playerCount].uuid")) {
                throw IllegalArgumentException("スナップショットのプレイヤー数と実際の内容が一致しません。")
            }
            return RecordingSnapshot(timestampNanos, world, timeTicks, raining, thundering, players)
        }
    }
}
