package com.woxloi.serverreplay.recording.session

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** RecordingManager のセッション管理を確認する。 */
class RecordingManagerTest {

    @Test
    fun `開始したセッションを取得できる`() {
        val manager = RecordingManager(4)

        val session = manager.start("session-a")

        assertNotNull(manager.get("session-a"))
        assertEquals(session, manager.get("session-a"))
        assertEquals(RecordingState.RECORDING, session.state)
    }

    @Test
    fun `同じ ID のセッションは作れない`() {
        val manager = RecordingManager(4)
        manager.start("duplicated")

        assertFailsWith<IllegalArgumentException> { manager.start("duplicated") }
    }

    @Test
    fun `停止したセッションは記録中ではない`() {
        val manager = RecordingManager(4)
        val session = manager.start("session-a")

        manager.stop("session-a")

        assertEquals(RecordingState.STOPPED, session.state)
        assertFailsWith<IllegalStateException> { session.record("TEST") }
    }

    @Test
    fun `存在しないセッションは停止できない`() {
        val manager = RecordingManager(4)

        assertFailsWith<IllegalArgumentException> { manager.stop("missing") }
        assertNull(manager.get("missing"))
    }

    @Test
    fun `登録済み ID の一覧を返す`() {
        val manager = RecordingManager(4)
        manager.start("b")
        manager.start("a")

        assertEquals(listOf("b", "a"), manager.ids())
    }
}
