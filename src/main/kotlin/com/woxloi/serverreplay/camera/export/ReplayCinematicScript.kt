package com.woxloi.serverreplay.camera.export

import com.woxloi.serverreplay.camera.plan.CameraLimits
import com.woxloi.serverreplay.camera.plan.ReplayCameraPath
import com.woxloi.serverreplay.replay.model.ReplaySnapshotEntry

/** エクスポート対象のシネマティック文書。スナップショット時刻をマーカーとして保持する。 */
data class ReplayCinematicScript(
    val sessionId: String,
    val world: String,
    val durationNanos: Long,
    val path: ReplayCameraPath,
    val markers: List<ReplaySnapshotEntry> = emptyList(),
    val schemaVersion: Int = 1,
) {
    init {
        CameraLimits.requireSafeText(sessionId, "セッション ID")
        CameraLimits.requireSafeText(world, "ワールド名")
        require(durationNanos >= 0) { "シネマティックの長さは 0 以上でなければなりません。" }
        require(schemaVersion == 1) { "サポートされていないシネマティック形式です: $schemaVersion" }
        require(markers.size <= CameraLimits.MAX_MARKERS) {
            "マーカーが上限を超えています: ${markers.size}"
        }
        markers.forEach { marker ->
            require(marker.elapsedNanos >= 0 && marker.sequence >= 0) {
                "マーカーの時刻または連番が不正です。"
            }
            CameraLimits.requireSafeText(marker.snapshot.world, "マーカーのワールド名")
        }
    }
}
