package com.woxloi.serverreplay.core.message

import com.woxloi.serverreplay.replay.model.ReplayState

/**
 * プレイヤー向けの日本語メッセージを集約する。
 *
 * 通常メッセージには共通 Prefix を付ける。ヘルプは専用の区切り線を使用するため、
 * 各行に Prefix を付けない。
 */
object Messages {
    fun configReloaded(): String = withPrefix("設定を再読み込みしました。")

    fun configReloadFailed(reason: String): String = withPrefix("設定の再読み込みに失敗しました: $reason")

    fun helpHeader(): String = ServerReplayPrefix.HELP_SEPARATOR

    fun helpFooter(): String = ServerReplayPrefix.HELP_SEPARATOR

    fun helpLine(label: String, usage: String): String =
        if (usage.isBlank()) "/$label" else "/$label $usage"

    fun noPermission(): String = withPrefix("このコマンドを実行する権限がありません。")

    fun unknownCommand(input: String): String = withPrefix("不明なコマンドです: $input")

    fun status(version: String, modules: String, debug: String): String =
        withPrefix("バージョン: $version / 有効なモジュール: $modules / デバッグログ: $debug")

    fun replayDisabled(): String = withPrefix("リプレイ再生は無効です。")

    fun replayStatus(state: ReplayState, elapsedMillis: Long, fileName: String?): String =
        withPrefix("リプレイ: ${replayStateLabel(state)} / 経過: ${elapsedMillis}ms / ファイル: ${fileName ?: "なし"}")

    fun replayLoadingStatus(fileName: String): String =
        withPrefix("リプレイ: 読み込み中 / ファイル: $fileName")

    fun replayFailedStatus(): String = withPrefix("リプレイ: 失敗")

    fun replayLoading(fileName: String): String = withPrefix("リプレイを読み込んでいます: $fileName")

    fun replayStarted(fileName: String): String = withPrefix("リプレイを開始しました: $fileName")

    fun replayStartedInWorld(fileName: String, worldName: String): String =
        withPrefix("リプレイを開始しました: $fileName / ワールド: $worldName")

    fun replayWorldUnavailable(): String = withPrefix("リプレイ専用ワールドを利用できません。")

    fun replayWorldCreationFailed(): String = withPrefix("リプレイ専用ワールドを作成できませんでした。")

    fun replayWorldEnterFailed(): String = withPrefix("リプレイ専用ワールドへ移動できませんでした。")

    fun replayWorldCleanupFailed(): String =
        withPrefix("リプレイ専用ワールドを削除できませんでした。コンソールを確認してください。")

    fun replayPaused(): String = withPrefix("リプレイを一時停止しました。")

    fun replayStopped(): String = withPrefix("リプレイを停止しました。")

    fun replayResumed(): String = withPrefix("リプレイを再開しました。")

    fun replaySeeked(millis: Long): String = withPrefix("リプレイを ${millis}ms へ移動しました。")

    fun replayNoDefaultFile(): String =
        withPrefix("既定のリプレイファイルが設定されていないため、ファイル名を指定してください。")

    fun replayFileTooLarge(maxMib: Int): String =
        withPrefix("リプレイファイルが大きすぎます（上限: ${maxMib}MiB）。")

    fun replayInvalidArgument(reason: String): String = withPrefix("引数が不正です: $reason")

    fun replayFailed(reason: String): String = withPrefix("リプレイの処理に失敗しました: $reason")

    fun replayPlaybackFailed(): String =
        withPrefix("リプレイの再生に失敗しました。コンソールを確認してください。")

    /** 再生チャットの表示行。発言者と本文は検証済みの catalog 文字列だけを取る。 */
    fun replayChatLine(player: String, message: String): String =
        withPrefix("リプレイチャット [$player] $message")

    fun replayAlreadyPlaying(): String = withPrefix("リプレイはすでに再生中です。")

    fun replayLoadingInProgress(): String = withPrefix("リプレイを読み込み中です。")

    fun replayNotPlaying(): String = withPrefix("再生中のリプレイはありません。")

    fun replayNotLoaded(): String = withPrefix("読み込まれたリプレイはありません。")

    fun replayPathRejected(reason: String): String = withPrefix("リプレイファイルを指定できません: $reason")

