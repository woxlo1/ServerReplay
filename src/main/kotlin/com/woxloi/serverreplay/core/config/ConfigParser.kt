package com.woxloi.serverreplay.core.config

/**
 * 設定マップを型付き設定へ変換する。
 *
 * Bukkit に依存しないため、単体テストで値の検証と失敗理由を確認できる。
 * 値が未指定の場合は安全側のデフォルトを使用し、型が不正な場合は読み込みを失敗させる。
 */
object ConfigParser {
    private const val DEBUG_KEY = "general.debug"
    private const val RECORDING_ENABLED_KEY = "recording.enabled"
    private const val RECORDING_BUFFER_CAPACITY_KEY = "recording.buffer-capacity"
    private const val SNAPSHOT_INTERVAL_KEY = "recording.snapshot-interval-ticks"
    private const val STORAGE_ENABLED_KEY = "recording.storage-enabled"
    private const val CHAT_RECORDING_ENABLED_KEY = "recording.chat-enabled"
    private const val MOVEMENT_RECORDING_ENABLED_KEY = "recording.movement-enabled"
    private const val MOVEMENT_INTERVAL_TICKS_KEY = "recording.movement-interval-ticks"
    private const val TERRAIN_RECORDING_ENABLED_KEY = "recording.terrain-enabled"
    private const val TERRAIN_RADIUS_KEY = "recording.terrain-radius"
    private const val ENTITY_MOVEMENT_ENABLED_KEY = "recording.entity-movement-enabled"
    private const val ENTITY_MOVEMENT_INTERVAL_TICKS_KEY = "recording.entity-movement-interval-ticks"
    private const val REPLAY_ENABLED_KEY = "replay.enabled"
    private const val REPLAY_TICK_INTERVAL_KEY = "replay.tick-interval-ticks"
    private const val REPLAY_DEFAULT_FILE_KEY = "replay.default-file"
    private const val REPLAY_MAX_FILE_SIZE_KEY = "replay.max-file-size-mib"
    private const val REPLAY_WORLD_ENABLED_KEY = "replay.world.enabled"

    private const val DEFAULT_DEBUG = false
    private const val DEFAULT_RECORDING_ENABLED = false
    private const val DEFAULT_RECORDING_BUFFER_CAPACITY = 8192
    private const val DEFAULT_SNAPSHOT_INTERVAL_TICKS = 100
    private const val DEFAULT_STORAGE_ENABLED = false
    private const val DEFAULT_CHAT_RECORDING_ENABLED = false
    private const val DEFAULT_MOVEMENT_RECORDING_ENABLED = false
    private const val DEFAULT_MOVEMENT_INTERVAL_TICKS = 5
    private const val DEFAULT_TERRAIN_RECORDING_ENABLED = true
    private const val MOVEMENT_INTERVAL_MIN = 1
    private const val MOVEMENT_INTERVAL_MAX = 20
    private const val DEFAULT_ENTITY_MOVEMENT_ENABLED = false
    private const val DEFAULT_ENTITY_MOVEMENT_INTERVAL_TICKS = 10
    private const val ENTITY_MOVEMENT_INTERVAL_MAX = 20
    private const val DEFAULT_REPLAY_ENABLED = false
    private const val DEFAULT_REPLAY_TICK_INTERVAL_TICKS = 1
    private const val DEFAULT_REPLAY_MAX_FILE_SIZE_MIB = 64
    private const val DEFAULT_REPLAY_WORLD_ENABLED = false
    private const val REPLAY_TICK_INTERVAL_MIN = 1
    private const val REPLAY_TICK_INTERVAL_MAX = 20
    private const val REPLAY_FILE_NAME_FORMAT = "[A-Za-z0-9_-]+\\.srr"

    private val replayFileNamePattern = Regex("^" + REPLAY_FILE_NAME_FORMAT + "$")

