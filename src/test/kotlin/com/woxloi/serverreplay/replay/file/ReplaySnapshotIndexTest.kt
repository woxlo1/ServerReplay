package com.woxloi.serverreplay.replay.file

import com.woxloi.serverreplay.replay.model.ReplaySnapshotEntry
import com.woxloi.serverreplay.recording.session.RecordingEvent
import com.woxloi.serverreplay.recording.session.RecordingSnapshot
import com.woxloi.serverreplay.recording.snapshot.SnapshotRecorder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** ReplaySnapshotIndex の抽出・検索・検証を確認する。 */
class ReplaySnapshotIndexTest {

    @Test
    fun `スナップショットだけを時刻順に抽出する`() {
        val events = listOf(
            RecordingEvent(0, 10L, "TICK"),
            snapshotEvent(1, 20L, 100L),
            RecordingEvent(2, 30L, "PLAYER_JOIN"),
            snapshotEvent(3, 40L, 200L),
        )

        val index = ReplaySnapshotIndex.from(timeline(events))

        assertEquals(2, index.size)
        assertEquals(listOf(10L, 30L), index.entries.map { it.elapsedNanos })
        assertEquals(listOf(1L, 3L), index.entries.map { it.sequence })
        assertEquals(100L, index.entries[0].snapshot.timeTicks)
        assertEquals(200L, index.entries[1].snapshot.timeTicks)
    }

    @Test
    fun `指定時刻以前で最新のスナップショットを返す`() {
        val events = listOf(
            RecordingEvent(0, 5L, "TICK"),
            snapshotEvent(1, 10L, 100L),
            snapshotEvent(2, 30L, 200L),
            snapshotEvent(3, 40L, 300L),
            snapshotEvent(4, 40L, 400L),
        )
        val index = ReplaySnapshotIndex.from(timeline(events))

        assertNull(index.snapshotAt(0L))
        assertEquals(100L, index.snapshotAt(5L)?.timeTicks)
        assertEquals(100L, index.snapshotAt(24L)?.timeTicks)
        assertEquals(200L, index.snapshotAt(25L)?.timeTicks)
        assertEquals(200L, index.snapshotAt(34L)?.timeTicks)
        assertEquals(400L, index.snapshotAt(35L)?.timeTicks)
        assertEquals(400L, index.snapshotAt(1_000L)?.timeTicks)

        assertFailsWith<IllegalArgumentException> { index.snapshotAt(-1L) }
    }

    @Test
    fun `同じ時刻なら連番が後のスナップショットを最新として扱う`() {
        val events = listOf(
            snapshotEvent(0, 10L, 100L),
            snapshotEvent(1, 10L, 200L),
        )

        val index = ReplaySnapshotIndex.from(timeline(events))

        assertEquals(2, index.size)
        assertEquals(200L, index.snapshotAt(0L)?.timeTicks)
    }

    @Test
    fun `必須情報が不足したスナップショットは連番付きで拒否する`() {
        val fields = snapshotEvent(7, 20L, 100L).fields.toMutableMap()
        fields.remove("time_ticks")
        val event = RecordingEvent(7, 20L, SnapshotRecorder.TYPE_SNAPSHOT, "world", fields)

        val error = assertFailsWith<IllegalArgumentException> {
            ReplaySnapshotIndex.from(timeline(listOf(event)))
        }
        assertTrue(error.message!!.contains("連番 7"))
        assertTrue(error.message!!.contains("必須情報"))
    }

    @Test
    fun `不正な値のスナップショットは連番付きで拒否する`() {
        val fields = snapshotEvent(9, 20L, 100L).fields.toMutableMap()
        fields["raining"] = "yes"
        val event = RecordingEvent(9, 20L, SnapshotRecorder.TYPE_SNAPSHOT, "world", fields)

        val error = assertFailsWith<IllegalArgumentException> {
            ReplaySnapshotIndex.from(timeline(listOf(event)))
        }
        assertTrue(error.message!!.contains("連番 9"))
        assertTrue(error.message!!.contains("復元できません"))
    }

    @Test
    fun `空のタイムラインにはスナップショットがない`() {
        val index = ReplaySnapshotIndex.from(ReplayTimeline("empty", 42L, emptyList()))

        assertEquals(0, index.size)
        assertNull(index.snapshotAt(0L))
    }

    @Test
    fun `元のエントリ列を変更しても索引は変わらない`() {
        val entries = mutableListOf(entry(0L, 0L))
        val index = ReplaySnapshotIndex(entries)
        entries.clear()

        assertEquals(1, index.size)
        assertEquals(0L, index.snapshotAt(0L)?.timeTicks)
    }

    @Test
    fun `順序が不正なエントリ列は拒否する`() {
        assertFailsWith<IllegalArgumentException> {
            ReplaySnapshotIndex(listOf(entry(20L, 0L), entry(10L, 1L)))
        }
    }

    private fun timeline(events: List<RecordingEvent>): ReplayTimeline =
        ReplayTimeline("session", 0L, events)

    private fun snapshotEvent(sequence: Long, timestampNanos: Long, timeTicks: Long): RecordingEvent {
        val snapshot = RecordingSnapshot(timestampNanos, "world", timeTicks, false, false, emptyList())
        return RecordingEvent(
            sequence = sequence,
            timestampNanos = timestampNanos,
            type = SnapshotRecorder.TYPE_SNAPSHOT,
            world = "world",
            fields = snapshot.toFields(),
        )
    }

    private fun entry(elapsedNanos: Long, sequence: Long): ReplaySnapshotEntry =
        ReplaySnapshotEntry(
            elapsedNanos = elapsedNanos,
            sequence = sequence,
            snapshot = RecordingSnapshot(0L, "world", 0L, false, false, emptyList()),
        )
}
