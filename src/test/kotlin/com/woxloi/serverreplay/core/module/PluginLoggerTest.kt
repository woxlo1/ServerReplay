package com.woxloi.serverreplay.core.module

import java.util.logging.Handler
import java.util.logging.Level
import java.util.logging.LogRecord
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertEquals

/** PluginLogger の DEBUG 出力制御を確認する。 */
class PluginLoggerTest {

    @Test
    fun `debug が無効のときは FINE を出力しない`() {
        val handler = RecordingHandler()
        val delegate = testLogger(handler)
        val logger = PluginLogger(delegate)

        logger.debugEnabled = false
        logger.debug("詳細ログ")

        assertEquals(0, handler.records.size)
    }

    @Test
    fun `debug が有効のときは FINE を出力する`() {
        val handler = RecordingHandler()
        val delegate = testLogger(handler)
        val logger = PluginLogger(delegate)

        logger.debugEnabled = true
        logger.debug("詳細ログ")

        assertEquals(1, handler.records.size)
        assertEquals(Level.FINE, handler.records.single().level)
    }

    private fun testLogger(handler: Handler): Logger {
        val logger = Logger.getLogger("serverreplay-logger-test-${System.nanoTime()}")
        logger.useParentHandlers = false
        logger.addHandler(handler)
        return logger
    }

    private class RecordingHandler : Handler() {
        val records = mutableListOf<LogRecord>()

        override fun publish(record: LogRecord) {
            records += record
        }

        override fun flush() = Unit

        override fun close() = Unit
    }
}
