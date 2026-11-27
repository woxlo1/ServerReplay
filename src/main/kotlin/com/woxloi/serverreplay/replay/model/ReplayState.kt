package com.woxloi.serverreplay.replay.model

/** 再生カーソルの状態。 */
enum class ReplayState {
    /** 再生位置が先頭より前で、まだ再生を開始していない状態。 */
    IDLE,

    /** 時刻の進行に合わせてイベントを抽出できる状態。 */
    PLAYING,

    /** 再生位置を保持して停止している状態。 */
    PAUSED,

    /** 末尾イベントまで進み、それ以上進めない状態。 */
    ENDED,
}
