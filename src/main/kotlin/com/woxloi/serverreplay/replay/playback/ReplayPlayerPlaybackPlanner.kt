package com.woxloi.serverreplay.replay.playback

import com.woxloi.serverreplay.core.message.ConsoleMessages
import com.woxloi.serverreplay.recording.movement.PlayerMovementLimits
import com.woxloi.serverreplay.replay.model.ReplayPlayerPose
import com.woxloi.serverreplay.replay.model.ReplayProjectedState
import java.util.UUID

/** プレイヤー姿勢の再生計画結果。 */
sealed class ReplayPlayerPlaybackPlanResult {

    /** 検証済みの姿勢列。参加者だけが含まれる。 */
    data class Success(val poses: List<ReplayPlayerPose>) : ReplayPlayerPlaybackPlanResult()

    /** 日本語の失敗理由。1 件でも不正なら計画全体を破棄する。 */
    data class Failure(val reason: String) : ReplayPlayerPlaybackPlanResult()
}

/**
 * 投影状態からリプレイ参加者の姿勢だけを抽出し、適用前に検証する server-free プランナー。
 *
 * 記録元の全プレイヤーを動かさず、セッション参加者の UUID に一致する姿勢だけを対象にする。
 */
object ReplayPlayerPlaybackPlanner {

    const val MAX_POSES_PER_FRAME = 64
    const val MAX_COORDINATE = PlayerMovementLimits.MAX_COORDINATE
    const val MIN_Y = PlayerMovementLimits.MIN_Y
    const val MAX_Y = PlayerMovementLimits.MAX_Y
    const val MIN_PITCH = PlayerMovementLimits.MIN_PITCH
    const val MAX_PITCH = PlayerMovementLimits.MAX_PITCH

    /** [participants] は `UUID.toString()` の集合を想定する。 */
    fun plan(
        state: ReplayProjectedState,
        participants: Set<String>,
    ): ReplayPlayerPlaybackPlanResult {
        val selected = state.playerPoses.values
            .filter { it.uuid in participants }
            .sortedWith(compareBy<ReplayPlayerPose> { it.name }.thenBy { it.uuid })

        if (selected.size > MAX_POSES_PER_FRAME) {
            return ReplayPlayerPlaybackPlanResult.Failure(
                ConsoleMessages.replayPlayerPosesTooMany(selected.size, MAX_POSES_PER_FRAME),
            )
        }

        for (pose in selected) {
            if (!isValidUuid(pose.uuid)) {
                return ReplayPlayerPlaybackPlanResult.Failure(
                    ConsoleMessages.replayPlayerPoseUuidInvalid(pose.name),
                )
            }
            if (!isFinite(pose.x) || !isFinite(pose.y) || !isFinite(pose.z) ||
                !isFinite(pose.yaw) || !isFinite(pose.pitch)
            ) {
                return ReplayPlayerPlaybackPlanResult.Failure(
                    ConsoleMessages.replayPlayerPoseValueInvalid(pose.name),
                )
            }
            if (pose.x !in -MAX_COORDINATE..MAX_COORDINATE ||
                pose.z !in -MAX_COORDINATE..MAX_COORDINATE ||
                pose.y !in MIN_Y..MAX_Y
            ) {
                return ReplayPlayerPlaybackPlanResult.Failure(
                    ConsoleMessages.replayPlayerPoseCoordinateInvalid(pose.name),
                )
            }
            if (pose.pitch !in MIN_PITCH..MAX_PITCH) {
                return ReplayPlayerPlaybackPlanResult.Failure(
                    ConsoleMessages.replayPlayerPosePitchInvalid(pose.name),
                )
            }
        }

        return ReplayPlayerPlaybackPlanResult.Success(selected.toList())
    }

    fun isValidUuid(value: String): Boolean = try {
        UUID.fromString(value).toString() == value
    } catch (_: IllegalArgumentException) {
        false
    }

    fun isFinite(value: Double): Boolean = !value.isNaN() && !value.isInfinite()

    fun isFinite(value: Float): Boolean = !value.isNaN() && !value.isInfinite()
}
