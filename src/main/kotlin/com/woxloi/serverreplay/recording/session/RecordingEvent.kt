package com.woxloi.serverreplay.recording.session

/**
 * 記録対象の出来事 1 件を表す不変データ。
 *
 * ライブな Bukkit オブジェクトは保持せず、イベント取得時に変換した値だけを持つ。
 * これにより、非同期の圧縮・保存処理がサーバー API を直接参照せずに済む。
 */
data class RecordingEvent(
    /** セッション内で単調増加する連番。破棄されたイベントも消費する。 */
    val sequence: Long,

    /** 単調時計による記録時刻（ナノ秒）。 */
    val timestampNanos: Long,

    /** イベント種別。例: PLAYER_MOVE。 */
    val type: String,

    /** ワールド名。ワールドに依存しないイベントでは null。 */
    val world: String? = null,

    /** 種別ごとの追加情報。キーと値は文字列に正規化する。 */
    val fields: Map<String, String> = emptyMap(),
) {
    init {
        require(type.isNotBlank()) { "イベント種別は空にできません。" }
        require(sequence >= 0) { "連番は 0 以上でなければなりません。" }
    }
}
