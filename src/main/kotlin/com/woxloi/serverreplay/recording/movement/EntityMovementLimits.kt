package com.woxloi.serverreplay.recording.movement

/**
 * エンティティ移動サンプルの共通検証と補間ルール。
 *
 * 座標・回転・UUID の扱いは [PlayerMovementLimits] と同じ上限を使い、
 * 種別名だけをエンティティ側で検証する server-free な値オブジェクト。
 */
object EntityMovementLimits {

    const val MAX_TYPE_LENGTH = 64

    private val TYPE_PATTERN = Regex("^[A-Z][A-Z0-9_]*$")

    fun canonicalUuid(value: String): String? = PlayerMovementLimits.canonicalUuid(value)

    fun isValidType(value: String): Boolean =
        value.length <= MAX_TYPE_LENGTH && TYPE_PATTERN.matches(value)

    fun isFinite(value: Double): Boolean = PlayerMovementLimits.isFinite(value)

    fun isFinite(value: Float): Boolean = PlayerMovementLimits.isFinite(value)

    fun isValidCoordinate(x: Double, y: Double, z: Double): Boolean =
        PlayerMovementLimits.isValidCoordinate(x, y, z)

    fun isValidRotation(yaw: Float, pitch: Float): Boolean =
        PlayerMovementLimits.isValidRotation(yaw, pitch)

    fun normalizeYaw(value: Float): Float = PlayerMovementLimits.normalizeYaw(value)

    fun interpolateYaw(from: Float, to: Float, ratio: Float): Float =
        PlayerMovementLimits.interpolateYaw(from, to, ratio)
}
