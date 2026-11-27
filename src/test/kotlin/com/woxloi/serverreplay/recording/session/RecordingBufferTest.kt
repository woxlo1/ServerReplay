package com.woxloi.serverreplay.recording.session

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** RecordingBuffer の容量、順序、破棄件数を確認する。 */
class RecordingBufferTest {

    @Test
    fun `容量を超えると破棄件数を記録する`() {
        val buffer = RecordingBuffer(2)

        assertTrue(buffer.offer(event(0)))
        assertTrue(buffer.offer(event(1)))
        assertFalse(buffer.offer(event(2)))
        assertFalse(buffer.offer(event(3)))

        assertEquals(2, buffer.size())
        assertEquals(2L, buffer.droppedEvents())
    }

    @Test
    fun `FIFO 順に取り出す`() {
        val buffer = RecordingBuffer(3)
        buffer.offer(event(0))
        buffer.offer(event(1))
        buffer.offer(event(2))

        assertEquals(listOf(0L, 1L), buffer.drain(2).map { it.sequence })
        assertEquals(listOf(2L), buffer.drain(5).map { it.sequence })
        assertTrue(buffer.isEmpty())
    }

    @Test
    fun `取り出し後は空きが生まれる`() {
        val buffer = RecordingBuffer(1)
        buffer.offer(event(0))
        buffer.drain(1)
        buffer.offer(event(1))

        assertEquals(0L, buffer.droppedEvents())
        assertEquals(listOf(1L), buffer.drain(1).map { it.sequence })
    }

    @Test
    fun `不正な容量と取り出し件数は拒否する`() {
        assertFailsWith<IllegalArgumentException> { RecordingBuffer(0) }
        assertFailsWith<IllegalArgumentException> { RecordingBuffer(1).drain(0) }
    }

    private fun event(sequence: Long) = RecordingEvent(
        sequence = sequence,
        timestampNanos = sequence,
        type = "TEST_EVENT",
    )
}
