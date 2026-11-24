package com.woxloi.serverreplay.core

import org.bukkit.configuration.file.YamlConfiguration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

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
              storage-enabled: true
            """.trimIndent()
        )

        val values = ConfigManager.valuesFrom(yaml)
        assertEquals(true, values["recording.storage-enabled"])

        val result = ConfigParser.parse(values)
        assertTrue(result is ConfigLoadResult.Success)
        assertEquals(true, result.config.storageEnabled)
    }
}
