package com.woxloi.serverreplay.recording.session

/**
 * 記録セッションの生成と参照を管理する。
 *
 * 現時点ではメモリ上のみで、セッションの永続化は行わない。
 */
class RecordingManager(private val bufferCapacity: Int = DEFAULT_BUFFER_CAPACITY) {

    private val lock = Any()
    private val sessions = LinkedHashMap<String, RecordingSession>()

    init {
        require(bufferCapacity > 0) { "バッファ容量は 1 以上でなければなりません。" }
    }

    /** 新しいセッションを開始する。同じ ID は再利用しない。 */
    fun start(id: String): RecordingSession = synchronized(lock) {
        require(id.isNotBlank()) { "セッション ID は空にできません。" }
        require(!sessions.containsKey(id)) { "セッションが既に存在します: $id" }

        val session = RecordingSession(id, RecordingBuffer(bufferCapacity))
        session.start()
        sessions[id] = session
        session
    }

    fun get(id: String): RecordingSession? = synchronized(lock) { sessions[id] }

    /** セッションを停止する。存在しない ID は拒否する。 */
    fun stop(id: String) {
        synchronized(lock) {
            val session = sessions[id] ?: throw IllegalArgumentException("セッションが見つかりません: $id")
            session.stop()
        }
    }

    fun ids(): List<String> = synchronized(lock) { sessions.keys.toList() }

    private companion object {
        const val DEFAULT_BUFFER_CAPACITY = 8192
    }
}
