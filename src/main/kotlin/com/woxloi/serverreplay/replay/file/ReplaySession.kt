package com.woxloi.serverreplay.replay.file

import com.woxloi.serverreplay.replay.model.ReplayFrame
import com.woxloi.serverreplay.replay.model.ReplayProjectedState
import com.woxloi.serverreplay.replay.model.ReplayState
import com.woxloi.serverreplay.replay.playback.ReplayEntityMovementIndex
import com.woxloi.serverreplay.replay.playback.ReplayPlayerMovementIndex
import com.woxloi.serverreplay.replay.playback.ReplayStateProjector
import com.woxloi.serverreplay.recording.session.RecordingEvent
import com.woxloi.serverreplay.recording.session.RecordingSnapshot

/**
 * タイムライン、再生カーソル、スナップショット索引をまとめたサーバー不要の再生セッション。
 *
 * 時刻は保持せず、呼び出し側が [advanceTo] へ渡した経過時刻だけを根拠に進む。
 * Bukkit のスケジューラやプレイヤー向け UI には依存しない。
 */
class ReplaySession(val timeline: ReplayTimeline) {

    /** 再生位置を管理するカーソル。 */
    val cursor: ReplayCursor = ReplayCursor(timeline)

    /** 時刻指定のスナップショット検索に使う索引。 */
    val snapshotIndex: ReplaySnapshotIndex = ReplaySnapshotIndex.from(timeline)

    /** プレイヤー移動サンプルの時刻索引。 */
    val movementIndex: ReplayPlayerMovementIndex = ReplayPlayerMovementIndex.from(timeline)

    /** エンティティ移動サンプルの時刻索引。 */
    val entityMovementIndex: ReplayEntityMovementIndex = ReplayEntityMovementIndex.from(timeline)

    /** 現在の再生状態。 */
    val state: ReplayState
        get() = cursor.state

    /** 現在指しているイベント。先頭より前の場合は null。 */
    fun current(): RecordingEvent? = cursor.current()

    /** 現在のイベント位置。-1 は先頭より前を表す。 */
    fun currentIndex(): Int = cursor.currentIndex()

    /** 現在の再生位置の経過時刻。先頭より前の場合は 0。 */
    fun elapsedNanos(): Long = cursor.elapsedNanos()

    /** 現在の再生位置以前で最新のスナップショット。先頭より前なら null。 */
    fun currentSnapshot(): RecordingSnapshot? =
        if (cursor.currentIndex() < 0) null else snapshotIndex.snapshotAt(cursor.elapsedNanos())

    /** 指定時刻以前で最新のスナップショットを返す。 */
    fun snapshotAt(elapsedNanos: Long): RecordingSnapshot? = snapshotIndex.snapshotAt(elapsedNanos)

    /**
     * 指定時刻時点の投影状態を返す。対象スナップショットがなければ null。
     *
     * カーソル状態は変更しない。
     */
    fun stateAt(elapsedNanos: Long): ReplayProjectedState? {
        require(elapsedNanos >= 0) { "再生時刻は 0 以上でなければなりません。" }
        val snapshot = snapshotIndex.snapshotAt(elapsedNanos) ?: return null
        val events = timeline.events.filter { event ->
            event.timestampNanos >= snapshot.timestampNanos &&
                timeline.relativeNanos(event) <= elapsedNanos
        }
        val projected = ReplayStateProjector.project(snapshot, events)
        val minimumElapsedNanos = Math.subtractExact(snapshot.timestampNanos, timeline.startNanos)
        val poses = movementIndex.posesAt(
            elapsedNanos = elapsedNanos,
            minimumElapsedNanos = minimumElapsedNanos,
            world = snapshot.world,
            playerNames = projected.playerNames,
            fallback = projected.playerPoses,
        )
        val entityPoses = entityMovementIndex.posesAt(
            elapsedNanos = elapsedNanos,
            minimumElapsedNanos = minimumElapsedNanos,
            world = snapshot.world,
            fallback = projected.entityPoses,
        )
        return projected.copy(playerPoses = poses, entityPoses = entityPoses)
    }

    /** 再生を開始する。終了済みの場合は明示的なリセットまたはシークを要求する。 */
    fun start() {
        cursor.play()
    }

    /** 再生中であれば停止して位置を保持する。 */
    fun pause() {
        cursor.pause()
    }

    /** 先頭より前へ戻し、未再生状態にする。 */
    fun reset() {
        cursor.reset()
    }

    /** イベント位置へ直接移動する。 */
    fun seek(index: Int) {
        cursor.seek(index)
    }

    /** タイムライン開始からの経過時刻へ移動する。 */
    fun seekElapsed(elapsedNanos: Long) {
        cursor.seekElapsed(elapsedNanos)
    }

    /**
     * 指定時刻まで進め、その時刻のフレームを返す。
     *
     * 再生中でない場合は null を返し、状態を変更しない。
     */
    fun advanceTo(elapsedNanos: Long): ReplayFrame? {
        require(elapsedNanos >= 0) { "再生時刻は 0 以上でなければなりません。" }
        if (cursor.state != ReplayState.PLAYING) return null

        val events = cursor.advanceTo(elapsedNanos)
        return ReplayFrame(elapsedNanos, events, snapshotIndex.snapshotAt(elapsedNanos))
    }
}
