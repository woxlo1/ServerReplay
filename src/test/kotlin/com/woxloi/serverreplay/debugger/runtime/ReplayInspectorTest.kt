package com.woxloi.serverreplay.debugger.runtime

import com.woxloi.serverreplay.debugger.model.DebuggerLimits
import com.woxloi.serverreplay.debugger.model.ReplayBreakpoint
import com.woxloi.serverreplay.debugger.model.ReplayEventTrace
import com.woxloi.serverreplay.recording.session.RecordingEvent
import com.woxloi.serverreplay.recording.session.RecordingSnapshot
import com.woxloi.serverreplay.recording.snapshot.SnapshotRecorder
import com.woxloi.serverreplay.replay.file.ReplaySession
import com.woxloi.serverreplay.replay.file.ReplayTimeline
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Inspector がカーソルを動かさずに任意時刻を検査することを確認する。 */
class ReplayInspectorTest {

    @Test
    fun `任意の時刻を検査してもカーソルは動かない`() {
        val session = ReplaySession(timeline())
        val trace = ReplayEventTrace.from(session.timeline)

        val inspection = ReplayInspector.inspect(session, 15L, trace = trace)

        assertEquals(15L, inspection.elapsedNanos)
        assertEquals(1L, inspection.currentEntry!!.sequence)
        assertEquals(10L, inspection.snapshotTimestampNanos)
        assertTrue(inspection.state!!.playerNames.contains("Alice"))
        assertEquals(-1, session.currentIndex())
        assertEquals(0L, session.elapsedNanos())
    }

    @Test
    fun `最後のイベントより未来でも現在イベントを返す`() {
        val inspection = ReplayInspector.inspect(ReplaySession(timeline()), 1_000L)

        assertEquals(3L, inspection.currentEntry!!.sequence)
        assertEquals("PLAYER_CHAT", inspection.currentEntry!!.type)
    }

    @Test
    fun `一致したブレークポイントだけを報告する`() {
        val session = ReplaySession(timeline())
        val breakpoints = listOf(
            ReplayBreakpoint(type = "PLAYER_CHAT"),
            ReplayBreakpoint(sequence = 1L),
        )

        val before = ReplayInspector.inspect(session, 25L, breakpoints)
        val after = ReplayInspector.inspect(session, 35L, breakpoints)

        assertTrue(before.matchedBreakpoints.isEmpty())
        assertEquals(listOf(breakpoints.first()), after.matchedBreakpoints)
    }

    @Test
    fun `スナップショットより前の時刻では状態だけが存在しない`() {
        val session = ReplaySession(
            ReplayTimeline(
                "session",
                0L,
                listOf(
                    RecordingEvent(0L, 10L, "PLAYER_JOIN", "world"),
                    RecordingEvent(
                        1L,
                        20L,
                        SnapshotRecorder.TYPE_SNAPSHOT,
                        "world",
                        RecordingSnapshot(20L, "world", 100L, false, false, emptyList()).toFields(),
                    ),
                ),
            ),
        )

        val inspection = ReplayInspector.inspect(session, 0L)

        assertEquals(0L, inspection.currentEntry!!.sequence)
        assertEquals(null, inspection.snapshotTimestampNanos)
        assertEquals(null, inspection.state)
    }

    @Test
    fun `上限を超えるブレークポイントは拒否する`() {
        val breakpoints = (0..DebuggerLimits.MAX_BREAKPOINTS).map { index ->
            ReplayBreakpoint(sequence = index.toLong())
        }

        val error = assertFailsWith<IllegalArgumentException> {
            ReplayInspector.inspect(ReplaySession(timeline()), 15L, breakpoints)
        }

        assertTrue(error.message!!.contains("上限"))
    }

    @Test
    fun `不正な検査時刻は拒否する`() {
        assertFailsWith<IllegalArgumentException> {
            ReplayInspector.inspect(ReplaySession(timeline()), -1L)
        }
    }

    private fun timeline(): ReplayTimeline {
        val snapshot = RecordingSnapshot(10L, "world", 100L, false, false, emptyList())
        return ReplayTimeline(
            "session",
            0L,
            listOf(
                RecordingEvent(0L, 10L, SnapshotRecorder.TYPE_SNAPSHOT, "world", snapshot.toFields()),
                RecordingEvent(1L, 20L, "PLAYER_JOIN", "world", mapOf("player" to "Alice")),
                RecordingEvent(2L, 30L, "PLAYER_QUIT", "world", mapOf("player" to "Alice")),
                RecordingEvent(3L, 40L, "PLAYER_CHAT", "world", mapOf("message" to "hello")),
            ),
        )
    }
}
