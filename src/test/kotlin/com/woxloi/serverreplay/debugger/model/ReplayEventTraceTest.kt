package com.woxloi.serverreplay.debugger.model

import com.woxloi.serverreplay.recording.session.RecordingEvent
import com.woxloi.serverreplay.recording.session.RecordingSnapshot
import com.woxloi.serverreplay.recording.snapshot.SnapshotRecorder
import com.woxloi.serverreplay.replay.file.ReplayTimeline
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** デバッガートレースの server-free 契約を確認する。 */
class ReplayEventTraceTest {

    @Test
    fun `タイムラインから経過時刻付きのトレースを生成する`() {
        val trace = ReplayEventTrace.from(timeline())

        assertEquals(listOf(0L, 10L, 20L, 30L), trace.entries.map { it.elapsedNanos })
        assertEquals(listOf(0L, 1L, 2L, 3L), trace.entries.map { it.sequence })
        assertEquals(SnapshotRecorder.TYPE_SNAPSHOT, trace.entries.first().type)
    }

    @Test
    fun `渡された一覧の変更はトレースへ反映されない`() {
        val source = mutableListOf(entry(0L, 0L))
        val trace = ReplayEventTrace(source)
        source.clear()

        assertEquals(1, trace.entries.size)
    }

    @Test
    fun `順序が不正なトレースは拒否する`() {
        val error = assertFailsWith<IllegalArgumentException> {
            ReplayEventTrace(listOf(entry(1L, 20L), entry(0L, 10L)))
        }

        assertTrue(error.message!!.contains("順序"))
    }

    @Test
    fun `上限を超えるトレースは拒否する`() {
        val entries = (0..DebuggerLimits.MAX_TRACE_ENTRIES).map { index ->
            entry(index.toLong(), index.toLong())
        }

        val error = assertFailsWith<IllegalArgumentException> { ReplayEventTrace(entries) }

        assertTrue(error.message!!.contains("上限"))
    }

    @Test
    fun `指定時刻以前の最後のイベントを返す`() {
        val trace = ReplayEventTrace.from(timeline())

        assertEquals(0L, trace.lastAtOrBefore(0L)!!.sequence)
        assertEquals(1L, trace.lastAtOrBefore(15L)!!.sequence)
        assertEquals(3L, trace.lastAtOrBefore(100L)!!.sequence)
        assertFailsWith<IllegalArgumentException> { trace.lastAtOrBefore(-1L) }
    }

    @Test
    fun `範囲照会は両端を含み上限を守る`() {
        val trace = ReplayEventTrace.from(timeline())

        assertEquals(listOf(1L, 2L), trace.between(10L, 20L).map { it.sequence })
        assertTrue(trace.between(5L, 5L).isEmpty())

        val many = ReplayEventTrace(
            (0 until DebuggerLimits.MAX_QUERY_ENTRIES + 1).map { index ->
                entry(index.toLong(), index.toLong())
            },
        )
        val error = assertFailsWith<IllegalArgumentException> { many.between(0L, 1_000L) }
        assertTrue(error.message!!.contains("上限"))
        assertFailsWith<IllegalArgumentException> { trace.between(20L, 10L) }
    }

    @Test
    fun `不正な経過時刻と文字列は拒否する`() {
        val negativeTime = assertFailsWith<IllegalArgumentException> { entry(0L, -1L) }
        val blankType = assertFailsWith<IllegalArgumentException> { entry(0L, 0L, type = "") }
        val controlWorld = assertFailsWith<IllegalArgumentException> {
            entry(0L, 0L, world = "wor\u0000ld")
        }

        assertTrue(negativeTime.message!!.contains("経過時刻"))
        assertTrue(blankType.message!!.contains("種別"))
        assertTrue(controlWorld.message!!.contains("ワールド名"))
    }

    private fun entry(
        sequence: Long,
        elapsedNanos: Long,
        type: String = "PLAYER_JOIN",
        world: String? = "world",
    ) = ReplayTraceEntry(sequence, elapsedNanos, type, world)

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
