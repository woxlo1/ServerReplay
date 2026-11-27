package com.woxloi.serverreplay.camera.plan

import com.woxloi.serverreplay.replay.playback.ReplayPlayerPlaybackPlanner

/** カメラ経路とエクスポート文書の上限・検証。Bukkit に依存しない。 */
object CameraLimits {

    const val MAX_FRAMES = 256
    const val MAX_MARKERS = 256
    const val MAX_TEXT_LENGTH = 128
    const val MAX_OUTPUT_BYTES = 8 * 1024 * 1024

    private val CONTROL_CHARACTERS = Regex("[\\u0000-\\u001F\\u007F]")

    fun requireSafeText(value: String, label: String) {
        require(
            value.isNotBlank() &&
                value.length <= MAX_TEXT_LENGTH &&
                !CONTROL_CHARACTERS.containsMatchIn(value),
        ) { "$label は空でなく、${MAX_TEXT_LENGTH} 文字以内の安全な文字列でなければなりません。" }
    }

    fun requirePose(x: Double, y: Double, z: Double, yaw: Float, pitch: Float) {
        require(
            java.lang.Double.isFinite(x) &&
                java.lang.Double.isFinite(y) &&
                java.lang.Double.isFinite(z) &&
                java.lang.Float.isFinite(yaw) &&
                java.lang.Float.isFinite(pitch),
        ) { "カメラ姿勢に有限でない値は使用できません。" }
        require(
            x in -ReplayPlayerPlaybackPlanner.MAX_COORDINATE..ReplayPlayerPlaybackPlanner.MAX_COORDINATE &&
                z in -ReplayPlayerPlaybackPlanner.MAX_COORDINATE..ReplayPlayerPlaybackPlanner.MAX_COORDINATE &&
                y in ReplayPlayerPlaybackPlanner.MIN_Y..ReplayPlayerPlaybackPlanner.MAX_Y,
        ) { "カメラ座標が許可範囲を超えています。" }
        require(pitch in ReplayPlayerPlaybackPlanner.MIN_PITCH..ReplayPlayerPlaybackPlanner.MAX_PITCH) {
            "カメラのピッチが許可範囲を超えています。"
        }
    }
}
