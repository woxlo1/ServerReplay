package com.woxloi.serverreplay.core

/** config.yml から読み込んだ Phase 0 の設定値。 */
data class ServerReplayConfig(
    val debug: Boolean,
)

/** 設定の読み込み結果。失敗時には日本語の理由を保持する。 */
sealed class ConfigLoadResult {
    data class Success(val config: ServerReplayConfig) : ConfigLoadResult()

    data class Failure(val reason: String) : ConfigLoadResult()
}
