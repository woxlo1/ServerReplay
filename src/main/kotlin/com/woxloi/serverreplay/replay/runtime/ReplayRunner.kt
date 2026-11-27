package com.woxloi.serverreplay.replay.runtime

import com.woxloi.serverreplay.replay.file.ReplaySession
import com.woxloi.serverreplay.replay.model.ReplayFrame
import com.woxloi.serverreplay.replay.model.ReplayProjectedState
import com.woxloi.serverreplay.replay.model.ReplayState

/** 再生フレームの受け取り先。Bukkit 側の表示処理はコアへ渡さない。 */
typealias ReplayFrameSink = (ReplayFrame, ReplayProjectedState?) -> Unit

/**
 * 注入された単調ナノ秒時計で [ReplaySession] を駆動するサーバー不要のランナー。
 *
 * 実時刻やスケジューラは保持しない。呼び出し側が [tick] を呼ぶたびに、
 * 開始時点からの経過時刻を計算してセッションへ渡す。
 */
class ReplayRunner(
    val session: ReplaySession,
    private val clock: () -> Long,
    private val sink: ReplayFrameSink = { _, _ -> },
) {

    private var startedAtNanos: Long? = null
    private var elapsedBaseNanos = 0L

    /** 現在の再生状態。 */
    val state: ReplayState
        get() = session.state

    /** 現在の経過時刻（ナノ秒）。再生中でなければ確定した時刻を返す。 */
    fun elapsedNanos(): Long = currentElapsedNanos()

    /** 再生を開始または再開する。 */
    fun start() {
        if (state == ReplayState.ENDED) {
            throw IllegalStateException("終了した再生は再開できません。最初にリセットまたはシークしてください。")
        }
        if (state == ReplayState.PLAYING) return

        startedAtNanos = clock()
        session.start()
    }

    /** 再生中であれば経過時刻を保持して一時停止する。 */
    fun pause() {
        if (state != ReplayState.PLAYING) return

        elapsedBaseNanos = currentElapsedNanos()
        startedAtNanos = null
        session.pause()
    }

    /** 再生を停止し、位置と経過時刻を初期化する。 */
    fun stop() {
        session.reset()
        elapsedBaseNanos = 0L
        startedAtNanos = null
    }

    /** 指定時刻へ移動する。再生中だった場合は同じ時刻から再生を続ける。 */
    fun seekNanos(elapsedNanos: Long) {
        require(elapsedNanos >= 0) { "再生時刻は 0 以上でなければなりません。" }
        val wasPlaying = state == ReplayState.PLAYING

        session.seekElapsed(elapsedNanos)
        elapsedBaseNanos = elapsedNanos
        startedAtNanos = null

        if (wasPlaying && state != ReplayState.ENDED) {
            startedAtNanos = clock()
            session.start()
        }
    }

    /**
     * 現在の経過時刻までセッションを進め、フレームを sink へ渡す。
     *
     * 再生中でない場合、または新しいフレームがなければ null を返す。
     */
    fun tick(): ReplayFrame? {
        if (state != ReplayState.PLAYING) return null

        val frame = session.advanceTo(currentElapsedNanos()) ?: return null
        sink(frame, session.stateAt(frame.elapsedNanos))
        return frame
    }

    private fun currentElapsedNanos(): Long {
        val base = startedAtNanos ?: return elapsedBaseNanos
        val delta = try {
            Math.subtractExact(clock(), base)
        } catch (e: ArithmeticException) {
            throw IllegalStateException("再生時刻の計算がオーバーフローしました。", e)
        }
        if (delta < 0) {
            throw IllegalStateException("時計が逆行しました。")
        }
        return try {
            Math.addExact(elapsedBaseNanos, delta)
        } catch (e: ArithmeticException) {
            throw IllegalStateException("再生時刻の計算がオーバーフローしました。", e)
        }
    }
}
