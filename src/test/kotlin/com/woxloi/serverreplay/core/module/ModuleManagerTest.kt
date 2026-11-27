package com.woxloi.serverreplay.core.module

import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** ModuleManager の順序、重複拒否、失敗時のロールバックを確認する。 */
class ModuleManagerTest {

    @Test
    fun `登録順に初期化し逆順に停止する`() {
        val log = mutableListOf<String>()
        val manager = ModuleManager(testLogger())
        manager.register(FakeModule("first", log))
        manager.register(FakeModule("second", log))

        assertTrue(manager.initializeAll())
        assertEquals(listOf("first", "second"), manager.initializedNames())

        manager.shutdownAll()
        assertEquals(listOf("init:first", "init:second", "shutdown:second", "shutdown:first"), log)
        assertTrue(manager.initializedNames().isEmpty())
    }

    @Test
    fun `同名モジュールは登録できない`() {
        val manager = ModuleManager(testLogger())
        manager.register(FakeModule("duplicated", mutableListOf()))

        assertFailsWith<IllegalArgumentException> {
            manager.register(FakeModule("duplicated", mutableListOf()))
        }
    }

    @Test
    fun `初期化失敗時は初期化済みモジュールを停止する`() {
        val log = mutableListOf<String>()
        val manager = ModuleManager(testLogger())
        manager.register(FakeModule("a", log))
        manager.register(FakeModule("b", log, failOnInitialize = true))
        manager.register(FakeModule("c", log))

        assertFalse(manager.initializeAll())
        assertEquals(listOf("init:a", "init:b", "shutdown:a"), log)
        assertTrue(manager.initializedNames().isEmpty())
    }

    private class FakeModule(
        override val name: String,
        private val log: MutableList<String>,
        private val failOnInitialize: Boolean = false,
    ) : ServerReplayModule {
        override fun initialize() {
            log += "init:$name"
            if (failOnInitialize) {
                throw ModuleInitializationException("テスト用の初期化失敗")
            }
        }

        override fun shutdown() {
            log += "shutdown:$name"
        }
    }

    private fun testLogger(): PluginLogger {
        val logger = Logger.getLogger("serverreplay-test-${System.nanoTime()}")
        logger.useParentHandlers = false
        return PluginLogger(logger)
    }
}
