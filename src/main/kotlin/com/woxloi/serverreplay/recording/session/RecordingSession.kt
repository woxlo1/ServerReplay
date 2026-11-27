package com.woxloi.serverreplay.recording.session

/**
 * イベントへ連番と時刻を付与し、バッファへ渡す記録セッション。
 *
 * Bukkit には依存しない。イベント取得側が main スレッドで値を変換し、
 * `record` を呼び出すことを想定している。時計はテストで差し替えられる。
 */
class RecordingSession(
    val id: String,
    private val buffer: RecordingBuffer,
    private val clock: () -> Long = System::nanoTime,
) {

    private var nextSequence = 0L

    var state: RecordingState = RecordingState.IDLE
        private set

    init {
        require(id.isNotBlank()) { "セッション ID は空にできません。" }
    }

    /** 記録を開始する。停止済みセッションの再開も許可する。 */
    fun start() {
        state = RecordingState.RECORDING
    }

    /**
     * イベントを記録する。バッファが満杯の場合は null を返す。
     *
     * 連番は格納成否にかかわらず消費し、欠損を後から検出できるようにする。
     */
    fun record(
        type: String,
        fields: Map<String, String> = emptyMap(),
        world: String? = null,
    ): RecordingEvent? {
        check(state == RecordingState.RECORDING) { "記録中ではありません: $id" }
        val event = RecordingEvent(
            sequence = nextSequence++,
            timestampNanos = clock(),
            type = type,
            world = world,
            fields = fields.toMap(),
        )
        return if (buffer.offer(event)) event else null
    }

    fun stop() {
        check(state == RecordingState.RECORDING) { "記録中ではありません: $id" }
        state = RecordingState.STOPPED
    }

    /** 保存処理へ渡すためのバッファ参照。Bukkit API を含まない不変データのみを扱う。 */
    fun buffer(): RecordingBuffer = buffer

    fun drain(max: Int): List<RecordingEvent> = buffer.drain(max)

    fun bufferedCount(): Int = buffer.size()

    fun droppedEvents(): Long = buffer.droppedEvents()
}
