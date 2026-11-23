package com.woxloi.serverreplay.recording

import kotlin.test.Test
import kotlin.test.assertEquals

/** EventRecorder が変換した内容を確認する。Bukkit は使用しない。 */
class EventRecorderTest {

    @Test
    fun `参加と退出を連番付きで記録する`() {
        val session = startedSession(RecordingBuffer(8))
        val recorder = EventRecorder(session)

        recorder.playerJoin("Alice", "world")
        recorder.playerQuit("Alice", "world")

        val events = session.drain(10)
        assertEquals(listOf(0L, 1L), events.map { it.sequence })
        assertEquals(
            listOf(EventRecorder.TYPE_PLAYER_JOIN, EventRecorder.TYPE_PLAYER_QUIT),
            events.map { it.type },
        )
        assertEquals("Alice", events[0].fields["player"])
        assertEquals("world", events[0].world)
        assertEquals(42L, events[0].timestampNanos)
    }

    @Test
    fun `ブロック操作は種類と座標を記録する`() {
        val session = startedSession(RecordingBuffer(8))
        val recorder = EventRecorder(session)

        recorder.blockBreak("Bob", "world_nether", "STONE", 1, -2, 3)
        recorder.blockPlace("Bob", "world_nether", "DIRT", 4, 5, 6)

        val events = session.drain(10)
        assertEquals(
            listOf(EventRecorder.TYPE_BLOCK_BREAK, EventRecorder.TYPE_BLOCK_PLACE),
            events.map { it.type },
        )
        assertEquals("world_nether", events[0].world)
        assertEquals("STONE", events[0].fields["block_type"])
        assertEquals("1", events[0].fields["x"])
        assertEquals("-2", events[0].fields["y"])
        assertEquals("3", events[0].fields["z"])
        assertEquals("DIRT", events[1].fields["block_type"])
    }

    @Test
    fun `破棄されても連番は進む`() {
        val session = startedSession(RecordingBuffer(1))
        val recorder = EventRecorder(session)

        recorder.playerJoin("Alice", null)
        recorder.playerQuit("Alice", null)
        recorder.blockBreak("Bob", null, "STONE", 0, 0, 0)

        assertEquals(2L, session.droppedEvents())
        assertEquals(0L, session.drain(10).single().sequence)
    }

    private fun startedSession(buffer: RecordingBuffer): RecordingSession =
        RecordingSession("test-session", buffer, clock = { 42L }).also { it.start() }
}
