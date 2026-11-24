package com.woxloi.serverreplay.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** ConfigParser の型検証とデフォルト値を確認する。 */
class ConfigParserTest {

    @Test
    fun `設定が未指定ならデフォルト値を使用する`() {
        val result = ConfigParser.parse(emptyMap())

        assertTrue(result is ConfigLoadResult.Success)
        assertEquals(false, result.config.debug)
    }

    @Test
    fun `真偽値をそのまま読み込む`() {
        val result = ConfigParser.parse(mapOf("general.debug" to true))

        assertTrue(result is ConfigLoadResult.Success)
        assertEquals(true, result.config.debug)
    }

    @Test
    fun `文字列は受け付けず日本語の理由を返す`() {
        val result = ConfigParser.parse(mapOf("general.debug" to "true"))

        assertTrue(result is ConfigLoadResult.Failure)
        assertTrue(result.reason.contains("general.debug"))
        assertTrue(result.reason.contains("true または false"))
    }

    @Test
    fun `記録設定が未指定なら安全側のデフォルトを使用する`() {
        val result = ConfigParser.parse(emptyMap())

        assertTrue(result is ConfigLoadResult.Success)
        assertEquals(false, result.config.recordingEnabled)
        assertEquals(8192, result.config.recordingBufferCapacity)
        assertEquals(false, result.config.storageEnabled)
    }

    @Test
    fun `記録の有効無効とバッファ容量を読み込む`() {
        val result = ConfigParser.parse(
            mapOf(
                "recording.enabled" to true,
                "recording.buffer-capacity" to 256,
            )
        )

        assertTrue(result is ConfigLoadResult.Success)
        assertEquals(true, result.config.recordingEnabled)
        assertEquals(256, result.config.recordingBufferCapacity)
    }

    @Test
    fun `記録設定の型が不正なら日本語の理由を返す`() {
        val enabled = ConfigParser.parse(mapOf("recording.enabled" to "yes"))
        assertTrue(enabled is ConfigLoadResult.Failure)
        assertTrue(enabled.reason.contains("recording.enabled"))

        val capacity = ConfigParser.parse(mapOf("recording.buffer-capacity" to "256"))
        assertTrue(capacity is ConfigLoadResult.Failure)
        assertTrue(capacity.reason.contains("recording.buffer-capacity"))
        assertTrue(capacity.reason.contains("1 以上"))
    }

    @Test
    fun `スナップショット間隔のデフォルトと指定値を扱う`() {
        val default = ConfigParser.parse(emptyMap())
        assertTrue(default is ConfigLoadResult.Success)
        assertEquals(100, default.config.snapshotIntervalTicks)

        val specified = ConfigParser.parse(mapOf("recording.snapshot-interval-ticks" to 40))
        assertTrue(specified is ConfigLoadResult.Success)
        assertEquals(40, specified.config.snapshotIntervalTicks)

        val invalid = ConfigParser.parse(mapOf("recording.snapshot-interval-ticks" to 0))
        assertTrue(invalid is ConfigLoadResult.Failure)
        assertTrue(invalid.reason.contains("recording.snapshot-interval-ticks"))
    }

    @Test
    fun `ファイル保存の有効無効を扱う`() {
        val enabled = ConfigParser.parse(mapOf("recording.storage-enabled" to true))
        assertTrue(enabled is ConfigLoadResult.Success)
        assertEquals(true, enabled.config.storageEnabled)

        val invalid = ConfigParser.parse(mapOf("recording.storage-enabled" to "yes"))
        assertTrue(invalid is ConfigLoadResult.Failure)
        assertTrue(invalid.reason.contains("recording.storage-enabled"))
    }

    @Test
    fun `バッファ容量が 1 未満なら拒否する`() {
        listOf(0, -1).forEach { value ->
            val result = ConfigParser.parse(mapOf("recording.buffer-capacity" to value))

            assertTrue(result is ConfigLoadResult.Failure)
            assertTrue(result.reason.contains("1 以上"))
        }
    }
}