    fun replayCorruptFile(): String = withPrefix("リプレイファイルが破損しているため再生できません。")

    fun replayReadFailed(): String = withPrefix("リプレイファイルを読み込めませんでした。")

    fun replaySeekArgument(): String = withPrefix("seek には 0 以上のミリ秒を指定してください。")

    fun replaySeekOverflow(): String = withPrefix("指定した時刻が大きすぎます。")

    fun replayResumeFailed(): String = withPrefix("再生を再開できませんでした。")

    fun replaySeekFailed(): String = withPrefix("再生時刻を変更できませんでした。")

    fun debugUnavailable(): String = withPrefix("デバッグ機能を利用できません。")

    fun debugLoadFailed(): String = withPrefix("デバッグ対象のリプレイを読み込めませんでした。")

    fun debugPathRejected(): String = withPrefix("デバッグ対象のファイルを指定できません。")

    fun debugInvalidArgument(reason: String): String = withPrefix("デバッグの引数が不正です: $reason")

    fun debugInspectionHeader(fileName: String, millis: Long): String =
        withPrefix("デバッグ検査 [$fileName] ${millis}ms")

    fun debugCurrentEvent(sequence: Long, type: String, world: String?): String =
        withPrefix("現在イベント: #$sequence $type / ${world ?: "ワールドなし"}")

    fun debugNoCurrentEvent(): String = withPrefix("現在イベント: なし")

    fun debugProjectedState(playerCount: Int, snapshotMillis: Long): String =
        withPrefix("投影状態: 参加者 ${playerCount} 人 / スナップショット ${snapshotMillis}ms")

    fun debugNoProjectedState(): String = withPrefix("投影状態: なし")

    fun debugMatchedBreakpoints(count: Int): String = withPrefix("一致ブレークポイント: $count 件")

    fun exportUnavailable(): String = withPrefix("カメラエクスポート機能を利用できません。")

    fun exportLoadFailed(): String = withPrefix("エクスポート対象のリプレイを読み込めませんでした。")

    fun exportPathRejected(): String = withPrefix("エクスポート対象のファイルを指定できません。")

    fun exportInvalidArgument(reason: String): String = withPrefix("エクスポートの引数が不正です: $reason")

    fun exportFailed(): String = withPrefix("カメラエクスポートに失敗しました。")

    fun exportCompleted(
        inputFileName: String,
        outputFileName: String,
        frameCount: Int,
        markerCount: Int,
    ): String = withPrefix(
        "カメラエクスポート完了: $inputFileName -> $outputFileName / " +
            "フレーム $frameCount 件 / マーカー $markerCount 件",
    )

    fun statsUnavailable(): String = withPrefix("解析機能を利用できません。")

    fun statsLoadFailed(): String = withPrefix("解析対象のリプレイを読み込めませんでした。")

    fun statsPathRejected(): String = withPrefix("解析対象のファイルを指定できません。")

    fun statsInvalidArgument(reason: String): String = withPrefix("解析の引数が不正です: $reason")

    fun statsFailed(): String = withPrefix("リプレイの解析に失敗しました。")

    fun statsHeader(fileName: String, cellSize: Int, sourceCount: Int, recognizedCount: Int): String =
        withPrefix("解析結果 [$fileName] / セル $cellSize / 全イベント $sourceCount 件 / 認識 $recognizedCount 件")

    fun statsParticipantSummary(count: Int, overflow: Int): String =
        withPrefix("参加者: 表示 $count 件 / 追加 $overflow 件")

    fun statsParticipant(
        player: String,
        joins: Int,
        quits: Int,
        chats: Int,
        blocksBroken: Int,
        blocksPlaced: Int,
        containerChanges: Int,
        total: Int,
    ): String = withPrefix(
        "$player: 合計 $total / 参加 $joins / 退出 $quits / チャット $chats / " +
            "破壊 $blocksBroken / 設置 $blocksPlaced / コンテナ $containerChanges",
    )

    fun statsNoParticipants(): String = withPrefix("参加者: なし")

    fun statsBlockSummary(count: Int, overflow: Int): String =
        withPrefix("ブロック種別: 表示 $count 件 / 追加 $overflow 件")