    fun parse(values: Map<String, Any?>): ConfigLoadResult {
        val debug = booleanValue(values, DEBUG_KEY, DEFAULT_DEBUG)
            ?: return ConfigLoadResult.Failure("$DEBUG_KEY は true または false で指定してください。")

        val recordingEnabled = booleanValue(values, RECORDING_ENABLED_KEY, DEFAULT_RECORDING_ENABLED)
            ?: return ConfigLoadResult.Failure("$RECORDING_ENABLED_KEY は true または false で指定してください。")

        val capacity = intValue(values, RECORDING_BUFFER_CAPACITY_KEY, DEFAULT_RECORDING_BUFFER_CAPACITY)
            ?: return ConfigLoadResult.Failure("$RECORDING_BUFFER_CAPACITY_KEY は 1 以上の整数で指定してください。")

        val snapshotInterval = intValue(values, SNAPSHOT_INTERVAL_KEY, DEFAULT_SNAPSHOT_INTERVAL_TICKS)
            ?: return ConfigLoadResult.Failure("$SNAPSHOT_INTERVAL_KEY は 1 以上の整数で指定してください。")

        val storageEnabled = booleanValue(values, STORAGE_ENABLED_KEY, DEFAULT_STORAGE_ENABLED)
            ?: return ConfigLoadResult.Failure("$STORAGE_ENABLED_KEY は true または false で指定してください。")

        val chatRecordingEnabled = booleanValue(
            values,
            CHAT_RECORDING_ENABLED_KEY,
            DEFAULT_CHAT_RECORDING_ENABLED,
        ) ?: return ConfigLoadResult.Failure(
            "$CHAT_RECORDING_ENABLED_KEY は true または false で指定してください。",
        )

        val movementRecordingEnabled = booleanValue(
            values,
            MOVEMENT_RECORDING_ENABLED_KEY,
            DEFAULT_MOVEMENT_RECORDING_ENABLED,
        ) ?: return ConfigLoadResult.Failure(
            "$MOVEMENT_RECORDING_ENABLED_KEY は true または false で指定してください。",
        )

        val movementIntervalTicks = intInRangeValue(
            values,
            MOVEMENT_INTERVAL_TICKS_KEY,
            DEFAULT_MOVEMENT_INTERVAL_TICKS,
            MOVEMENT_INTERVAL_MIN,
            MOVEMENT_INTERVAL_MAX,
        ) ?: return ConfigLoadResult.Failure(
            "$MOVEMENT_INTERVAL_TICKS_KEY は $MOVEMENT_INTERVAL_MIN 〜 $MOVEMENT_INTERVAL_MAX の整数で指定してください。",
        )

        val terrainRecordingEnabled = booleanValue(
            values,
            TERRAIN_RECORDING_ENABLED_KEY,
            DEFAULT_TERRAIN_RECORDING_ENABLED,
        ) ?: return ConfigLoadResult.Failure(
            "$TERRAIN_RECORDING_ENABLED_KEY は true または false で指定してください。",
        )

        val terrainRadius = intInRangeValue(
            values,
            TERRAIN_RADIUS_KEY,
            ServerReplayConfig.TERRAIN_RADIUS_DEFAULT,
            ServerReplayConfig.TERRAIN_RADIUS_MIN,
            ServerReplayConfig.TERRAIN_RADIUS_MAX,
        ) ?: return ConfigLoadResult.Failure(
            "$TERRAIN_RADIUS_KEY は ${ServerReplayConfig.TERRAIN_RADIUS_MIN} 〜 " +
                "${ServerReplayConfig.TERRAIN_RADIUS_MAX} の整数で指定してください。",
        )

        val entityMovementEnabled = booleanValue(
            values,
            ENTITY_MOVEMENT_ENABLED_KEY,
            DEFAULT_ENTITY_MOVEMENT_ENABLED,
        ) ?: return ConfigLoadResult.Failure(
            "$ENTITY_MOVEMENT_ENABLED_KEY は true または false で指定してください。",
        )

        val entityMovementIntervalTicks = intInRangeValue(
            values,
            ENTITY_MOVEMENT_INTERVAL_TICKS_KEY,
            DEFAULT_ENTITY_MOVEMENT_INTERVAL_TICKS,
            MOVEMENT_INTERVAL_MIN,
            ENTITY_MOVEMENT_INTERVAL_MAX,
        ) ?: return ConfigLoadResult.Failure(
            "$ENTITY_MOVEMENT_INTERVAL_TICKS_KEY は $MOVEMENT_INTERVAL_MIN 〜 $ENTITY_MOVEMENT_INTERVAL_MAX の整数で指定してください。",
        )

        val replayEnabled = booleanValue(values, REPLAY_ENABLED_KEY, DEFAULT_REPLAY_ENABLED)
            ?: return ConfigLoadResult.Failure("$REPLAY_ENABLED_KEY は true または false で指定してください。")

        val replayTickInterval = intInRangeValue(
            values,
            REPLAY_TICK_INTERVAL_KEY,
            DEFAULT_REPLAY_TICK_INTERVAL_TICKS,
            REPLAY_TICK_INTERVAL_MIN,
            REPLAY_TICK_INTERVAL_MAX,
        ) ?: return ConfigLoadResult.Failure(
            "$REPLAY_TICK_INTERVAL_KEY は $REPLAY_TICK_INTERVAL_MIN 〜 $REPLAY_TICK_INTERVAL_MAX の整数で指定してください。",
        )

        val rawDefaultFile = values[REPLAY_DEFAULT_FILE_KEY]
        if (rawDefaultFile != null &&
            (rawDefaultFile !is String || !replayFileNamePattern.matches(rawDefaultFile))
        ) {
            return ConfigLoadResult.Failure(
                "$REPLAY_DEFAULT_FILE_KEY は $REPLAY_FILE_NAME_FORMAT 形式で指定してください。",
            )
        }
        val replayDefaultFile = rawDefaultFile as? String

        val replayMaxFileSizeMib = intValue(
            values,
            REPLAY_MAX_FILE_SIZE_KEY,
            DEFAULT_REPLAY_MAX_FILE_SIZE_MIB,
        ) ?: return ConfigLoadResult.Failure(
            "$REPLAY_MAX_FILE_SIZE_KEY は 1 以上の整数で指定してください。",
        )

        val replayWorldEnabled = booleanValue(
            values,
            REPLAY_WORLD_ENABLED_KEY,
            DEFAULT_REPLAY_WORLD_ENABLED,
        ) ?: return ConfigLoadResult.Failure(
            "$REPLAY_WORLD_ENABLED_KEY は true または false で指定してください。",
        )

        return ConfigLoadResult.Success(
            ServerReplayConfig(
                debug = debug,
                recordingEnabled = recordingEnabled,
                recordingBufferCapacity = capacity,
                snapshotIntervalTicks = snapshotInterval,
                storageEnabled = storageEnabled,
                chatRecordingEnabled = chatRecordingEnabled,
                movementRecordingEnabled = movementRecordingEnabled,
                movementIntervalTicks = movementIntervalTicks,
                terrainRecordingEnabled = terrainRecordingEnabled,
                terrainRadius = terrainRadius,
                entityMovementEnabled = entityMovementEnabled,
                entityMovementIntervalTicks = entityMovementIntervalTicks,
                replayEnabled = replayEnabled,
                replayTickIntervalTicks = replayTickInterval,
                replayDefaultFile = replayDefaultFile,
                replayMaxFileSizeMib = replayMaxFileSizeMib,
                replayWorldEnabled = replayWorldEnabled,
            )
        )
    }

    private fun booleanValue(values: Map<String, Any?>, key: String, default: Boolean): Boolean? {
        val raw = values[key] ?: return default
        return raw as? Boolean
    }

    private fun intValue(values: Map<String, Any?>, key: String, default: Int): Int? {
        val raw = values[key] ?: return default
        if (raw !is Int || raw < 1) return null
        return raw
    }

    private fun intInRangeValue(
        values: Map<String, Any?>,
        key: String,
        default: Int,
        min: Int,
        max: Int,
    ): Int? {
        val raw = values[key] ?: return default
        if (raw !is Int || raw < min || raw > max) return null
        return raw
    }
}
