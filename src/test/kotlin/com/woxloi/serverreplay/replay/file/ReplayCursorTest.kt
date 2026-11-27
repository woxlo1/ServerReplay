package com.woxloi.serverreplay.replay.file

import com.woxloi.serverreplay.replay.model.ReplayState
import com.woxloi.serverreplay.recording.session.RecordingEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** ReplayCursor の状態遷移と時刻進行を確認する。 */
class ReplayCursorTest {

    @Test
    fun `初期状態は先頭より前`() {
        val timeline = timeline(10L, 20L, 30L)
        val cursor = ReplayCursor(timeline)

        assertEquals(ReplayState.IDLE, cursor.state)
        assertEquals(-1, cursor.currentIndex())
        assertEquals(0L, cursor.elapsedNanos())
        assertNull(cursor.current())
        assertEquals(0L, cursor.next()?.sequence)
    }

    @Test
    fun `時刻シークは指定時刻以前の最後のイベントを指す`() {
        val cursor = ReplayCursor(timeline(10L, 20L, 30L))

        cursor.seekElapsed(15L)
        assertEquals(1, cursor.currentIndex())
        assertEquals(10L, cursor.elapsedNanos())
        assertEquals(ReplayState.PAUSED, cursor.state)

        cursor.seekElapsed(0L)
        assertEquals(0, cursor.currentIndex())
        assertEquals(0L, cursor.elapsedNanos())

        cursor.seekElapsed(25L)
        assertEquals(2, cursor.currentIndex())
        assertEquals(ReplayState.ENDED, cursor.state)

        assertFailsWith<IllegalArgumentException> { cursor.seekElapsed(-1L) }
    }

    @Test
    fun `再生中は指定時刻までのイベントを順に返す`() {
        val cursor = ReplayCursor(timeline(10L, 20L, 30L, 40L))
        cursor.play()

        assertEquals(listOf(0L), cursor.advanceTo(5L).map { it.sequence })
        assertEquals(ReplayState.PLAYING, cursor.state)
        assertEquals(emptyList<Long>(), cursor.advanceTo(5L).map { it.sequence })

        assertEquals(listOf(1L), cursor.advanceTo(15L).map { it.sequence })
        assertEquals(ReplayState.PLAYING, cursor.state)

        assertEquals(listOf(2L, 3L), cursor.advanceTo(35L).map { it.sequence })
        assertEquals(ReplayState.ENDED, cursor.state)
    }

    @Test
    fun `同じ時刻のイベントはまとめて再生する`() {
        val cursor = ReplayCursor(timeline(10L, 10L, 20L))
        cursor.play()

        assertEquals(listOf(0L, 1L), cursor.advanceTo(0L).map { it.sequence })
        assertEquals(ReplayState.PLAYING, cursor.state)
    }

    @Test
    fun `再生中でなければイベントを返さない`() {
        val cursor = ReplayCursor(timeline(10L))

        assertEquals(emptyList<RecordingEvent>(), cursor.advanceTo(0L))
        cursor.play()
        cursor.pause()
        assertEquals(ReplayState.PAUSED, cursor.state)
        assertEquals(emptyList<RecordingEvent>(), cursor.advanceTo(0L))
    }

    @Test
    fun `インデックスシークは範囲を検証する`() {
        val cursor = ReplayCursor(timeline(10L, 20L))

        assertFailsWith<IllegalArgumentException> { cursor.seek(-2) }
        assertFailsWith<IllegalArgumentException> { cursor.seek(2) }

        cursor.seek(1)
        assertEquals(1L, cursor.current()?.sequence)
        assertEquals(ReplayState.ENDED, cursor.state)

        cursor.seek(0)
        assertEquals(ReplayState.PAUSED, cursor.state)
    }

    @Test
    fun `終了後はリセットまたはシークで再開できる`() {
        val cursor = ReplayCursor(timeline(10L, 20L))
        cursor.play()
        assertEquals(listOf(0L), cursor.advanceTo(0L).map { it.sequence })
        assertEquals(listOf(1L), cursor.advanceTo(10L).map { it.sequence })
        assertEquals(ReplayState.ENDED, cursor.state)

        assertFailsWith<IllegalStateException> { cursor.play() }

        cursor.reset()
        assertEquals(ReplayState.IDLE, cursor.state)
        assertEquals(-1, cursor.currentIndex())

        cursor.play()
        assertEquals(listOf(0L), cursor.advanceTo(0L).map { it.sequence })
    }

    @Test
    fun `空のタイムラインでは再生が終了する`() {
        val cursor = ReplayCursor(ReplayTimeline("empty", 0L, emptyList()))

        cursor.seekElapsed(0L)
        assertEquals(-1, cursor.currentIndex())
        assertEquals(ReplayState.ENDED, cursor.state)

        cursor.reset()
        cursor.play()
        assertEquals(emptyList<RecordingEvent>(), cursor.advanceTo(0L))
        assertEquals(ReplayState.ENDED, cursor.state)
    }

    private fun timeline(vararg times: Long): ReplayTimeline =
        ReplayTimeline(
            "session",
            0L,
            times.mapIndexed { index, time -> RecordingEvent(index.toLong(), time, "TICK") },
        )
}
