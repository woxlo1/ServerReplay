package com.woxloi.serverreplay.api

import com.woxloi.serverreplay.core.module.ModuleInitializationException
import com.woxloi.serverreplay.recording.session.RecordingBuffer
import com.woxloi.serverreplay.recording.session.RecordingSession
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** Developer API のライフサイクル接続テスト。 */
class ApiModuleTest {

    @Test
    fun `初期化で API を公開し停止で解除する`() {
        val module = ApiModule({ null }) { false }

        module.initialize()
        val api = ServerReplayApiProvider.get()
        assertEquals(ApiVersion.CURRENT, api.version)

        module.shutdown()
        assertSame(UnavailableServerReplayApi, ServerReplayApiProvider.get())
    }

    @Test
    fun `重複インストールは失敗し既存の実装を壊さない`() {
        val occupying = object : ServerReplayApi {
            override val version: String = "occupying"
            override val isRecording: Boolean = false
            override fun recordCustomEvent(event: CustomEvent): CustomEventAck =
                CustomEventAck.unavailable()
        }
        assertTrue(ServerReplayApiProvider.install(occupying))
        val module = ApiModule({ null }) { false }

        try {
            assertFailsWith<ModuleInitializationException> { module.initialize() }
            assertSame(occupying, ServerReplayApiProvider.get())
        } finally {
            ServerReplayApiProvider.clear(occupying)
        }

        assertSame(UnavailableServerReplayApi, ServerReplayApiProvider.get())
    }

    @Test
    fun `初期化前の停止は何も変更しない`() {
        ApiModule({ null }) { false }.shutdown()

        assertSame(UnavailableServerReplayApi, ServerReplayApiProvider.get())
    }

    @Test
    fun `公開された API は記録セッション状態を反映する`() {
        val session = RecordingSession("api-plugin", RecordingBuffer(2)).apply { start() }
        val event = CustomEvent.of("example.plugin", "PLUGIN_EVENT")
        val module = ApiModule({ session }) { true }

        try {
            module.initialize()
            val api = ServerReplayApiProvider.get()
            assertTrue(api.isRecording)
            assertEquals(0L, api.recordCustomEvent(event).sequence)
        } finally {
            module.shutdown()
        }

        assertSame(UnavailableServerReplayApi, ServerReplayApiProvider.get())
    }

    @Test
    fun `記録セッションが無い場合は利用不可を返す`() {
        val module = ApiModule({ null }) { false }

        try {
            module.initialize()
            val api = ServerReplayApiProvider.get()
            assertEquals(
                CustomEventStatus.UNAVAILABLE,
                api.recordCustomEvent(CustomEvent.of("example.plugin", "TICK")).status,
            )
        } finally {
            module.shutdown()
        }
    }
}
