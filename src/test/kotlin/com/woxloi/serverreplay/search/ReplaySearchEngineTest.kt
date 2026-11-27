package com.woxloi.serverreplay.search

import com.woxloi.serverreplay.recording.session.EventRecorder
import com.woxloi.serverreplay.recording.session.RecordingEvent
import com.woxloi.serverreplay.replay.file.ReplaySession
import com.woxloi.serverreplay.replay.file.ReplayTimeline
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** 検索が記録済みイベントだけを走査し、再生位置を動かさないことを確認する。 */
class ReplaySearchEngineTest {

    @Test
    fun `全文検索は大文字小文字を区別せずメッセージを探す`() {
        val session = session(
            chat(0L, 0L, "Alice", "Goodbye"),
            chat(1L, 1L, "Bob", "Hello World"),
        )

        val result = ReplaySearchEngine().search(session, ReplaySearchQuery(text = "hello"))

        assertEquals(2, result.scanned)
        assertEquals(false, result.truncated)
        assertEquals(listOf(1L), result.hits.map { it.elapsedNanos })
        assertEquals("Bob", result.hits.single().player)
        assertEquals("Hello World", result.hits.single().fields[EventRecorder.FIELD_MESSAGE])
    }

    @Test
    fun `種別参加者ワールドと時刻で絞る`() {
        val session = session(
            block(0L, 0L, "Alice", "world", EventRecorder.TYPE_BLOCK_BREAK),
            block(1L, 1L, "Alice", "nether", EventRecorder.TYPE_BLOCK_PLACE),
            block(2L, 2L, "Alice", "world", EventRecorder.TYPE_BLOCK_PLACE),
            block(3L, 3L, "Bob", "world", EventRecorder.TYPE_BLOCK_PLACE),
            block(4L, 4L, "Alice", "world", EventRecorder.TYPE_BLOCK_PLACE),
        )
        val query = ReplaySearchQuery(
            type = EventRecorder.TYPE_BLOCK_PLACE,
            player = "alice",
            world = "WORLD",
            fromNanos = 2L,
            toNanos = 3L,
        )

        val result = ReplaySearchEngine().search(session, query)

        assertEquals(2, result.scanned)
        assertEquals(listOf(2L), result.hits.map { it.elapsedNanos })
    }

    @Test
    fun `一致が上限を超える場合は除外したことを明示する`() {
        val session = session(
            chat(0L, 0L, "Alice", "hello 1"),
            chat(1L, 1L, "Alice", "hello 2"),
            chat(2L, 2L, "Alice", "hello 3"),
        )

        val result = ReplaySearchEngine().search(
            session,
            ReplaySearchQuery(text = "hello", limit = 2),
        )

        assertEquals(3, result.scanned)
        assertEquals(2, result.hits.size)
        assertTrue(result.truncated)
    }

    @Test
    fun `検索してもカーソルは動かない`() {
        val session = session(chat(0L, 0L, "Alice", "hello"))
        val before = session.currentIndex()

        ReplaySearchEngine().search(session, ReplaySearchQuery(text = "hello"))

        assertEquals(before, session.currentIndex())
    }

    @Test
    fun `不正な検索条件は拒否する`() {
        assertFailsWith<IllegalArgumentException> { ReplaySearchQuery(text = " ") }
        assertFailsWith<IllegalArgumentException> { ReplaySearchQuery(type = "bad\u0001type") }
        assertFailsWith<IllegalArgumentException> { ReplaySearchQuery(limit = 0) }
        assertFailsWith<IllegalArgumentException> { ReplaySearchQuery(limit = SearchLimits.MAX_RESULTS + 1) }
        assertFailsWith<IllegalArgumentException> { ReplaySearchQuery(fromNanos = -1L) }
        assertFailsWith<IllegalArgumentException> {
            ReplaySearchQuery(fromNanos = 5L, toNanos = 4L)
        }
    }

    private fun session(vararg events: RecordingEvent): ReplaySession =
        ReplaySession(ReplayTimeline("session", 0L, events.toList()))

    private fun chat(
        sequence: Long,
        timestamp: Long,
        player: String,
        message: String,
    ): RecordingEvent = RecordingEvent(
        sequence,
        timestamp,
        EventRecorder.TYPE_PLAYER_CHAT,
        "world",
        mapOf(
            EventRecorder.FIELD_PLAYER to player,
            EventRecorder.FIELD_MESSAGE to message,
        ),
    )

    private fun block(
        sequence: Long,
        timestamp: Long,
        player: String,
        world: String,
        type: String,
    ): RecordingEvent = RecordingEvent(
        sequence,
        timestamp,
        type,
        world,
        mapOf(
            EventRecorder.FIELD_PLAYER to player,
            EventRecorder.FIELD_BLOCK_TYPE to "STONE",
            EventRecorder.FIELD_X to "0",
            EventRecorder.FIELD_Y to "64",
            EventRecorder.FIELD_Z to "0",
        ),
    )
}
