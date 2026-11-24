package com.woxloi.serverreplay.core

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

    private const val DEFAULT_DEBUG = false
    private const val DEFAULT_RECORDING_ENABLED = false
    private const val DEFAULT_RECORDING_BUFFER_CAPACITY = 8192
    private const val DEFAULT_SNAPSHOT_INTERVAL_TICKS = 100
    private const val DEFAULT_STORAGE_ENABLED = false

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

        return ConfigLoadResult.Success(
            ServerReplayConfig(
                debug = debug,
                recordingEnabled = recordingEnabled,
                recordingBufferCapacity = capacity,
                snapshotIntervalTicks = snapshotInterval,
                storageEnabled = storageEnabled,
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
}
