package com.woxloi.serverreplay.recording.movement

import java.util.UUID

/**
 * プレイヤー移動サンプルの共通検証と補間ルール。
 *
 * 記録境界と再生索引が同じ上限・同じ正規化を使うための server-free な値オブジェクト。
 */
object PlayerMovementLimits {

    const val MAX_COORDINATE = 30_000_000.0
    const val MIN_Y = -64.0
    const val MAX_Y = 319.0
    const val MIN_PITCH = -90.0f
    const val MAX_PITCH = 90.0f
    const val MAX_YAW = 180.0f

    /** 正規化された UUID 文字列を返す。正規 UUID でなければ null。 */
    fun canonicalUuid(value: String): String? = try {
        val parsed = UUID.fromString(value)
        parsed.toString().takeIf { it == value }
    } catch (_: IllegalArgumentException) {
        null
    }

    fun isFinite(value: Double): Boolean = !value.isNaN() && !value.isInfinite()

    fun isFinite(value: Float): Boolean = !value.isNaN() && !value.isInfinite()

    fun isValidCoordinate(x: Double, y: Double, z: Double): Boolean =
        isFinite(x) && isFinite(y) && isFinite(z) &&
            x in -MAX_COORDINATE..MAX_COORDINATE &&
            z in -MAX_COORDINATE..MAX_COORDINATE &&
            y in MIN_Y..MAX_Y

    fun isValidRotation(yaw: Float, pitch: Float): Boolean =
        isFinite(yaw) && isFinite(pitch) && pitch in MIN_PITCH..MAX_PITCH

    /** yaw を -180.0 以上 180.0 未満へ正規化する。有限値が前提。 */
    fun normalizeYaw(value: Float): Float {
        var normalized = value % 360.0f
        if (normalized >= MAX_YAW) normalized -= 360.0f
        if (normalized < -MAX_YAW) normalized += 360.0f
        return normalized
    }

    /** 2 点間を最短角で補間する。両端点は検証済みの有限値が前提。 */
    fun interpolateYaw(from: Float, to: Float, ratio: Float): Float {
        var delta = to - from
        while (delta > MAX_YAW) delta -= 360.0f
        while (delta < -MAX_YAW) delta += 360.0f
        return normalizeYaw(from + delta * ratio)
    }
}
