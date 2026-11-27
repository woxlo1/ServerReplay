package com.woxloi.serverreplay.camera.plan

/** スナップショット由来の静的なカメラ位置 1 件。補間や実カメラは含まない。 */
class ReplayCameraFrame(
    val elapsedNanos: Long,
    val sequence: Long,
    val x: Double,
    val y: Double,
    val z: Double,
    val yaw: Float,
    val pitch: Float,
    val targetUuid: String,
    val targetName: String?,
    val targetType: String?,
    val world: String,
) {
    init {
        require(elapsedNanos >= 0) { "カメラフレームの経過時刻は 0 以上でなければなりません。" }
        require(sequence >= 0) { "カメラフレームの連番は 0 以上でなければなりません。" }
        CameraLimits.requirePose(x, y, z, yaw, pitch)
        CameraLimits.requireSafeText(targetUuid, "追跡対象 UUID")
        targetName?.let { CameraLimits.requireSafeText(it, "追跡対象名") }
        targetType?.let { CameraLimits.requireSafeText(it, "追跡対象種別") }
        CameraLimits.requireSafeText(world, "ワールド名")
    }
}
