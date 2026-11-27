package com.woxloi.serverreplay.recording.session

/** 記録セッションの状態。 */
enum class RecordingState {
    /** 開始前。 */
    IDLE,

    /** 記録中。 */
    RECORDING,

    /** 停止済み。 */
    STOPPED,
}
