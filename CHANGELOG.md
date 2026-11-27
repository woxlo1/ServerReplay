# 変更履歴

このファイルの変更記録は日本語で記述します。コミットメッセージは英語の Conventional Commits 形式を使用します。

## [Unreleased]

### Added

- Phase 0 の Gradle プロジェクト（Groovy DSL、Gradle Wrapper 8.10.2）。
- Java 21 ツールチェーンと Kotlin 2.1.20 の設定。
- Paper 1.21.8 API 依存と `api-version: '1.21.8'` の `plugin.yml`。
- プラグインのエントリーポイント `ServerReplay` とライフサイクル処理。
- 登録順初期化・逆順停止・失敗時ロールバックを持つ `ModuleManager`。
- `ConfigManager` / `ConfigParser` による `config.yml` の型付き読み込みと再読み込み。
- 共通 Prefix、プレイヤー向け日本語メッセージ、コンソール向け日本語ログ。
- `/serverreplay`（別名 `/sr`）の `help` / `reload` / `status` サブコマンド。
- JUnit 5 と kotlin-test による単体テスト環境。
- GitHub Actions（Build / Test）、Issue / PR テンプレート、各種ドキュメント。
- MIT ライセンス（Copyright (c) 2026 woxloi）。
- Phase 1 の初期設計ドキュメント。
- 不変な `RecordingEvent` と、容量超過を記録する上限付き FIFO `RecordingBuffer`。
- `RecordingSession` と `RecordingManager`。連番、時刻、状態遷移、セッション管理を提供する。
- `recording.enabled` と `recording.buffer-capacity` の型付き読み込みと検証（デフォルトは記録無効・容量 8192）。
- Bukkit 非依存の `EventRecorder` と `RecordingListener`（参加・退出・ブロック破壊・ブロック設置）。
- 設定で記録を開始・停止する `RecordingModule` と日本語のコンソールログ。
- 不変な `RecordingSnapshot` / `PlayerSnapshot` と `SnapshotRecorder`（`SNAPSHOT` イベントとして記録）。
- `BukkitSnapshotSource` と `SnapshotTask` による定期取得（`recording.snapshot-interval-ticks`、既定 100 tick）。
- 独自バイナリ形式 v1（`.srr`）のライター／リーダー、CRC32 による破損検出、読み込み時の形式検証。
- `RecordingStorage` / `RecordingFlusher`。一時ファイルへの書き出しと atomic move による完成ファイル公開。
- `recording.storage-enabled` 設定（既定 `false`）。有効時は 10 秒ごとの非同期フラッシュと停止時の完成処理。
- 保存処理の開始・一時フラッシュ・完了・失敗の日本語コンソールログ。
- `verifyJarContents`。Kotlin runtime が成果物へ同梱されていることを検証する。
- Paper 1.21.8 でのスモーク検証記録（有効化・保存・コマンド・約 39 秒間の稼働・参加／ブロック破壊／退出・権限拒否）。
- Phase 2 の初期設計ドキュメント（対象範囲、データ契約、検証方針、対象外）。
- `RecordingSnapshot.fromFields`：`toFields()` で平坦化したフィールドから不変スナップショットを復元。
- `ReplayFileLoader` / `ReplayTimeline`：`.srr` から開始時刻・終了時刻・期間を導出するサーバー不要の読み込み経路。
- `ReplayState` / `ReplayCursor`：注入された経過時刻だけに依存する再生位置と状態遷移。
- Phase 2 初期スライスの単体テスト 22 件（合計 86 件）。
- Phase 2 スナップショット索引の設計ドキュメント。
- `ReplaySnapshotEntry`：経過時刻・連番・復元済みスナップショットの不変な組。
- `ReplaySnapshotIndex`：`SNAPSHOT` イベントから指定時刻以前の最新スナップショットを検索。
- スナップショット索引の単体テスト 8 件（合計 94 件）。
- Phase 2 再生セッションの設計ドキュメント。
- `ReplayFrame`：経過時刻、その時刻までに新たに再生すべきイベント、その時点のスナップショットの不変な組。
- `ReplaySession`：タイムライン・カーソル・スナップショット索引を統合し、注入された時刻からフレームを生成。
- 再生セッションの単体テスト 7 件（合計 101 件）。
- Phase 2 状態投影の設計ドキュメント。
- `ReplayBlockPosition` / `ReplayProjectedState`：ブロック座標と投影状態の不変データ。
- `ReplayStateProjector`：スナップショットへ参加・退出・ブロック配置／破壊イベントを適用するサーバー不要の変換処理。
- `ReplaySession.stateAt(elapsedNanos)`：最新スナップショット以降のイベントを適用した状態を返す。
- 状態投影の単体テスト 8 件（合計 109 件）。
- `/serverreplay` 引数なし実行の回帰テスト 1 件（合計 110 件）。
- `ReplayPaths`：利用者指定のファイル名を検証し、記録ディレクトリ配下へ解決するサーバー不要のパス検証。
- `ReplayPaths` の単体テスト 3 件（合計 113 件）。
- `ReplayRunner`：注入された単調時計で `ReplaySession` を駆動し、開始・一時停止・停止・シークとオーバーフロー拒否を提供。
- `ReplayRunner` の単体テスト 8 件（合計 121 件）。
- `replay.*` 設定の型付き読み込みと検証、`config.yml` の安全側の既定値。
- リプレイ再生のプレイヤー向け・コンソール向け日本語メッセージ。
- 設定とメッセージの単体テスト 6 件（合計 127 件）。
- `ReplayService`：非同期読み込み、メインスレッド完了、再生更新タスク、一時停止・再開・停止・シーク、設定再読み込み時の停止。
- `ReplayScheduler` / `BukkitReplayScheduler`：スケジューラの境界と Bukkit 実装。
- `ReplayModule`：モジュールライフサイクルへの接続。`replay.enabled: false` ではタスクを登録しない。
- `/sr replay <status|start|pause|stop|seek>`：`serverreplay.status` / `serverreplay.replay` の権限チェック付き。
- service 8 件とコマンド 6 件のサーバー不要テスト（当時合計 141 件）。PR #26 の回帰テスト追加後は合計 143 件。
- Paper 1.21.8 build 60 によるリプレイコマンドのスモーク記録（初期 status、start、pause、seek、再開、stop、不正パス拒否、ワールド非改変）。
- `ReplayBlockPlaybackPlanner` / `ReplayPlaybackTarget` / `BukkitReplayPlaybackTarget`：検証済みのブロック変更をリプレイ専用ワールドへ適用。Paper 1.21.8 + Multiverse-Core 5.8.2 のスモークで配置 / 破壊と元ワールド非改変を確認。
- `ReplayPlayerPose` / `ReplayPlayerPlaybackPlanner` / `applyPlayers`：スナップショット由来の参加者姿勢だけを検証し、専用ワールドへ適用する第一段。サーバー不要テストのみで、Paper スモークは未実施。
- `EntitySnapshot` / `RecordingSnapshot.entities`：v1 形式の `SNAPSHOT` フィールドにプレイヤー以外のエンティティ姿勢を最大 128 体まで追加。旧レコードは空のエンティティ列として読み込む。
- `ReplayEntityPose` / `ReplayEntityPlaybackPlanner` / `applyEntities`：スナップショット由来のエンティティ姿勢だけを検証し、専用ワールド内で生成・更新・削除する第一段。サーバー不要テストのみで、Paper スモークは未実施。
- `TerrainBlockSnapshot` / `RecordingSnapshot.terrain`：参加者足元の 8×8（最大 64 ブロック）を v1 形式の `SNAPSHOT` フィールドへ追加。旧レコードは空の地形として読み込む。
- `ReplayProjectedState.initialTerrain`：スナップショットの局所地形をイベント変更より先に適用し、同じ座標はイベントで上書きする第一段。サーバー不要テストのみで、Paper スモークは未実施。
- ブロック再生、プレイヤー姿勢再生、エンティティ姿勢再生、初期地形再生のテスト追加により、合計 206 件のテストが成功。
- `recording.chat-enabled`：チャット本文の記録は既定で無効。有効時だけ `PLAYER_CHAT` を記録し、非同期イベントから main スレッドへ移送。
- `ReplayChatMessage` / `ReplayChatPlaybackPlanner` / `applyChat`：対象ワールドのチャットだけを検証し、専用ワールド内のプレイヤーへ日本語で表示する第一段。
- チャット記録・再生のテスト追加により、合計 216 件のテストが成功。
- `ContainerSnapshot` / `ContainerItemSnapshot`：初期地形パッチ内のコンテナをスロット・種別・個数だけ記録する v1 形式の `SNAPSHOT` フィールド。旧レコードは空のコンテナ列として読み込む。
- `ReplayContainerState` / `ReplayContainerPlaybackPlanner` / `applyContainers`：同じ座標のブロック変更を外し、検証済みのコンテナ初期内容をリプレイ専用ワールドへ適用する第一段。サーバー不要テストのみで、Paper スモークは未実施。
- コンテナ記録・再生のテスト追加により、合計 228 件のテストが成功。
- `SignSnapshot` / `RecordingSnapshot.signs`：初期地形パッチの床面上にある看板 4 行を記録する v1 形式の `SNAPSHOT` フィールド。旧レコードは空の看板列として読み込む。
- `ReplaySignState` / `ReplaySignPlaybackPlanner` / `applySigns`：同じ座標のブロック変更を外し、公開 Bukkit API で看板 4 行をリプレイ専用ワールドへ適用する第一段。サーバー不要テストのみで、Paper スモークは未実施。
- 看板記録・再生のテスト追加により、合計 242 件のテストが成功。
- `EventRecorder.containerChange` / `CONTAINER_CHANGE`：click / drag / close 後のコンテナ内容をスロット・種別・個数だけ記録する v1 互換イベント（最大 8 座標 / 128 アイテム）。
- `ReplayContainerChangePlaybackPlanner` / `applyContainerChanges`：座標ごとの最新内容を検証し、同じ座標のブロック変更を外して専用ワールドへ全スロット置換で適用（サーバー不要テスト済み、Paper スモーク未実施）。
- コンテナ操作イベントのテスト追加により、合計 255 件のテストが成功。
- `com.woxloi.serverreplay.debugger`：`ReplayEventTrace` / `ReplayTraceEntry` がタイムライン全体を `ReplayTimeline.relativeNanos` 由来の経過時刻付きで保持し、指定時刻以前と範囲を照会（最大 10,000 件、照会 256 件）。
- `ReplayBreakpoint` / `ReplayInspector` / `ReplayInspection`：種別・ワールド・連番の条件で現在イベントを検出し、`ReplaySession.stateAt` を使ってカーソルを動かさずに任意時刻を検査（ブレークポイント最大 32 件）。
- `DebuggerLimits`：空文字、制御文字、128 文字超の文字列と各種上限超過を拒否する共通検証。
- デバッガーコアのテスト 18 件を追加し、当時合計 273 件のテストが成功。
- `/sr debug <file> <millis> [type] [world] [sequence]`：`serverreplay.status` 権限、明示ファイル名の安全な解決、`ReplayFileLoader` による読み込み、`ReplayBreakpoint` による条件検出と日本語応答。
- `DebugSessionSource` / `DebugSessionResult` / `ReplayFileDebugSessionSource`：生の入力パスを渡さず、解決済みパスだけを開き、パス拒否と読み込み失敗を分類する境界。
- デバッガーコマンド接続のテスト 12 件を追加し、合計 285 件のテストが成功。UI、タイムトラベル操作、実サーバー検証は未実施。
- `com.woxloi.serverreplay.camera`：`CameraLimits` / `ReplayCameraFrame` / `ReplayCameraPath` / `ReplayCameraPlanner` がスナップショット姿勢から決定論的なカメラ経路を構築（既定 1000ms 間隔、最大 256 フレーム）。
- `ReplayCinematicScript` / `ReplayCinematicExporter`：セッション、経路、スナップショットマーカーを依存追加なしの LF テキスト `.camera.txt` へ変換（マーカー最大 256 件、出力 8 MiB）。
- `ReplayExportPaths` / `ReplayExportWriter`：固定拡張子と記録ディレクトリ外・外部リンク拒否でエクスポート先を検証し、一時ファイル経由で書き出す。
- カメラ／シネマティック／エクスポートのテスト 16 件を追加し、当時合計 301 件のテストが成功。
- `/sr export <file> [focus] [interval-millis]`：`serverreplay.status` 権限、保存済み `.srr` の明示指定、既定 1000ms のサンプリング、追跡対象と間隔の指定、日本語応答を追加。`ReplayService` の公開契約は変更していない。
- `CameraSessionSource` / `CameraSessionResult` / `ReplayFileCameraSessionSource`：入力ファイルのパス拒否と読み込み失敗を分類する境界。
- `CinematicExportTarget` / `ReplayFileCinematicExportTarget`：検証済み `.camera.txt` への書き込み境界。内部例外の本文は利用者へ渡さない。
- コマンド接続のテスト 15 件を追加し、当時合計 316 件のテストが成功。UI、実カメラ、レンダリング、動画・画像出力、比較、インポート、実サーバー検証は未実施。
- `com.woxloi.serverreplay.analytics`：`AnalyticsLimits` / `ReplayParticipantStats` / `ReplayBlockStats` / `ReplayHeatmapCell` / `ReplayAnalyticsReport` / `ReplayAnalyticsAnalyzer` が記録済みイベントから参加者統計、ブロック統計、ヒートマップを決定的に導く。
- `com.woxloi.serverreplay.combat`：`ReplayCombatEventContract` / `ReplayCombatAnalyzer` / `ReplayCombatResult` が将来のコンバット契約だけを解釈し、現行 recorder の記録では `Unavailable` を返す。実記録ありや実装済みのコンバット解析は主張しない。
- `com.woxloi.serverreplay.search`：`ReplaySearchQuery` / `ReplaySearchEngine` / `ReplaySearchResult` が経過時刻、種別、参加者、ワールド、全文で上限付き検索を行い、再生カーソルを変更しない。
- 解析 6、コンバット 3、検索 5 件のサーバー不要テストを追加し、合計 330 件のテストが成功。
- `/sr stats <file> [cell-size]` と `/sr search <file> <text> [limit]`：`serverreplay.status` 権限、保存済み `.srr` の明示指定、引数検証、日本語応答を追加。`ReplayService` の公開契約は変更していない。
- `AnalyticsSessionSource` / `AnalyticsSessionResult` / `ReplayFileAnalyticsSessionSource`：正規化済みパスだけを開き、パス拒否と読み込み失敗を分類する境界。検索文字列の `§` と制御文字を拒否し、内部例外の本文を利用者へ渡さない。
- コマンド接続のテスト 21 件を追加し、合計 351 件のテストが成功。UI、コンバット実記録、SQLite インデックス、実サーバー検証は未実施。
- `com.woxloi.serverreplay.api`：`ApiVersion` / `ServerReplayApi` / `CustomEvent` / `CustomEventAck` / `ServerReplayApiProvider` が公開契約、検証済み不変値、fail-closed の取得口を提供（API バージョン 1.0.0）。
- `DefaultServerReplayApi` / `SessionCustomEventSink`：内部実装を公開せず、カスタムイベントを `CUSTOM:<pluginId>:<type>` として既存記録セッションへ委譲。容量超過、記録停止、セッション不在を結果コードで返す。
- `ApiModule`：`ServerReplay` の初期化時に公開 API を一度だけインストールし、停止時に同一インスタンスだけを解除。二重インストールは日本語の固定メッセージで失敗とし、既存実装を壊さない。
- `RecordingModule.activeSession()` / `isRecordingActive()`：記録セッションの有無と状態を公開 API 側へ渡す内部境界を追加。
- 接続段階のサーバー不要テスト 6 件を追加し、合計 374 件のテストが成功。他プラグインからの呼び出し、実サーバー検証は未実施。
- `recording.integrity`：`RecordingIntegrity.write` / `verify` が記録ファイルの SHA-256 マニフェストを atomic move で書き出し、サイズとダイジェストの完全一致を検証。4 行固定、4096 バイト上限、厳密 UTF-8、固定ファイル名、実パスの記録ディレクトリ確認を適用。
- `ManifestWriteResult` / `IntegrityVerification`：内部例外の本文を利用者へ渡さない理由コードを返す。認証付き改ざん検証ではなく、破損・部分書き換えの検出のみを目的とする。
- 整合性マニフェストのサーバー不要テスト 12 件を追加し、合計 386 件のテストが成功。記録フロー・コマンド・UI への接続と実サーバー検証は未実施。
- `integration`：`ServerId` がサーバー ID を英数字・`-`・`_` の 1〜64 文字に制限し、`ServerRecordingLayout` が `recordsRoot/<serverId>/<fileName>` を安全に解決。既存の `ReplayPaths` へ最終解決を委譲し、記録ルート外・通常ファイルのディレクトリ化を拒否。
- サーバー別レイアウトのサーバー不要テスト 10 件を追加し、合計 396 件のテストが成功。ディレクトリ作成、Bukkit 接続、既存記録フローの変更、サーバー間同期は未実施。
- `recording.catalog`：`RecordingCatalog.list` が固定形式の `.srr` だけをファイル名昇順・最大 1024 件で一覧し、`RecordingEntry` にファイル名・サイズ・マニフェスト有無だけを保持。
- 再帰探索とシンボリックリンク追跡を行わず、各候補を `ReplayPaths` で解決。上限超過時は辞書順の先頭部分と `truncated` を返す。
- 記録一覧のサーバー不要テスト 9 件を追加し、合計 405 件のテストが成功。ダイジェスト検証、ページング、コマンド／UI 接続は未実施。
- `command.list`：`RecordingCatalogSource` / `DirectoryRecordingCatalogSource` が `recording.catalog` を `/sr list` へ接続。`serverreplay.status` 権限、引数拒否、空一覧、ファイル名・サイズ・マニフェスト有無の表示、上限超過時の省略件数、失敗種別ごとの日本語メッセージを追加。
- `plugin.yml` の使用法と README のコマンド表へ `/sr list` を追加。`/sr list` 接続 7 件を含む合計 412 件のテストが成功。ページング、サーバー別絞り込み、ダイジェスト検証、UI 接続、実サーバー検証は未実施。
- `integration`：`ServerRecordingLayout.resolveDirectory` と `ServerRecordingDirectoryResult` を追加し、サーバー ID だけから安全なディレクトリを解決。ファイルパス解決と同じ検証を共有する。
- `recording.catalog`：`RecordingCatalog.list(recordsDirectory, serverId)` がサーバー別ディレクトリだけを一覧し、`InvalidServerId` / `PathRejected` を理由コードとして返す。
- サーバー別一覧コアの追加テスト 8 件を含む合計 420 件のテストが成功。コマンドのサーバー ID 引数、ページング、ダイジェスト検証、UI 接続、実サーバー検証は未実施。
- `/sr list [server-id] [page]`：サーバー ID 引数と 20 件／ページ・最大 52 ページのページングを接続。単一の数値引数はページ番号、数値のサーバー ID はページの明示を要求。範囲外ページ、不正 ID、不正ページ、引数過多、コアの失敗理由を日本語で分類。
- `DirectoryRecordingCatalogSourceTest` と更新した `ListSubcommandTest` を含む追加 15 件のテストが成功（合計 428 件）。ダイジェスト検証、UI 接続、実サーバー検証は未実施。

