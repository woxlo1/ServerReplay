package com.woxloi.serverreplay.recording.session

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** RecordingSession の連番・時刻・状態遷移を確認する。 */
class RecordingSessionTest {

    @Test
    fun `開始前はイベントを記録できない`() {
        val session = session(RecordingBuffer(4))

        assertFailsWith<IllegalStateException> { session.record("TEST") }
        assertEquals(RecordingState.IDLE, session.state)
    }

    @Test
    fun `連番と注入した時刻を付与する`() {
        var now = 100L
        val session = session(RecordingBuffer(4), clock = { now })
        session.start()

        val first = session.record("FIRST")!!
        now = 200L
        val second = session.record("SECOND", mapOf("key" to "value"), "world")!!

        assertEquals(0L, first.sequence)
        assertEquals(100L, first.timestampNanos)
        assertEquals(1L, second.sequence)
        assertEquals(200L, second.timestampNanos)
        assertEquals("world", second.world)
        assertEquals(mapOf("key" to "value"), second.fields)
    }

    @Test
    fun `容量超過では null を返すが連番は進む`() {
        val session = session(RecordingBuffer(1))
        session.start()

        assertTrue(session.record("FIRST") != null)
        assertNull(session.record("DROPPED"))
        assertEquals(1L, session.droppedEvents())

        assertEquals(0L, session.drain(1).single().sequence)
        assertEquals(2L, session.record("AFTER_DRAIN")?.sequence ?: -1L)
        assertEquals(1L, session.droppedEvents())
    }

    @Test
    fun `停止後は記録できない`() {
        val session = session(RecordingBuffer(4))
        session.start()
        session.stop()

        assertEquals(RecordingState.STOPPED, session.state)
        assertFailsWith<IllegalStateException> { session.record("TEST") }
    }

    private fun session(buffer: RecordingBuffer, clock: () -> Long = { 0L }) =
        RecordingSession("test-session", buffer, clock)
}
