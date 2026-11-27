package com.woxloi.serverreplay.camera.plan

/** 時刻順のカメラフレームを保持する不変な経路。 */
class ReplayCameraPath(source: List<ReplayCameraFrame>) {

    /** 経過時刻と連番の昇順で並んだカメラフレーム。 */
    val frames: List<ReplayCameraFrame> = source.toList()

    init {
        require(frames.isNotEmpty()) { "カメラ経路には 1 件以上のフレームが必要です。" }
        require(frames.size <= CameraLimits.MAX_FRAMES) {
            "カメラフレームが上限を超えています: ${frames.size}"
        }
        for (index in 1 until frames.size) {
            val previous = frames[index - 1]
            val current = frames[index]
            val ordered = current.elapsedNanos > previous.elapsedNanos ||
                (current.elapsedNanos == previous.elapsedNanos && current.sequence > previous.sequence)
            require(ordered) {
                "カメラフレームの順序が不正です: ${previous.sequence} -> ${current.sequence}"
            }
        }
    }

    /** 指定時刻以前で最後のカメラフレーム。先頭より前は null。 */
    fun atOrBefore(elapsedNanos: Long): ReplayCameraFrame? {
        require(elapsedNanos >= 0) { "検査時刻は 0 以上でなければなりません。" }
        var result: ReplayCameraFrame? = null
        for (frame in frames) {
            if (frame.elapsedNanos > elapsedNanos) break
            result = frame
        }
        return result
    }
}
