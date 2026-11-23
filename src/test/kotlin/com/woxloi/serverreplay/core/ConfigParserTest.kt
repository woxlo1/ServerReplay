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
}
