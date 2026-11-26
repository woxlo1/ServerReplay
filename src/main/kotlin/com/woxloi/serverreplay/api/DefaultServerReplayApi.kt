package com.woxloi.serverreplay.api

/** 公開インターフェースの内部実装。外部には [ServerReplayApi] としてだけ見せる。 */
internal class DefaultServerReplayApi(
    private val sink: CustomEventSink,
    private val recordingProvider: () -> Boolean,
) : ServerReplayApi {

    override val version: String = ApiVersion.CURRENT

    override val isRecording: Boolean
        get() = recordingProvider()

    override fun recordCustomEvent(event: CustomEvent): CustomEventAck =
        try {
            if (!recordingProvider()) {
                CustomEventAck.unavailable()
            } else {
                sink.record(event)
            }
        } catch (e: IllegalStateException) {
            // 記録停止との競合は利用不可として扱い、例外本文は渡さない。
            CustomEventAck.unavailable()
        }
}
