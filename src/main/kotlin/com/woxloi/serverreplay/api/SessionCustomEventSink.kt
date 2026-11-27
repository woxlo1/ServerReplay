package com.woxloi.serverreplay.api

import com.woxloi.serverreplay.recording.session.RecordingSession
import com.woxloi.serverreplay.recording.session.RecordingState

/**
 * 公開 API のカスタムイベントを既存の記録セッションへ変換する内部境界。
 *
 * 内部形式への変換だけを行い、 recording パッケージの型は公開しない。
 * 連番の消費と容量超過の扱いは既存セッションに委譲する。
 */
internal class SessionCustomEventSink(
    private val sessionProvider: () -> RecordingSession?,
) : CustomEventSink {

    override fun record(event: CustomEvent): CustomEventAck {
        val session = sessionProvider() ?: return CustomEventAck.unavailable()
        if (session.state != RecordingState.RECORDING) {
            return CustomEventAck.unavailable()
        }

        return try {
            val recorded = session.record(
                type = "$TYPE_CUSTOM_EVENT:${event.pluginId}:${event.type}",
                world = event.world,
                fields = LinkedHashMap(event.fields),
            )
            if (recorded == null) CustomEventAck.dropped() else CustomEventAck.accepted(recorded.sequence)
        } catch (e: IllegalStateException) {
            // 記録停止との競合。内部例外の本文は返さない。
            CustomEventAck.unavailable()
        }
    }

    private companion object {
        /** 種別名の衝突を避けるため、接頭辞とプラグイン ID で名前空間を分ける。 */
        const val TYPE_CUSTOM_EVENT = "CUSTOM"
    }
}
