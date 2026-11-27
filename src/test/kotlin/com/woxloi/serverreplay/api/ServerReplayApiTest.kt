package com.woxloi.serverreplay.api

import com.woxloi.serverreplay.recording.session.RecordingBuffer
import com.woxloi.serverreplay.recording.session.RecordingSession
import com.woxloi.serverreplay.recording.session.RecordingState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** 公開 API の提供、委譲、記録セッションへの変換テスト。 */
class ServerReplayApiTest {

    @Test
    fun `未インストール時は利用不可の実装を返す`() {
        val api = ServerReplayApiProvider.get()

        assertSame(UnavailableServerReplayApi, api)
        assertEquals(ApiVersion.CURRENT, api.version)
        assertFalse(api.isRecording)
        assertEquals(
            CustomEventStatus.UNAVAILABLE,
            api.recordCustomEvent(CustomEvent.of("example.plugin", "TICK")).status,
        )
    }

    @Test
    fun `インストールは一度だけでき、同じ実装だけが解除できる`() {
        val sink = SessionCustomEventSink { null }
        val api = DefaultServerReplayApi(sink) { false }

        try {
            assertTrue(ServerReplayApiProvider.install(api))
            assertSame(api, ServerReplayApiProvider.get())
            assertFalse(ServerReplayApiProvider.install(DefaultServerReplayApi(sink) { false }))
            assertSame(api, ServerReplayApiProvider.get())
        } finally {
            ServerReplayApiProvider.clear(api)
        }

        assertSame(UnavailableServerReplayApi, ServerReplayApiProvider.get())
    }

    @Test
    fun `別の実装による解除は現在の実装に影響しない`() {
        val api = DefaultServerReplayApi(SessionCustomEventSink { null }) { false }
        val other = DefaultServerReplayApi(SessionCustomEventSink { null }) { false }

        try {
            assertTrue(ServerReplayApiProvider.install(api))
            ServerReplayApiProvider.clear(other)
            assertSame(api, ServerReplayApiProvider.get())
        } finally {
            ServerReplayApiProvider.clear(api)
        }
    }

    @Test
    fun `既定実装は記録状態を見て委譲を切り替える`() {
        var recording = false
        var calls = 0
        val api = DefaultServerReplayApi(
            CustomEventSink {
                calls++
                CustomEventAck.accepted(3L)
            },
        ) { recording }
        val event = CustomEvent.of("example.plugin", "TICK")

        assertEquals(ApiVersion.CURRENT, api.version)
        assertEquals(CustomEventStatus.UNAVAILABLE, api.recordCustomEvent(event).status)
        assertEquals(0, calls)

        recording = true
        assertTrue(api.isRecording)
        assertEquals(3L, api.recordCustomEvent(event).sequence)
        assertEquals(1, calls)
    }

    @Test
    fun `記録中のセッションへ名前空間付き種別とコピー済み情報で渡す`() {
        val session = RecordingSession("api-test", RecordingBuffer(4)).apply { start() }
        val fields = linkedMapOf("score" to "10")
        val event = CustomEvent.of("example.plugin", "TREASURE_FOUND", "world", fields)
        fields["score"] = "99"

        val ack = SessionCustomEventSink { session }.record(event)

        assertEquals(CustomEventStatus.ACCEPTED, ack.status)
        assertEquals(0L, ack.sequence)
        val recorded = session.buffer().drain(4).single()
        assertEquals("CUSTOM:example.plugin:TREASURE_FOUND", recorded.type)
        assertEquals("world", recorded.world)
        assertEquals(mapOf("score" to "10"), recorded.fields)
    }

    @Test
    fun `バッファが満杯なら破棄として返す`() {
        val session = RecordingSession("api-test", RecordingBuffer(1)).apply { start() }
        val sink = SessionCustomEventSink { session }
        val first = CustomEvent.of("example.plugin", "FIRST")
        val second = CustomEvent.of("example.plugin", "SECOND")

        assertEquals(CustomEventStatus.ACCEPTED, sink.record(first).status)
        assertEquals(CustomEventStatus.DROPPED, sink.record(second).status)
    }

    @Test
    fun `セッションが無いか停止済みなら利用不可として返す`() {
        val session = RecordingSession("api-test", RecordingBuffer(2))
        val event = CustomEvent.of("example.plugin", "TICK")

        assertEquals(CustomEventStatus.UNAVAILABLE, SessionCustomEventSink { null }.record(event).status)
        assertEquals(CustomEventStatus.UNAVAILABLE, SessionCustomEventSink { session }.record(event).status)

        session.start()
        val stopped = RecordingSession("stopped", RecordingBuffer(2)).apply {
            start()
            stop()
        }
        assertEquals(RecordingState.STOPPED, stopped.state)
        assertEquals(CustomEventStatus.UNAVAILABLE, SessionCustomEventSink { stopped }.record(event).status)
    }
}
