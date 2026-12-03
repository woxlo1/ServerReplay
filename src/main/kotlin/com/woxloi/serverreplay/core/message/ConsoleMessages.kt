package com.woxloi.serverreplay.core.message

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

    fun chatRecordingConfigured(enabled: Boolean): String =
        "チャット本文の記録: ${if (enabled) "有効" else "無効"}。"

    fun chatRecordingRejected(reason: String): String = "チャットの記録を拒否しました: $reason"

    fun chatRecordingRejectedReason(): String = "チャット本文が不正です。"

    fun movementRecordingConfigured(enabled: Boolean, intervalTicks: Int): String =
        "プレイヤー移動の記録: ${if (enabled) "有効" else "無効"} / 間隔: $intervalTicks tick。"

    fun movementRecordingRejected(reason: String): String = "プレイヤー移動の記録を拒否しました: $reason"

    fun movementRecordingRejectedReason(): String = "移動サンプルが不正です。"

    fun terrainRecordingConfigured(enabled: Boolean, radius: Int): String =
        "初期地形の記録: ${if (enabled) "有効" else "無効"} / 半径: $radius（${radius * 2}×${radius * 2}）。"

    fun entityMovementRecordingConfigured(enabled: Boolean, intervalTicks: Int): String =
        "エンティティ移動の記録: ${if (enabled) "有効" else "無効"} / 間隔: $intervalTicks tick。"

    fun entityMovementRecordingRejected(reason: String): String =
        "エンティティ移動の記録を拒否しました: $reason"

    fun entityMovementRecordingRejectedReason(): String = "エンティティ移動サンプルが不正です。"

    fun containerRecordingRejected(reason: String): String = "コンテナの記録を拒否しました: $reason"

    fun containerRecordingRejectedReason(): String = "コンテナの内容が不正です。"

    fun recordingStorageFlushed(path: String, events: Int): String =
        "記録を一時ファイルへフラッシュしました（イベント数: $events）: $path"

    fun recordingStorageSaved(path: String, events: Long): String =
        "記録を保存しました（イベント数: $events）: $path"

    fun recordingStorageFailed(reason: String): String = "記録の保存に失敗しました: $reason"

    fun replayDisabled(): String = "リプレイ再生は無効です。"

    fun replayConfigured(enabled: Boolean, intervalTicks: Int, maxFileSizeMib: Int): String =
        "リプレイ設定を読み込みました（有効: ${if (enabled) "有効" else "無効"} / 間隔: $intervalTicks tick / 上限: ${maxFileSizeMib}MiB）。"

    fun replayWorldConfigured(enabled: Boolean): String =
        "リプレイ専用ワールド: ${if (enabled) "有効" else "無効"}。"

    fun replayWorldUnavailable(): String =
        "Multiverse-Core が利用できないため、リプレイ専用ワールドを開始できません。"

    fun replayWorldCreating(worldName: String): String = "リプレイ専用ワールドを作成しています: $worldName"

    fun replayWorldCreated(worldName: String): String = "リプレイ専用ワールドを作成しました: $worldName"

    fun replayWorldCreateFailed(worldName: String, reason: String): String =
        "リプレイ専用ワールドの作成に失敗しました: $worldName ($reason)"

    fun replayWorldEntered(worldName: String, participants: Int): String =
        "リプレイ専用ワールドへ移動しました: $worldName（参加者: $participants 人）"

    fun replayWorldEnterFailed(worldName: String, reason: String): String =
        "リプレイ専用ワールドへの移動に失敗しました: $worldName ($reason)"

    fun replayWorldExited(worldName: String): String = "リプレイ専用ワールドから退出しました: $worldName"

    fun replayWorldExitFailed(worldName: String, reason: String): String =
        "リプレイ専用ワールドからの退出に失敗しました: $worldName ($reason)"

    fun replayWorldDeleted(worldName: String): String = "リプレイ専用ワールドを削除しました: $worldName"

    fun replayWorldDeleteFailed(worldName: String, reason: String): String =
        "リプレイ専用ワールドの削除に失敗しました: $worldName ($reason)"

    fun replayLoadStarted(fileName: String): String = "リプレイの読み込みを開始しました: $fileName"

    fun replayLoaded(fileName: String, events: Int): String =
        "リプレイを読み込みました（イベント数: $events）: $fileName"

    fun replayStarted(fileName: String, intervalTicks: Int): String =
        "リプレイを開始しました（間隔: $intervalTicks tick）: $fileName"

    fun replayResumed(): String = "リプレイを再開しました。"

    fun replayPaused(): String = "リプレイを一時停止しました。"

    fun replayStopped(): String = "リプレイを停止しました。"

    fun replaySeeked(millis: Long): String = "リプレイを ${millis}ms へ移動しました。"

    fun replayTaskStarted(intervalTicks: Int): String =
        "リプレイ更新タスクを開始しました（間隔: $intervalTicks tick）。"

    fun replayTaskStartFailed(reason: String): String = "リプレイ更新タスクの開始に失敗しました: $reason"

    fun replayTaskStopped(): String = "リプレイ更新タスクを停止しました。"

    fun replayNoDefaultFile(): String = "既定のリプレイファイルが設定されていません。"

    fun replayFileTooLarge(fileName: String, maxFileSizeMib: Int): String =
        "リプレイファイルが上限を超えています（上限: ${maxFileSizeMib}MiB）: $fileName"

    fun replayLoadFailed(fileName: String, reason: String): String =
        "リプレイの読み込みに失敗しました: $fileName ($reason)"

    fun replayFailed(reason: String): String = "リプレイの処理に失敗しました: $reason"

    fun replayFrame(elapsedMillis: Long, players: Int, blocks: Int): String =
        "リプレイフレーム（経過: ${elapsedMillis}ms / プレイヤー: $players / ブロック変更: $blocks）。"

    fun replayBlockChangesTooMany(count: Int, max: Int): String =
        "ブロック変更が上限を超えています（変更: $count / 上限: $max）。"

    fun replayBlockPositionInvalid(x: Int, y: Int, z: Int): String =
        "ブロック座標が不正です: ($x, $y, $z)"

    fun replayBlockTypeBlank(): String = "ブロック種別が空です。"

    fun replayBlockTypeTooLong(max: Int): String =
        "ブロック種別が上限を超えています（上限: $max 文字）。"

    fun replayPlaybackFailed(reason: String): String =
        "リプレイのブロック再生に失敗しました: $reason"

    fun replayPlaybackApplied(worldName: String, count: Int): String =
        "リプレイのブロック変更を適用しました: $worldName（変更: $count 件）"

    fun replayPlaybackReset(worldName: String, count: Int): String =
        "リプレイのブロック再生状態を破棄しました: $worldName（変更: $count 件）"

    fun replayPlaybackResetFailed(reason: String): String =
        "リプレイのブロック再生状態の破棄に失敗しました: $reason"

    fun replayPlaybackWrongThread(): String =
        "リプレイのブロック再生はメインスレッドで実行する必要があります。"

    fun replayPlaybackWorldMissing(worldName: String): String =
        "リプレイ専用ワールドが見つかりません: $worldName"

    fun replayPlaybackCoordinateInvalid(x: Int, y: Int, z: Int): String =
        "リプレイ専用ワールドの範囲外座標です: ($x, $y, $z)"

    fun replayPlaybackMaterialInvalid(blockType: String): String =
        "記録されたブロック種別を解決できませんでした: $blockType"

    fun replayPlaybackMaterialNotBlock(blockType: String): String =
        "記録されたブロック種別はブロックではありません: $blockType"

    fun replayPlaybackWriteFailed(worldName: String): String =
        "リプレイ専用ワールドへのブロック書き込みに失敗しました: $worldName"

    fun replayPlayerPosesTooMany(count: Int, max: Int): String =
        "プレイヤー姿勢が上限を超えています（姿勢: $count / 上限: $max）。"

    fun replayPlayerPoseUuidInvalid(name: String): String =
        "記録されたプレイヤー UUID が不正です: $name"

    fun replayPlayerPoseValueInvalid(name: String): String =
        "記録されたプレイヤー姿勢の数値が不正です: $name"

    fun replayPlayerPoseCoordinateInvalid(name: String): String =
        "記録されたプレイヤー座標が範囲外です: $name"

    fun replayPlayerPosePitchInvalid(name: String): String =
        "記録されたプレイヤー視点角度が範囲外です: $name"

    fun replayPlayerPlaybackFailed(reason: String): String =
        "リプレイのプレイヤー再生に失敗しました: $reason"

    fun replayPlayerPlaybackApplied(worldName: String, count: Int): String =
        "リプレイのプレイヤー姿勢を適用しました: $worldName（人数: $count 名）"

    fun replayPlayerPlaybackWrongThread(): String =
        "リプレイのプレイヤー再生はメインスレッドで実行する必要があります。"

    fun replayPlayerPlaybackTeleportFailed(worldName: String): String =
        "リプレイ専用ワールドへのプレイヤー移動に失敗しました: $worldName"

    fun replayEntityPosesTooMany(count: Int, max: Int): String =
        "エンティティ姿勢が上限を超えています（姿勢: $count / 上限: $max）。"

    fun replayEntityPoseUuidInvalid(type: String): String =
        "記録されたエンティティ UUID が不正です: $type"

    fun replayEntityPoseTypeInvalid(type: String): String =
        "記録されたエンティティ種別が不正です: $type"

    fun replayEntityPoseValueInvalid(type: String): String =
        "記録されたエンティティ姿勢の数値が不正です: $type"

    fun replayEntityPoseCoordinateInvalid(type: String): String =
        "記録されたエンティティ座標が範囲外です: $type"

    fun replayEntityPosePitchInvalid(type: String): String =
        "記録されたエンティティ視点角度が範囲外です: $type"

    fun replayEntityPlaybackFailed(reason: String): String =
        "リプレイのエンティティ再生に失敗しました: $reason"

    fun replayEntityPlaybackApplied(worldName: String, count: Int): String =
        "リプレイのエンティティ姿勢を適用しました: $worldName（件数: $count）"

    fun replayEntityPlaybackWrongThread(): String =
        "リプレイのエンティティ再生はメインスレッドで実行する必要があります。"

    fun replayEntitySpawnFailed(worldName: String): String =
        "リプレイ専用ワールドへのエンティティ生成に失敗しました: $worldName"

    fun replayChatInvalid(sequence: Long, reason: String): String =
        "記録されたチャットが不正です（連番: $sequence）: $reason"

    fun replayChatTooMany(count: Int, max: Int): String =
        "チャットが上限を超えています（件数: $count / 上限: $max）。"

    fun replayChatPlaybackFailed(reason: String): String =
        "リプレイのチャット再生に失敗しました: $reason"

    fun replayChatPlaybackApplied(worldName: String, count: Int): String =
        "リプレイのチャットを表示しました: $worldName（送信: $count 回）"

    fun replayChatPlaybackWrongThread(): String =
        "リプレイのチャット再生はメインスレッドで実行する必要があります。"

    fun replayChatSendFailed(worldName: String): String =
        "リプレイ専用ワールドへのチャット送信に失敗しました: $worldName"

    fun replayContainerTooMany(count: Int, max: Int): String =
        "コンテナが上限を超えています（件数: $count / 上限: $max）。"

    fun replayContainerPositionInvalid(x: Int, y: Int, z: Int): String =
        "記録されたコンテナ座標が範囲外です: ($x, $y, $z)"

    fun replayContainerTypeInvalid(type: String): String =
        "記録されたコンテナ種別が不正です: $type"

    fun replayContainerItemInvalid(material: String): String =
        "記録されたコンテナアイテムが不正です: $material"

    fun replayContainerItemsTooMany(count: Int, max: Int): String =
        "コンテナアイテムが上限を超えています（個数: $count / 上限: $max）。"

    fun replayContainerPlaybackFailed(reason: String): String =
        "リプレイのコンテナ再生に失敗しました: $reason"

    fun replayContainerPlaybackApplied(worldName: String, count: Int): String =
        "リプレイのコンテナ初期状態を適用しました: $worldName（件数: $count）"

    fun replayContainerPlaybackWrongThread(): String =
        "リプレイのコンテナ再生はメインスレッドで実行する必要があります。"

    fun replayContainerChangePlaybackFailed(reason: String): String =
        "リプレイのコンテナ変更再生に失敗しました: $reason"

    fun replayContainerChangePlaybackApplied(worldName: String, count: Int): String =
        "リプレイのコンテナ変更を適用しました: $worldName（件数: $count）"

    fun replayContainerWriteFailed(worldName: String): String =
        "リプレイ専用ワールドへのコンテナ書き込みに失敗しました: $worldName"

    fun replayContainerSlotInvalid(slot: Int): String =
        "コンテナのスロットが範囲外です: $slot"

    fun replayContainerMaterialNotItem(material: String): String =
        "記録されたアイテム種別はアイテムではありません: $material"

    fun replayContainerItemMetaInvalid(reason: String): String =
        "記録されたコンテナアイテムのメタデータが不正です: $reason"

    fun replayContainerItemEnchantInvalid(key: String): String =
        "記録されたコンテナアイテムのエンチャントが不正です: $key"

    fun replayContainerItemFlagInvalid(flag: String): String =
        "記録されたコンテナアイテムのフラグが不正です: $flag"

    fun replaySignTooMany(count: Int, max: Int): String =
        "看板が上限を超えています（件数: $count / 上限: $max）。"

    fun replaySignPositionInvalid(x: Int, y: Int, z: Int): String =
        "記録された看板座標が範囲外です: ($x, $y, $z)"

    fun replaySignTypeInvalid(type: String): String =
        "記録された看板種別が不正です: $type"

    fun replaySignLineInvalid(line: Int): String =
        "記録された看板の $line 行目が不正です。"

    fun replaySignInvalid(): String = "記録された看板の行が不正です。"

    fun replaySignLinesTooMany(count: Int, max: Int): String =
        "看板の行数が上限を超えています（行数: $count / 上限: $max）。"

    fun replaySignPlaybackFailed(reason: String): String =
        "リプレイの看板再生に失敗しました: $reason"

    fun replaySignPlaybackApplied(worldName: String, count: Int): String =
        "リプレイの看板初期状態を適用しました: $worldName（件数: $count）"

    fun replaySignPlaybackWrongThread(): String =
        "リプレイの看板再生はメインスレッドで実行する必要があります。"

    fun replaySignWriteFailed(worldName: String): String =
        "リプレイ専用ワールドへの看板書き込みに失敗しました: $worldName"

    fun replayReloadStopped(): String = "設定の再読み込みに伴いリプレイを停止しました。"

    fun replayCorruptReason(): String = "記録形式が不正です。"

    fun replayReadReason(): String = "ファイルを読み込めませんでした。"

    fun replayPathReason(reason: String): String = reason

    fun apiInstallFailed(): String = "Developer API の公開に失敗しました。"

    fun moduleInitialized(name: String): String = "モジュールを初期化しました: $name"

    fun moduleShutdown(name: String): String = "モジュールを停止しました: $name"

    fun moduleInitializeFailed(name: String, reason: String): String =
        "モジュールの初期化に失敗しました: $name ($reason)"

    fun moduleShutdownFailed(name: String, reason: String): String =
        "モジュールの停止に失敗しました: $name ($reason)"
}
