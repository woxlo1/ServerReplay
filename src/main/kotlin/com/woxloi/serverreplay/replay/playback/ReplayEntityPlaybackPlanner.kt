package com.woxloi.serverreplay.replay.playback

import com.woxloi.serverreplay.replay.model.ReplayEntityPose
import com.woxloi.serverreplay.replay.model.ReplayProjectedState
import com.woxloi.serverreplay.core.message.ConsoleMessages
import java.util.UUID

/** エンティティ姿勢の再生計画結果。 */
sealed class ReplayEntityPlaybackPlanResult {

    /** 検証済みの姿勢列。 */
    data class Success(val poses: List<ReplayEntityPose>) : ReplayEntityPlaybackPlanResult()

    /** 日本語の失敗理由。1 件でも不正なら計画全体を破棄する。 */
    data class Failure(val reason: String) : ReplayEntityPlaybackPlanResult()
}

/**
 * 投影状態からエンティティ姿勢だけを抽出し、適用前に検証する server-free プランナー。
 *
 * エンティティの生成はリプレイ専用ワールドに限定し、元ワールドへ触れない。
 */
object ReplayEntityPlaybackPlanner {

    const val MAX_ENTITIES_PER_FRAME = 128
    const val MAX_COORDINATE = 30_000_000.0
    const val MIN_Y = -64.0
    const val MAX_Y = 319.0
    const val MIN_PITCH = -90.0f
    const val MAX_PITCH = 90.0f

    private val TYPE_PATTERN = Regex("^[A-Z][A-Z0-9_]*$")

    fun plan(state: ReplayProjectedState): ReplayEntityPlaybackPlanResult {
        val selected = state.entityPoses.values.sortedWith(
            compareBy<ReplayEntityPose> { it.type }.thenBy { it.uuid },
        )

        if (selected.size > MAX_ENTITIES_PER_FRAME) {
            return ReplayEntityPlaybackPlanResult.Failure(
                ConsoleMessages.replayEntityPosesTooMany(selected.size, MAX_ENTITIES_PER_FRAME),
            )
        }

        for (pose in selected) {
            if (!isValidUuid(pose.uuid)) {
                return ReplayEntityPlaybackPlanResult.Failure(
                    ConsoleMessages.replayEntityPoseUuidInvalid(pose.type),
                )
            }
            if (!TYPE_PATTERN.matches(pose.type) || pose.type.length > MAX_TYPE_LENGTH) {
                return ReplayEntityPlaybackPlanResult.Failure(
                    ConsoleMessages.replayEntityPoseTypeInvalid(pose.type),
                )
            }
            if (!isFinite(pose.x) || !isFinite(pose.y) || !isFinite(pose.z) ||
                !isFinite(pose.yaw) || !isFinite(pose.pitch)
            ) {
                return ReplayEntityPlaybackPlanResult.Failure(
                    ConsoleMessages.replayEntityPoseValueInvalid(pose.type),
                )
            }
            if (pose.x !in -MAX_COORDINATE..MAX_COORDINATE ||
                pose.z !in -MAX_COORDINATE..MAX_COORDINATE ||
                pose.y !in MIN_Y..MAX_Y
            ) {
                return ReplayEntityPlaybackPlanResult.Failure(
                    ConsoleMessages.replayEntityPoseCoordinateInvalid(pose.type),
                )
            }
            if (pose.pitch !in MIN_PITCH..MAX_PITCH) {
                return ReplayEntityPlaybackPlanResult.Failure(
                    ConsoleMessages.replayEntityPosePitchInvalid(pose.type),
                )
            }
        }

        return ReplayEntityPlaybackPlanResult.Success(selected)
    }

    fun isValidUuid(value: String): Boolean = try {
        UUID.fromString(value).toString() == value
    } catch (_: IllegalArgumentException) {
        false
    }

    fun isFinite(value: Double): Boolean = !value.isNaN() && !value.isInfinite()

    fun isFinite(value: Float): Boolean = !value.isNaN() && !value.isInfinite()

    private const val MAX_TYPE_LENGTH = 64
}
