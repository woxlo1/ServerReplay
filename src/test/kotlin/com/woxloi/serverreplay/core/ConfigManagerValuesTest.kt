package com.woxloi.serverreplay.core

import com.woxloi.serverreplay.core.config.ConfigLoadResult
import com.woxloi.serverreplay.core.config.ConfigManager
import com.woxloi.serverreplay.core.config.ConfigParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.bukkit.configuration.file.YamlConfiguration

/** FileConfiguration から ConfigParser へ渡す値を確認する。 */
class ConfigManagerValuesTest {

    @Test
    fun `ファイル保存設定がパーサーへ渡る`() {
        val yaml = YamlConfiguration()
        yaml.loadFromString(
            """
            general:
              debug: false
            recording:
              enabled: true
              buffer-capacity: 8192
              snapshot-interval-ticks: 20
              movement-enabled: true
              movement-interval-ticks: 7
              terrain-enabled: false
              terrain-radius: 2
              entity-movement-enabled: true
              entity-movement-interval-ticks: 12
              storage-enabled: true
            replay:
              enabled: true
              tick-interval-ticks: 4
              default-file: server_01.srr
              max-file-size-mib: 32
              world:
                enabled: true
            """.trimIndent()
        )

        val values = ConfigManager.valuesFrom(yaml)
        assertEquals(true, values["recording.movement-enabled"])
        assertEquals(7, values["recording.movement-interval-ticks"])
        assertEquals(false, values["recording.terrain-enabled"])
        assertEquals(2, values["recording.terrain-radius"])
        assertEquals(true, values["recording.entity-movement-enabled"])
        assertEquals(12, values["recording.entity-movement-interval-ticks"])
        assertEquals(true, values["recording.storage-enabled"])
        assertEquals(true, values["replay.enabled"])
        assertEquals(4, values["replay.tick-interval-ticks"])
        assertEquals("server_01.srr", values["replay.default-file"])
        assertEquals(32, values["replay.max-file-size-mib"])
        assertEquals(true, values["replay.world.enabled"])

        val result = ConfigParser.parse(values)
        assertTrue(result is ConfigLoadResult.Success)
        assertEquals(true, result.config.movementRecordingEnabled)
        assertEquals(7, result.config.movementIntervalTicks)
        assertEquals(false, result.config.terrainRecordingEnabled)
        assertEquals(2, result.config.terrainRadius)
        assertEquals(true, result.config.entityMovementEnabled)
        assertEquals(12, result.config.entityMovementIntervalTicks)
        assertEquals(true, result.config.storageEnabled)
        assertEquals(true, result.config.replayEnabled)
        assertEquals(4, result.config.replayTickIntervalTicks)
        assertEquals("server_01.srr", result.config.replayDefaultFile)
        assertEquals(32, result.config.replayMaxFileSizeMib)
        assertEquals(true, result.config.replayWorldEnabled)
    }
}
