package com.woxloi.serverreplay.core.config

/** config.yml から読み込んだ設定値。 */
data class ServerReplayConfig(
    val debug: Boolean,

    /** 記録を行うか。デフォルトは false。 */
    val recordingEnabled: Boolean,

    /** メモリ上に保持するイベント数。1 以上。 */
    val recordingBufferCapacity: Int,

    /** スナップショットの取得間隔（tick）。1 以上。 */
    val snapshotIntervalTicks: Int,

    /** 記録をファイルへ保存するか。デフォルトは false。 */
    val storageEnabled: Boolean,

    /** リプレイ再生を有効にするか。デフォルトは false。 */
    val replayEnabled: Boolean,

    /** 再生更新間隔（tick）。1 以上 20 以下。 */
    val replayTickIntervalTicks: Int,

    /** `start` にファイル名を省略した場合に使うファイル名。未設定の場合は null。 */
    val replayDefaultFile: String?,

    /** 読み込む `.srr` ファイルの上限（MiB）。1 以上。 */
    val replayMaxFileSizeMib: Int,

    /** リプレイ開始時に Multiverse-Core の専用ワールドを使うか。デフォルトは false。 */
    val replayWorldEnabled: Boolean,

    /** チャット本文を記録するか。プライバシー保護のため既定は false。 */
    val chatRecordingEnabled: Boolean = false,

    /** `PlayerMoveEvent` から移動サンプルを記録するか。既定は false。 */
    val movementRecordingEnabled: Boolean = false,

    /** 移動サンプルの記録間隔（tick）。1 以上 20 以下。 */
    val movementIntervalTicks: Int = 5,
)

/** 設定の読み込み結果。失敗時には日本語の理由を保持する。 */
sealed class ConfigLoadResult {
    data class Success(val config: ServerReplayConfig) : ConfigLoadResult()

    data class Failure(val reason: String) : ConfigLoadResult()
}
