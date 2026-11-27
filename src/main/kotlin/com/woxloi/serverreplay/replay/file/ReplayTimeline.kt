package com.woxloi.serverreplay.replay.file

import com.woxloi.serverreplay.recording.format.RecordingFile
import com.woxloi.serverreplay.recording.session.RecordingEvent

/**
 * 記録ファイルから導いた再生対象のタイムライン。
 *
 * イベント列は不変データとして保持し、時刻と連番の整合性を生成時に検証する。
 * バッファ破棄による連番の欠損は許可するが、順序の逆転は拒否する。
 */
class ReplayTimeline(
    sessionId: String,
    createdAtNanos: Long,
    events: List<RecordingEvent>,
) {
    /** セッション ID。 */
    val sessionId: String = sessionId

    /** ファイル作成時刻（ナノ秒）。 */
    val createdAtNanos: Long = createdAtNanos

    /** イベント列。外部から渡されたリストはコピーして保持する。 */
    val events: List<RecordingEvent> = events.toList()

    /** 先頭イベントの時刻。イベントが空の場合はファイル作成時刻。 */
    val startNanos: Long

    /** 末尾イベントの時刻。イベントが空の場合はファイル作成時刻。 */
    val endNanos: Long

    /** 先頭から末尾までの再生期間（ナノ秒）。 */
    val durationNanos: Long

    /** タイムラインに含まれるイベント数。 */
    val eventCount: Int
        get() = events.size

    init {
        require(sessionId.isNotBlank()) { "セッション ID は空にできません。" }

        startNanos = events.firstOrNull()?.timestampNanos ?: createdAtNanos
        endNanos = events.lastOrNull()?.timestampNanos ?: createdAtNanos
        require(endNanos >= startNanos) { "イベント時刻が逆順です: $startNanos -> $endNanos" }

        var previousTime = Long.MIN_VALUE
        var previousSequence = -1L
        events.forEach { event ->
            require(event.timestampNanos >= previousTime) {
                "イベント時刻が単調ではありません: ${event.sequence}"
            }
            require(event.sequence > previousSequence) {
                "イベント連番が単調ではありません: ${event.sequence}"
            }
            previousTime = event.timestampNanos
            previousSequence = event.sequence
        }

        durationNanos = try {
            Math.subtractExact(endNanos, startNanos)
        } catch (e: ArithmeticException) {
            throw IllegalArgumentException("再生期間が long の範囲を超えています。", e)
        }
    }

    /** 指定イベントのタイムライン開始からの経過時刻を返す。 */
    fun relativeNanos(event: RecordingEvent): Long = Math.subtractExact(event.timestampNanos, startNanos)

    companion object {
        /** 読み込んだ記録ファイルからタイムラインを生成する。 */
        fun from(file: RecordingFile): ReplayTimeline =
            ReplayTimeline(file.sessionId, file.createdAtNanos, file.events.toList())
    }
}
