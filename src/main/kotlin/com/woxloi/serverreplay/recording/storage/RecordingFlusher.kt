package com.woxloi.serverreplay.recording.storage

import com.woxloi.serverreplay.recording.session.RecordingBuffer

/**
 * バッファからイベントを取り出し、記録ファイルへ書き出す。
 *
 * 1 回の排水で最大 [batchSize] 件ずつ取り出し、バッファが空になるまで繰り返す。
 * Bukkit API を参照しないため、非同期スレッドから呼び出せる。
 */
class RecordingFlusher(
    private val buffer: RecordingBuffer,
    private val storage: RecordingStorage,
    private val batchSize: Int = 512,
) {

    init {
        require(batchSize > 0) { "排水件数は 1 以上でなければなりません。" }
    }

    /** バッファをすべて排水し、ストリームをフラッシュした件数を返す。 */
    fun flush(): Int {
        var written = 0
        while (true) {
            val events = buffer.drain(batchSize)
            if (events.isEmpty()) break
            storage.append(events)
            written += events.size
        }
        storage.flush()
        return written
    }
}