    fun statsBlock(blockType: String, broken: Int, placed: Int): String =
        withPrefix("$blockType: 破壊 $broken / 設置 $placed")

    fun statsNoBlocks(): String = withPrefix("ブロック種別: なし")

    fun statsHeatmapSummary(count: Int, overflow: Int): String =
        withPrefix("ヒートマップ: 表示 $count 件 / 追加 $overflow 件")

    fun statsHeatmapCell(
        world: String,
        cellX: Int,
        cellY: Int,
        cellZ: Int,
        broken: Int,
        placed: Int,
    ): String = withPrefix("$world ($cellX, $cellY, $cellZ): 破壊 $broken / 設置 $placed")

    fun statsNoHeatmap(): String = withPrefix("ヒートマップ: なし")

    fun statsInvalidFields(count: Int): String = withPrefix("不正なフィールド: $count 件")

    fun statsCombatUnavailable(): String = withPrefix("コンバット記録: なし")

    fun statsCombatSummary(damageEvents: Int, deathEvents: Int, participants: Int): String =
        withPrefix("コンバット記録: ダメージ $damageEvents 件 / 死亡 $deathEvents 件 / 参加者 $participants 人")

    fun searchUnavailable(): String = withPrefix("検索機能を利用できません。")

    fun searchLoadFailed(): String = withPrefix("検索対象のリプレイを読み込めませんでした。")

    fun searchPathRejected(): String = withPrefix("検索対象のファイルを指定できません。")

    fun searchInvalidArgument(reason: String): String = withPrefix("検索の引数が不正です: $reason")

    fun searchFailed(): String = withPrefix("リプレイの検索に失敗しました。")

    fun searchHeader(
        fileName: String,
        text: String,
        scanned: Int,
        matched: Int,
        truncated: Boolean,
    ): String = withPrefix(
        "検索結果 [$fileName] / 文字列 $text / 走査 $scanned 件 / 一致 $matched 件 / " +
            "上限超過 ${if (truncated) "あり" else "なし"}",
    )

    fun searchNoHits(): String = withPrefix("一致したイベント: なし")

    fun searchHit(
        millis: Long,
        sequence: Long,
        type: String,
        world: String?,
        player: String?,
    ): String = withPrefix("${millis}ms / #$sequence / $type / ${world ?: "ワールドなし"} / ${player ?: "プレイヤーなし"}")

    fun searchOmitted(count: Int): String = withPrefix("表示を省略した一致: $count 件")

    fun listUnavailable(): String = withPrefix("記録一覧を利用できません。")

    fun listMissing(): String = withPrefix("記録ディレクトリが見つかりません。")

    fun listFailed(): String = withPrefix("記録一覧を取得できませんでした。")

    fun listInvalidServerId(): String = withPrefix("サーバー ID が不正です。")

    fun listPathRejected(): String = withPrefix("記録ディレクトリを指定できません。")

    fun listInvalidArgument(reason: String): String = withPrefix("一覧の引数が不正です: $reason")

    fun listEmpty(serverId: String? = null): String =
        withPrefix("保存済みの記録: なし${listServerScope(serverId)}")

    fun listEmptyPage(page: Int, serverId: String? = null): String =
        withPrefix("指定したページの記録: なし / ページ $page${listServerScope(serverId)}")

    fun listHeader(count: Int, truncated: Boolean, serverId: String?, page: Int): String =
        withPrefix(
            "保存済みの記録: $count 件 / ページ $page / 上限超過 ${if (truncated) "あり" else "なし"}" +
           listServerScope(serverId),
        )

    fun listEntry(fileName: String, sizeBytes: Long, manifestPresent: Boolean): String =
        withPrefix("$fileName / ${sizeBytes}バイト / マニフェスト: ${if (manifestPresent) "あり" else "なし"}")

    private fun listServerScope(serverId: String?): String =
        if (serverId == null) "" else " / サーバー $serverId"

    private fun replayStateLabel(state: ReplayState): String = when (state) {
        ReplayState.IDLE -> "未再生"
        ReplayState.PLAYING -> "再生中"
        ReplayState.PAUSED -> "一時停止"
        ReplayState.ENDED -> "終了"
    }

    private fun withPrefix(body: String): String = ServerReplayPrefix.LEGACY + body
}
