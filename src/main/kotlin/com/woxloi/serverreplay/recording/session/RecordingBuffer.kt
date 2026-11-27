package com.woxloi.serverreplay.recording.session

/**
 * 上限付きの FIFO バッファ。
 *
 * 容量を超えたイベントは破棄し、破棄件数を明示的に記録する。
 * 追加と取り出しをロックで守り、main スレッドからの記録と別スレッドからの
 * 取り出しが同時に発生しても順序と件数が壊れないようにする。
 */
class RecordingBuffer(private val capacity: Int) {

    private val lock = Any()
    private val events = ArrayDeque<RecordingEvent>()
    private var dropped = 0L

    init {
        require(capacity > 0) { "バッファ容量は 1 以上でなければなりません。" }
    }

    /** イベントを末尾へ追加する。容量超過の場合は破棄して false を返す。 */
    fun offer(event: RecordingEvent): Boolean = synchronized(lock) {
        if (events.size >= capacity) {
            dropped += 1
            false
        } else {
            events.addLast(event)
            true
        }
    }

    /** FIFO 順に最大 max 件を取り出す。 */
    fun drain(max: Int): List<RecordingEvent> = synchronized(lock) {
        require(max > 0) { "取り出し件数は 1 以上でなければなりません。" }
        val count = minOf(max, events.size)
        List(count) { events.removeFirst() }
    }

    fun size(): Int = synchronized(lock) { events.size }

    fun droppedEvents(): Long = synchronized(lock) { dropped }

    fun isEmpty(): Boolean = synchronized(lock) { events.isEmpty() }
}
