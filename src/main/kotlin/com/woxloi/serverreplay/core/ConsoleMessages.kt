package com.woxloi.serverreplay.core

/**
 * コンソール向けの日本語メッセージを集約する。
 *
 * ロガーがプラグイン名を出力するため、プレイヤー用 Prefix は付けない。
 */
object ConsoleMessages {
    fun enabling(): String = "プラグインを有効化しています。"

    fun enabled(): String = "プラグインを有効化しました。"

    fun disabled(): String = "プラグインを無効化しました。"

    fun configurationLoaded(debug: Boolean): String =
        "設定を読み込みました（デバッグログ: ${if (debug) "有効" else "無効"}）。"

    fun configReloadFailed(reason: String): String = "設定の再読み込みに失敗しました: $reason"

    fun commandRegistered(): String = "コマンド /serverreplay を登録しました。"

    fun recordingDisabled(): String = "記録は無効です。"

    fun recordingStarted(bufferCapacity: Int): String =
        "記録を開始しました（バッファ容量: $bufferCapacity）。"

    fun recordingStopped(): String = "記録を停止しました。"

    fun snapshotCaptureStarted(intervalTicks: Int): String =
        "スナップショットの取得を開始しました（間隔: $intervalTicks tick）。"

    fun snapshotCaptureStopped(): String = "スナップショットの取得を停止しました。"

    fun recordingStorageStarted(path: String): String =
        "記録ファイルへの保存を開始しました: $path"

    fun recordingStorageDisabled(): String = "記録ファイルへの保存は無効です。"

    fun recordingStorageFlushed(path: String, events: Int): String =
        "記録を一時ファイルへフラッシュしました（イベント数: $events）: $path"

    fun recordingStorageSaved(path: String, events: Long): String =
        "記録を保存しました（イベント数: $events）: $path"

    fun recordingStorageFailed(reason: String): String = "記録の保存に失敗しました: $reason"

    fun moduleInitialized(name: String): String = "モジュールを初期化しました: $name"

    fun moduleShutdown(name: String): String = "モジュールを停止しました: $name"

    fun moduleInitializeFailed(name: String, reason: String): String =
        "モジュールの初期化に失敗しました: $name ($reason)"

    fun moduleShutdownFailed(name: String, reason: String): String =
        "モジュールの停止に失敗しました: $name ($reason)"
}
