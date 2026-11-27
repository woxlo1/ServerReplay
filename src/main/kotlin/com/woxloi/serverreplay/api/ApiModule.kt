package com.woxloi.serverreplay.api

import com.woxloi.serverreplay.core.message.ConsoleMessages
import com.woxloi.serverreplay.core.module.ModuleInitializationException
import com.woxloi.serverreplay.core.module.ServerReplayModule
import com.woxloi.serverreplay.recording.session.RecordingSession

/**
 * 記録モジュールの状態を公開 API へ接続するライフサイクルモジュール。
 *
 * 初期化時に一度だけインストールし、停止時に同じインスタンスだけを解除する。
 * Bukkit の型や記録セッションの実体は保持しない。
 */
internal class ApiModule(
    private val sessionProvider: () -> RecordingSession?,
    private val recordingProvider: () -> Boolean,
) : ServerReplayModule {

    override val name = "api"

    private var api: DefaultServerReplayApi? = null

    override fun initialize() {
        check(api == null) { "Developer API は既に初期化されています。" }

        val newApi = DefaultServerReplayApi(SessionCustomEventSink(sessionProvider), recordingProvider)
        if (!ServerReplayApiProvider.install(newApi)) {
            throw ModuleInitializationException(ConsoleMessages.apiInstallFailed())
        }
        api = newApi
    }

    override fun shutdown() {
        api?.let { ServerReplayApiProvider.clear(it) }
        api = null
    }
}