### Fixed

- 成果物に Kotlin runtime が同梱されておらず、実サーバーで `NoClassDefFoundError` が発生していた問題。
- `ConfigManager` が `recording.storage-enabled` をパーサーへ渡しておらず、保存が常に無効になっていた問題。
- 引数なしで `/serverreplay` を実行した際に `copyOfRange` の範囲外エラーでクラッシュする問題。
- `replay.enabled: true` でも起動直後の `/sr replay status` が「無効」を返していた問題。モジュール初期化時に設定を状態へ反映する。

### Not implemented

- Zstandard 圧縮、SQLite インデックス、チャンク分割、認証付き改ざん検証（簡易 SHA-256 マニフェストは追加済み）。
- 全ワールド再構築、連続的なプレイヤー／エンティティ移動の記録・補間、エンティティ AI / NBT / 生成・削除イベント、チャット整形・チャンネル・完全な NBT、完全なインベントリ履歴、看板の装飾・裏面、デバッガーの UI 接続とタイムトラベル操作、解析／検索の UI 接続、コンバットイベントの実記録、エンティティ統計、カメラ UI 接続、実カメラ、レンダリング、動画・画像出力、比較、インポート、Developer API の拡張領域、マルチサーバー同期と共有ストレージ（サーバー ID 検証と記録レイアウト解決の基盤は追加済み）。ブロックの Paper スモークと静的なプレイヤー／エンティティ姿勢・局所地形・チャット・コンテナ・看板・コンテナ操作イベント・デバッガーコアと `/sr debug`・カメラ／シネマティック／エクスポートコア・`/sr export`・解析／検索コアと `/sr stats` / `/sr search`、Developer API コアとプラグイン接続のサーバー不要テストは限定検証であり、一般提供やサポートティアを意味しない。
