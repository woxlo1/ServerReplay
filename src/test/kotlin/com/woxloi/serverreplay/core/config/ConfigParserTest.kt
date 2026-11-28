package com.woxloi.serverreplay.core.config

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
        assertEquals(false, result.config.movementRecordingEnabled)
        assertEquals(5, result.config.movementIntervalTicks)
        assertEquals(true, result.config.terrainRecordingEnabled)
        assertEquals(4, result.config.terrainRadius)
        assertEquals(false, result.config.entityMovementEnabled)
        assertEquals(10, result.config.entityMovementIntervalTicks)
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
    fun `チャット記録は既定で無効で明示的な有効化だけを受け付ける`() {
        val default = ConfigParser.parse(emptyMap())
        assertTrue(default is ConfigLoadResult.Success)
        assertEquals(false, default.config.chatRecordingEnabled)

        val enabled = ConfigParser.parse(mapOf("recording.chat-enabled" to true))
        assertTrue(enabled is ConfigLoadResult.Success)
        assertEquals(true, enabled.config.chatRecordingEnabled)

        val invalid = ConfigParser.parse(mapOf("recording.chat-enabled" to "yes"))
        assertTrue(invalid is ConfigLoadResult.Failure)
        assertTrue(invalid.reason.contains("recording.chat-enabled"))
        assertTrue(invalid.reason.contains("true または false"))
    }

    @Test
    fun `プレイヤー移動記録は既定で無効で範囲内の間隔だけを受け付ける`() {
        val enabled = ConfigParser.parse(
            mapOf(
                "recording.movement-enabled" to true,
                "recording.movement-interval-ticks" to 10,
            )
        )
        assertTrue(enabled is ConfigLoadResult.Success)
        assertEquals(true, enabled.config.movementRecordingEnabled)
        assertEquals(10, enabled.config.movementIntervalTicks)

        val invalidFlag = ConfigParser.parse(mapOf("recording.movement-enabled" to "yes"))
        assertTrue(invalidFlag is ConfigLoadResult.Failure)
        assertTrue(invalidFlag.reason.contains("recording.movement-enabled"))
        assertTrue(invalidFlag.reason.contains("true または false"))

        listOf(0, 21, "5").forEach { value ->
            val interval = ConfigParser.parse(mapOf("recording.movement-interval-ticks" to value))
            assertTrue(interval is ConfigLoadResult.Failure, "拒否されませんでした: $value")
            assertTrue(interval.reason.contains("recording.movement-interval-ticks"))
            assertTrue(interval.reason.contains("1 〜 20"))
        }
    }

    @Test
    fun `初期地形設定は既定で有効で半径 1 〜 4 だけを受け付ける`() {
        val disabled = ConfigParser.parse(
            mapOf(
                "recording.terrain-enabled" to false,
                "recording.terrain-radius" to 2,
            )
        )
        assertTrue(disabled is ConfigLoadResult.Success)
        assertEquals(false, disabled.config.terrainRecordingEnabled)
        assertEquals(2, disabled.config.terrainRadius)

        val invalidFlag = ConfigParser.parse(mapOf("recording.terrain-enabled" to "yes"))
        assertTrue(invalidFlag is ConfigLoadResult.Failure)
        assertTrue(invalidFlag.reason.contains("recording.terrain-enabled"))
        assertTrue(invalidFlag.reason.contains("true または false"))

        listOf(0, 5, "4").forEach { value ->
            val radius = ConfigParser.parse(mapOf("recording.terrain-radius" to value))
            assertTrue(radius is ConfigLoadResult.Failure, "拒否されませんでした: $value")
            assertTrue(radius.reason.contains("recording.terrain-radius"))
            assertTrue(radius.reason.contains("1 〜 4"))
        }
    }

    @Test
    fun `エンティティ移動記録は既定で無効で範囲内の間隔だけを受け付ける`() {
        val enabled = ConfigParser.parse(
            mapOf(
                "recording.entity-movement-enabled" to true,
                "recording.entity-movement-interval-ticks" to 15,
            )
        )
        assertTrue(enabled is ConfigLoadResult.Success)
        assertEquals(true, enabled.config.entityMovementEnabled)
        assertEquals(15, enabled.config.entityMovementIntervalTicks)

        val invalidFlag = ConfigParser.parse(mapOf("recording.entity-movement-enabled" to "yes"))
        assertTrue(invalidFlag is ConfigLoadResult.Failure)
        assertTrue(invalidFlag.reason.contains("recording.entity-movement-enabled"))
        assertTrue(invalidFlag.reason.contains("true または false"))

        listOf(0, 21, "10").forEach { value ->
            val interval = ConfigParser.parse(mapOf("recording.entity-movement-interval-ticks" to value))
            assertTrue(interval is ConfigLoadResult.Failure, "拒否されませんでした: $value")
            assertTrue(interval.reason.contains("recording.entity-movement-interval-ticks"))
            assertTrue(interval.reason.contains("1 〜 20"))
        }
    }

    @Test
    fun `バッファ容量が 1 未満なら拒否する`() {
        listOf(0, -1).forEach { value ->
            val result = ConfigParser.parse(mapOf("recording.buffer-capacity" to value))

            assertTrue(result is ConfigLoadResult.Failure)
            assertTrue(result.reason.contains("1 以上"))
        }
    }

    @Test
    fun `再生設定が未指定なら安全側のデフォルトを使用する`() {
        val result = ConfigParser.parse(emptyMap())

        assertTrue(result is ConfigLoadResult.Success)
        assertEquals(false, result.config.replayEnabled)
        assertEquals(1, result.config.replayTickIntervalTicks)
        assertEquals(null, result.config.replayDefaultFile)
        assertEquals(64, result.config.replayMaxFileSizeMib)
        assertEquals(false, result.config.replayWorldEnabled)
    }

    @Test
    fun `再生設定の有効無効と間隔と上限を読み込む`() {
        val result = ConfigParser.parse(
            mapOf(
                "replay.enabled" to true,
                "replay.tick-interval-ticks" to 5,
                "replay.default-file" to "server_01-a.srr",
                "replay.max-file-size-mib" to 128,
                "replay.world.enabled" to true,
            )
        )

        assertTrue(result is ConfigLoadResult.Success)
        assertEquals(true, result.config.replayEnabled)
        assertEquals(5, result.config.replayTickIntervalTicks)
        assertEquals("server_01-a.srr", result.config.replayDefaultFile)
        assertEquals(128, result.config.replayMaxFileSizeMib)
        assertEquals(true, result.config.replayWorldEnabled)
    }

    @Test
    fun `再生設定の型や範囲が不正なら日本語の理由を返す`() {
        val enabled = ConfigParser.parse(mapOf("replay.enabled" to "yes"))
        assertTrue(enabled is ConfigLoadResult.Failure)
        assertTrue(enabled.reason.contains("replay.enabled"))

        listOf(0, 21, "1").forEach { value ->
            val interval = ConfigParser.parse(mapOf("replay.tick-interval-ticks" to value))
            assertTrue(interval is ConfigLoadResult.Failure)
            assertTrue(interval.reason.contains("replay.tick-interval-ticks"))
        }

        listOf(0, "64").forEach { value ->
            val maxSize = ConfigParser.parse(mapOf("replay.max-file-size-mib" to value))
            assertTrue(maxSize is ConfigLoadResult.Failure)
            assertTrue(maxSize.reason.contains("replay.max-file-size-mib"))
        }

        val world = ConfigParser.parse(mapOf("replay.world.enabled" to "yes"))
        assertTrue(world is ConfigLoadResult.Failure)
        assertTrue(world.reason.contains("replay.world.enabled"))
    }

    @Test
    fun `既定ファイル名は安全な形式だけを受け付ける`() {
        val valid = ConfigParser.parse(mapOf("replay.default-file" to "server_01-a.srr"))
        assertTrue(valid is ConfigLoadResult.Success)
        assertEquals("server_01-a.srr", valid.config.replayDefaultFile)

        listOf("", "server", "server.txt", "../server.srr", "sub/server.srr", "日本語.srr").forEach { name ->
            val result = ConfigParser.parse(mapOf("replay.default-file" to name))
            assertTrue(result is ConfigLoadResult.Failure, "拒否されませんでした: $name")
            assertTrue(result.reason.contains("replay.default-file"))
        }
    }
}
