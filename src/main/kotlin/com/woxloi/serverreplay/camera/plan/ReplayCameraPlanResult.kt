package com.woxloi.serverreplay.camera.plan

/** カメラ経路の構築結果。理由は例外文ではなく結果型で保持する。 */
sealed class ReplayCameraPlanResult {
    data class Success(val path: ReplayCameraPath) : ReplayCameraPlanResult()

    data class Failure(val reason: String) : ReplayCameraPlanResult()
}
