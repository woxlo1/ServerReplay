package com.woxloi.serverreplay.camera.plan

import com.woxloi.serverreplay.replay.file.ReplaySession
import com.woxloi.serverreplay.replay.model.ReplayEntityPose
import com.woxloi.serverreplay.replay.model.ReplayPlayerPose
import com.woxloi.serverreplay.replay.model.ReplayProjectedState

/**
 * 既存のスナップショット姿勢だけから決定論的なカメラ経路を構築する。
 *
 * 連続移動の補間、視野角、実カメラ、ワールド変更は扱わない。任意の時刻を検査しても
 * セッションのカーソルは動かさない。
 */
object ReplayCameraPlanner {

    const val DEFAULT_INTERVAL_MILLIS = 1000L

    private const val MILLIS_TO_NANOS = 1_000_000L

    /**
     * [focus] が null なら各スナップショットの最初のプレイヤー、いなければ最初のエンティティを追跡する。
     * 指定時は UUID、プレイヤー名、またはエンティティ種別の完全一致で対象を選ぶ。
     */
    fun plan(
        session: ReplaySession,
        focus: String? = null,
        intervalMillis: Long = DEFAULT_INTERVAL_MILLIS,
    ): ReplayCameraPlanResult {
        if (intervalMillis <= 0) {
            return ReplayCameraPlanResult.Failure("サンプリング間隔は 1 ミリ秒以上でなければなりません。")
        }
        if (focus != null) {
            try {
                CameraLimits.requireSafeText(focus, "追跡対象")
            } catch (e: IllegalArgumentException) {
                return ReplayCameraPlanResult.Failure(e.message ?: "追跡対象が不正です。")
            }
        }

        val intervalNanos = try {
            Math.multiplyExact(intervalMillis, MILLIS_TO_NANOS)
        } catch (_: ArithmeticException) {
            return ReplayCameraPlanResult.Failure("サンプリング間隔が大きすぎます。")
        }

        val frames = mutableListOf<ReplayCameraFrame>()
        var nextSampleNanos = 0L
        for (entry in session.snapshotIndex.entries) {
            if (entry.elapsedNanos < nextSampleNanos) continue

            val state = try {
                session.stateAt(entry.elapsedNanos)
            } catch (e: IllegalArgumentException) {
                return ReplayCameraPlanResult.Failure(e.message ?: "スナップショットの投影に失敗しました。")
            } ?: continue

            val target = selectTarget(state, focus) ?: continue
            val frame = try {
                ReplayCameraFrame(
                    elapsedNanos = entry.elapsedNanos,
                    sequence = entry.sequence,
                    x = target.x,
                    y = target.y,
                    z = target.z,
                    yaw = target.yaw,
                    pitch = target.pitch,
                    targetUuid = target.uuid,
                    targetName = target.name,
                    targetType = target.type,
                    world = state.world,
                )
            } catch (e: IllegalArgumentException) {
                return ReplayCameraPlanResult.Failure(e.message ?: "カメラ姿勢が不正です。")
            }
            frames += frame
            if (frames.size > CameraLimits.MAX_FRAMES) {
                return ReplayCameraPlanResult.Failure(
                    "カメラフレームが上限の ${CameraLimits.MAX_FRAMES} 件を超えました。",
                )
            }

            nextSampleNanos = try {
                Math.addExact(entry.elapsedNanos, intervalNanos)
            } catch (_: ArithmeticException) {
                return ReplayCameraPlanResult.Failure("カメラ経路の経過時刻が long の範囲を超えました。")
            }
        }

        if (frames.isEmpty()) {
            return ReplayCameraPlanResult.Failure("カメラ経路を作れるスナップショットがありません。")
        }
        return ReplayCameraPlanResult.Success(ReplayCameraPath(frames))
    }

    private fun selectTarget(state: ReplayProjectedState, focus: String?): Target? {
        if (focus != null) {
            val player = state.playerPoses.values
                .filter { it.uuid == focus || it.name == focus }
                .sortedWith(compareBy<ReplayPlayerPose> { it.name }.thenBy { it.uuid })
                .firstOrNull()
            if (player != null) return Target.from(player)

            val entity = state.entityPoses.values
                .filter { it.uuid == focus || it.type == focus }
                .sortedWith(compareBy<ReplayEntityPose> { it.type }.thenBy { it.uuid })
                .firstOrNull()
            return entity?.let(Target::from)
        }

        val player = state.playerPoses.values
            .sortedWith(compareBy<ReplayPlayerPose> { it.name }.thenBy { it.uuid })
            .firstOrNull()
        if (player != null) return Target.from(player)

        val entity = state.entityPoses.values
            .sortedWith(compareBy<ReplayEntityPose> { it.type }.thenBy { it.uuid })
            .firstOrNull()
        return entity?.let(Target::from)
    }

    private data class Target(
        val uuid: String,
        val name: String?,
        val type: String?,
        val x: Double,
        val y: Double,
        val z: Double,
        val yaw: Float,
        val pitch: Float,
    ) {
        companion object {
            fun from(pose: ReplayPlayerPose) = Target(
                pose.uuid,
                pose.name,
                null,
                pose.x,
                pose.y,
                pose.z,
                pose.yaw,
                pose.pitch,
            )

            fun from(pose: ReplayEntityPose) = Target(
                pose.uuid,
                null,
                pose.type,
                pose.x,
                pose.y,
                pose.z,
                pose.yaw,
                pose.pitch,
            )
        }
    }
}
