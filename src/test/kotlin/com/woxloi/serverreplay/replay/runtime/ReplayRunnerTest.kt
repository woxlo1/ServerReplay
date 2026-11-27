package com.woxloi.serverreplay.replay.runtime

import com.woxloi.serverreplay.replay.file.ReplaySession
import com.woxloi.serverreplay.replay.file.ReplayTimeline
import com.woxloi.serverreplay.replay.model.ReplayFrame
import com.woxloi.serverreplay.replay.model.ReplayProjectedState
import com.woxloi.serverreplay.replay.model.ReplayState
import com.woxloi.serverreplay.recording.session.RecordingEvent
import com.woxloi.serverreplay.recording.session.RecordingSnapshot
import com.woxloi.serverreplay.recording.snapshot.SnapshotRecorder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** ReplayRunner の注入時刻による駆動と状態遷移を確認する。 */
class ReplayRunnerTest {

    @Test
    fun `注入した時計の経過でフレームを渡す`() {
        var now = 100L
        val frames = mutableListOf<ReplayFrame>()
        val states = mutableListOf<ReplayProjectedState?>()
        val runner = ReplayRunner(ReplaySession(timeline()), { now }) { frame, state ->
            frames += frame
            states += state
        }

        runner.start()
        now = 105L
        runner.tick()
        now = 115L
        runner.tick()

        assertEquals(listOf(5L, 15L), frames.map { it.elapsedNanos })
        assertEquals(listOf(0L, 1L), frames.flatMap { frame -> frame.events.map { it.sequence } })
        assertTrue(states.any { it != null })
    }

    @Test
    fun `一時停止中は進まず再開後は保持した時刻から再開する`() {
        var now = 100L
        val runner = ReplayRunner(ReplaySession(timeline()), { now })

        runner.start()
        now = 105L
        runner.tick()
        runner.pause()
        assertEquals(5L, runner.elapsedNanos())

        now = 200L
        assertNull(runner.tick())
        assertEquals(5L, runner.elapsedNanos())

        runner.start()
        now = 210L
        val frame = runner.tick()!!

        assertEquals(15L, frame.elapsedNanos)
        assertEquals(listOf(1L), frame.events.map { it.sequence })
    }

    @Test
    fun `再生中の二重開始は基準時刻を変えない`() {
        var now = 100L
        val runner = ReplayRunner(ReplaySession(timeline()), { now })

        runner.start()
        now = 105L
        runner.tick()
        now = 110L
        runner.start()
        now = 115L
        val frame = runner.tick()!!

        assertEquals(15L, frame.elapsedNanos)
        assertEquals(listOf(1L), frame.events.map { it.sequence })
    }

    @Test
    fun `停止すると初期化され再開始できる`() {
        var now = 100L
        val runner = ReplayRunner(ReplaySession(timeline()), { now })

        runner.start()
        now = 105L
        runner.tick()
        runner.stop()

        assertEquals(ReplayState.IDLE, runner.state)
        assertEquals(0L, runner.elapsedNanos())

        now = 300L
        runner.start()
        now = 305L
        val frame = runner.tick()!!

        assertEquals(5L, frame.elapsedNanos)
        assertEquals(listOf(0L), frame.events.map { it.sequence })
    }

    @Test
    fun `再生中のシークは移動後の時刻から続ける`() {
        var now = 100L
        val runner = ReplayRunner(ReplaySession(timeline()), { now })

        runner.start()
        now = 105L
        runner.tick()
        runner.seekNanos(15L)

        assertEquals(ReplayState.PLAYING, runner.state)
        assertEquals(15L, runner.elapsedNanos())

        now = 125L
        val frame = runner.tick()!!

        assertEquals(35L, frame.elapsedNanos)
        assertEquals(listOf(2L, 3L), frame.events.map { it.sequence })
    }

    @Test
    fun `一時停止中のシークは一時停止を保つ`() {
        val runner = ReplayRunner(ReplaySession(timeline()), { 0L })

        runner.start()
        runner.pause()
        runner.seekNanos(15L)

        assertEquals(ReplayState.PAUSED, runner.state)
        assertEquals(15L, runner.elapsedNanos())
        assertNull(runner.tick())
    }

    @Test
    fun `終了後は再開できずシークで再開できる`() {
        var now = 100L
        val runner = ReplayRunner(ReplaySession(timeline()), { now })

        runner.start()
        now = 200L
        runner.tick()
        assertEquals(ReplayState.ENDED, runner.state)
        assertFailsWith<IllegalStateException> { runner.start() }

        runner.seekNanos(0L)
        runner.start()
        now = 210L
        val frame = runner.tick()!!

        assertEquals(10L, frame.elapsedNanos)
        assertEquals(listOf(1L), frame.events.map { it.sequence })
    }

    @Test
    fun `経過時刻のオーバーフローと時計の逆行を拒否する`() {
        var now = Long.MIN_VALUE
        val runner = ReplayRunner(ReplaySession(timeline()), { now })

        runner.start()
        now = Long.MAX_VALUE
        assertFailsWith<IllegalStateException> { runner.tick() }

        var reverseNow = 100L
        val reverse = ReplayRunner(ReplaySession(timeline()), { reverseNow })
        reverse.start()
        reverseNow = 90L
        assertFailsWith<IllegalStateException> { reverse.tick() }
        assertFailsWith<IllegalArgumentException> { reverse.seekNanos(-1L) }
    }

    private fun timeline(): ReplayTimeline {
        val first = RecordingSnapshot(10L, "world", 100L, false, false, emptyList())
        val second = RecordingSnapshot(30L, "world", 300L, true, false, emptyList())
        return ReplayTimeline(
            "session",
            0L,
            listOf(
                snapshotEvent(0, 10L, first),
                RecordingEvent(1, 20L, "PLAYER_JOIN", "world", mapOf("player" to "Tester")),
                snapshotEvent(2, 30L, second),
                RecordingEvent(3, 40L, "PLAYER_QUIT", "world", mapOf("player" to "Tester")),
            ),
        )
    }

    private fun snapshotEvent(sequence: Long, timestampNanos: Long, snapshot: RecordingSnapshot) =
        RecordingEvent(
            sequence = sequence,
            timestampNanos = timestampNanos,
            type = SnapshotRecorder.TYPE_SNAPSHOT,
            world = snapshot.world,
            fields = snapshot.toFields(),
        )
}
