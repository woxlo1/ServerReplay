package com.woxloi.serverreplay.api

/** カスタムイベントを記録する境界。Bukkit 型は公開しない。 */
fun interface CustomEventSink {
    fun record(event: CustomEvent): CustomEventAck
}

/** 外部プラグイン向けの公開 API。実装クラスは公開しない。 */
interface ServerReplayApi {
    /** API バージョン。 */
    val version: String

    /** 現在記録中か。 */
    val isRecording: Boolean

    /** カスタムイベントを記録する。内部例外の本文は返さない。 */
    fun recordCustomEvent(event: CustomEvent): CustomEventAck
}

/** プラグインが有効でないときの既定実装。例外を投げず、常に利用不可を返す。 */
object UnavailableServerReplayApi : ServerReplayApi {
    override val version: String = ApiVersion.CURRENT
    override val isRecording: Boolean = false

    override fun recordCustomEvent(event: CustomEvent): CustomEventAck = CustomEventAck.unavailable()
}
