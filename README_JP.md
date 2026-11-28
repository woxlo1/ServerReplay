# ServerReplay（日本語版）

## 概要

ServerReplay は Minecraft サーバー内の出来事を記録し、再生し、調査し、解析し、再構築するためのプラグインです。単なるリプレイプラグインではなく、デバッグ・開発支援・分析を含むプラットフォームを目標としています。

対象環境は Minecraft 1.21.8 / Paper / Java 21 です。他のバージョンやサーバー実装は、検証されるまで対応を主張しません。

## 実装状況

Phase 0（プロジェクト基盤）、Phase 1（Recording Foundation）の基盤・設定・イベント取得・スナップショット・バイナリ形式 v1 の読み書き・バッファからファイルへの保存、Phase 2（Basic Replay）のサーバー不要なコア（タイムライン、再生カーソル、スナップショット時刻索引、再生セッション、状態投影）に加え、Bukkit 側の再生 service / モジュール / `/sr replay` コマンドが実装されています。Paper 1.21.8 + Multiverse-Core 5.8.2 のスモークでは、status/log 操作、不正パス拒否、停止時のタスク解除、隔離ワールドの作成 / 削除に加え、記録済みブロックの配置 / 破壊が隔離ワールドへ実際に適用され、元ワールドが不変であることを確認しました（[エビデンス](docs/PHASE2_BLOCK_PLAYBACK_EVIDENCE.md)）。スナップショット由来の参加者姿勢をリプレイ専用ワールドへ適用する第一段はサーバー不要テストのみで実装済みで、Paper スモークは未実施です。スナップショット由来のエンティティ姿勢を専用ワールドへ生成・更新する第一段もサーバー不要テストのみで実装済みです。参加者足元の 8×8 だけを記録して専用ワールドへ先に適用する初期地形の第一段もサーバー不要テストのみで実装済みです。`recording.terrain-enabled`（既定 true）と `recording.terrain-radius`（既定 4、1〜4）で取得の有無と半径を設定できる第二段も追加済みで、記録形式 v1 の最大 64 ブロック契約は維持しています。チャット本文は `recording.chat-enabled: true` のときだけ記録し、リプレイ専用ワールドの参加者へ日本語の行として表示する第一段もサーバー不要テストのみで実装済みです。初期地形パッチ内のコンテナ、初期地形の床面上にある看板 4 行、コンテナ操作後の確定内容もサーバー不要テストのみで記録・適用する第一段を実装済みです。プレイヤーの連続移動は `PLAYER_MOVE` イベントの記録と直前／直後サンプルによる時刻補間をサーバー不要コアとして追加し、`ReplaySession.stateAt` の姿勢へ反映しました。`recording.movement-enabled` / `recording.movement-interval-ticks` の opt-in 設定と `PlayerMoveEvent` の間引き接続も追加済みです（実サーバー発火と実ワールド適用は未検証）。エンティティの連続移動も `ENTITY_MOVE` の記録・時刻補間と、`recording.entity-movement-enabled` / `recording.entity-movement-interval-ticks` の opt-in 設定、Paper `EntityMoveEvent` の UUID 単位間引き接続を追加しました。補間はスナップショットに存在するエンティティの姿勢へ反映し、実サーバー発火と実ワールド適用は未検証です。Phase 3 のデバッガーコア（イベントトレース、ブレークポイント、Inspector）もサーバー不要テストのみで実装済みです。`/sr debug <file> <millis> [type] [world] [sequence]` から保存済みファイルを明示指定して任意時刻を検査できる第一段もサーバー不要テストのみで実装済みです。Phase 6 のカメラ経路・`.camera.txt` エクスポートと `/sr export <file> [focus] [interval-millis]`、Phase 5 の参加者／ブロック統計・ヒートマップ・上限付き検索と `/sr stats <file> [cell-size]` / `/sr search <file> <text> [limit]` も接続済みです。コンバットは将来契約のみを定義し、現行 recorder にイベントが無いため記録なしを返します。Phase 7 の Developer API は公開契約・不変値・記録セッションへの変換コアに加え、`ServerReplay` のライフサイクルへの `ApiModule` 接続を追加済みです（サーバー不要テストのみ）。Phase 8 の第一段として、記録ファイルの SHA-256 マニフェスト書き出しと完全一致検証を `recording.integrity` に追加済みです（非認証・記録フロー未接続・サーバー不要テストのみ）。第二段として、サーバー ID 検証とサーバー別記録レイアウトの安全な解決を `integration` に追加済みです（Bukkit／記録フロー未接続・サーバー不要テストのみ）。第三段として、保存済み `.srr` の上限付き一覧を `recording.catalog` に追加し、`/sr list` から参照できるようにしました（ダイジェスト検証・UI 未接続・サーバー不要テストのみ）。第四段として `/sr list` 接続、第五段としてサーバー別一覧コア、第六段として `/sr list` のサーバー ID 引数と 20 件／ページのページング（最大 52 ページ）を追加済みです（サーバー不要テストのみ、実サーバー未検証）。第七段として `recording.chunk` に形式 v1 のイベント単位分割、固定一覧、SHA-256 検証を追加済みです。続いて検証済みチャンクを形式 v1 の 1 ファイルへ再結合するコアを追加しました（記録／再生接続は未実装、サーバー不要テストのみ）。第九段として、`recording.compression` に Zstandard 圧縮コンテナ（`SRZSTD01` + バージョン 1 + 展開後サイズ + SHA-256）の圧縮・検証付き展開コアを追加しました（サーバー不要テストのみ、自動圧縮・記録／再生接続・実サーバーは未検証）。連続的なプレイヤー／エンティティ移動、AI、完全な NBT、完全なインベントリ履歴、全ワールド再構築、看板の装飾・裏面、E2E、一般提供は主張しません。


### 実装済み

- Gradle Wrapper（Groovy DSL、Gradle 8.10.2）
- Kotlin 2.1.20 / Java 21 ツールチェーン
- Paper 1.21.8 API 依存（`compileOnly`）
- `ServerReplay` メインクラス、`onEnable` / `onDisable`
- `ModuleManager`、`ServerReplayModule`、`ConfigurationModule`、`CommandModule`、`RecordingModule`
- `PluginLogger`、`ConsoleMessages`、`ServerReplayPrefix`、`Messages`
- `ConfigManager`、`ConfigParser`、`ServerReplayConfig`
- `/serverreplay` / `/sr` と `help` / `reload` / `status` / `replay` サブコマンド
- `plugin.yml`、`config.yml`、JUnit 5 による単体テスト
- GitHub Actions（Build / Test）、Issue / PR テンプレート、MIT ライセンス

Phase 1 で実装済みのもの:

- `RecordingEvent`：連番、時刻、種別、ワールド名、追加情報を持つ不変データ
- `RecordingBuffer`：上限付き FIFO、容量超過時の破棄件数記録
- `RecordingSession`：連番付与、時刻付与、開始・停止状態
- `RecordingManager`：セッションの生成・取得・停止
- `EventRecorder`：Bukkit 非依存の変換層（参加・退出・ブロック破壊・ブロック設置）
- `RecordingListener`：Bukkit イベントの取得。ブロック操作はキャンセル済みを無視
- `RecordingModule`：設定で有効な場合のみ記録を開始し、停止時にリスナーを解除
- `recording.enabled` / `recording.buffer-capacity` / `recording.snapshot-interval-ticks` / `recording.movement-enabled` / `recording.movement-interval-ticks` / `recording.terrain-enabled` / `recording.terrain-radius` の型付き読み込みと検証（既定は記録無効・容量 8192・間隔 100 tick・移動記録無効・移動間隔 5 tick・地形記録有効・半径 4）
- `RecordingSnapshot` / `PlayerSnapshot`：ワールド時刻・天候・プレイヤー姿勢の不変データ
- `SnapshotRecorder` / `SnapshotTask`：`SNAPSHOT` イベントとして平坦化して記録
- `BukkitSnapshotSource`：main スレッドでサーバー状態を読み取り不変データへ変換
- `RecordingFormat` / `FormatCodec` / `RecordingFileWriter` / `RecordingFileReader`：拡張子 `.srr` の独自バイナリ形式 v1 を読み書きし、CRC32 で破損を検出
- `RecordingStorage` / `RecordingFlusher`：一時ファイルへ書き出し、完成時に atomic move で公開
- `RecordingModule`：`recording.storage-enabled: true` のとき 10 秒ごとに非同期フラッシュし、停止時にファイルを完成させる

記録とファイル保存は既定で無効です。両方を有効にした場合のみ、イベントは
`plugins/ServerReplay/records/server.srr` へ保存されます。
ライター、リーダー、保存処理はサーバーなしの単体テストで検証済みです。
Paper 1.21.8 build 60 のスモークでは、プラグイン有効化、`SNAPSHOT` イベント 10 件、
`server.srr` の保存とリーダーによる読み戻し、正常停止を確認しました。
Paper サーバー上ではコンソールからの `help` / `status` / `reload` / 不正サブコマンドと、
約 39 秒間の稼働中のスナップショット蓄積も確認しました。
一時ボットによる参加・ブロック破壊・退出も記録され、
`PLAYER_JOIN` / `BLOCK_BREAK` / `PLAYER_QUIT` を読み戻せることを確認しました。
非 op プレイヤーでは `help` が表示され、`status` と `reload` が
`このコマンドを実行する権限がありません。` で拒否されることも確認しました。

Phase 2 で実装済みのもの（サーバー不要テスト済み、Paper スモークで status/log 操作とブロック配置／破壊の実適用を確認）:

- `RecordingSnapshot.fromFields`：`toFields()` で平坦化したフィールドから不変スナップショットを復元
- `ReplayFileLoader`：保存済み `.srr` をサーバーなしで読み込み、タイムラインへ変換
- `ReplayTimeline`：先頭・末尾イベントから開始時刻、終了時刻、期間を導出。イベント列を defensive copy で保持
- `ReplayState` / `ReplayCursor`：注入された経過時刻だけに依存する再生位置と状態遷移
- `ReplaySnapshotEntry` / `ReplaySnapshotIndex`：`SNAPSHOT` イベントから指定時刻以前の最新スナップショットを検索（同刻は連番が後のものを採用）
- `ReplayFrame`：経過時刻、その時刻までに新たに再生すべきイベント、その時点のスナップショットの不変データ
- `ReplaySession`：タイムライン・カーソル・スナップショット索引を統合し、注入された時刻からフレームを生成
- `ReplayStateProjector`：スナップショットへ参加・退出・ブロック配置／破壊を適用した状態を導出。`ReplaySession.stateAt()` から取得可能
- `ReplayPlayerPose` / `ReplayPlayerPlaybackPlanner`：スナップショット由来の参加者姿勢だけを検証し、決定的な順序で計画（サーバー不要テスト済み、Paper スモーク未実施）
- `applyPlayers`：参加者がリプレイ専用ワールドにいる場合だけ Bukkit 公開 API で姿勢を適用（Paper スモーク未実施）
- `EntitySnapshot`：スナップショットにプレイヤー以外のエンティティ姿勢を追加する v1 互換のキー（最大 128 体）
- `ReplayEntityPose` / `ReplayEntityPlaybackPlanner`：エンティティ姿勢だけを検証し、種別と UUID の昇順で計画（サーバー不要テスト済み、Paper スモーク未実施）
- `applyEntities`：専用ワールド内だけでエンティティを生成・更新し、reset で削除（Paper スモーク未実施）
- `EventRecorder.entityMove`：検証済みの `ENTITY_MOVE` を v1 互換の平坦フィールドとして記録（opt-in）
- `ReplayEntityMovementIndex`：不正サンプルを個別除外し、個体 1024 件・全体 8192 件の上限で時刻補間
- `RecordingListener.onEntityMove`：Paper `EntityMoveEvent` を opt-in で接続し、プレイヤー重複を避けて UUID 単位に間引き（実サーバー未検証）
- `TerrainBlockSnapshot`：参加者足元の 8×8 を v1 互換の `SNAPSHOT` フィールドへ追加（最大 64 ブロック）
- `ReplayProjectedState.initialTerrain`：初期地形をイベント変更より先に適用し、同じ座標はイベントで上書き（サーバー不要テスト済み、Paper スモーク未実施）
- `TerrainPatchSettings`：有効フラグと半径（1〜4、既定 4）から決定的な床面座標を計算し、範囲外と非有限起点を除外（サーバー不要テスト済み）
- `recording.chat-enabled`：チャット本文の記録は既定で無効。有効時のみ `PLAYER_CHAT` を記録し、非同期イベントから main スレッドへ移送
- `recording.movement-enabled` / `recording.movement-interval-ticks`：移動記録は既定で無効。有効時のみ `PlayerMoveEvent` を UUID 単位で間引きし、`PLAYER_MOVE` を記録（間隔 1〜20 tick）
- `PlayerMoveThrottle`：直前の採用 tick だけを保持し、間隔未満・同じ tick・後退時刻を拒否。追跡 UUID は既定 256 件（最大 1024）、退出時に破棄
- `RecordingListener.onPlayerMove`：Bukkit オブジェクトを値へ変換してから `EventRecorder.playerMove` へ渡し、不正値は日本語コンソール警告へ落とす（実サーバー発火未検証）
- `ReplayChatMessage` / `ReplayChatPlaybackPlanner` / `applyChat`：対象ワールドのチャットだけを検証し、専用ワールド内のプレイヤーへ日本語で表示（サーバー不要テスト済み、Paper スモーク未実施）
- `ContainerSnapshot` / `ContainerItemSnapshot`：初期地形内のコンテナをスロット・種別・個数だけ記録する v1 互換のキー（最大 8 コンテナ / 128 アイテム）
- `ReplayContainerState` / `ReplayContainerPlaybackPlanner` / `applyContainers`：同じ座標のブロック変更を外し、検証済みのコンテナ初期内容を専用ワールドへ適用（サーバー不要テスト済み、Paper スモーク未実施）
- `EventRecorder.containerChange` / `CONTAINER_CHANGE`：click / drag / close 後のコンテナ内容をスロット・種別・個数だけ記録（最大 8 座標 / 128 アイテム）
- `ReplayContainerChangePlaybackPlanner` / `applyContainerChanges`：座標ごとの最新内容を検証し、専用ワールドへ全スロット置換で適用（サーバー不要テスト済み、Paper スモーク未実施）
- `SignSnapshot`：初期地形の床面上にある看板の 4 行を記録する v1 互換のキー（最大 8 看板 / 32 行）
- `ReplaySignState` / `ReplaySignPlaybackPlanner` / `applySigns`：同じ座標のブロック変更を外し、公開 API で看板 4 行を専用ワールドへ適用（サーバー不要テスト済み、Paper スモーク未実施）
- `ReplayPaths`：利用者指定のファイル名を検証し、記録ディレクトリ配下へ解決
- `ReplayRunner`：注入された単調時計でセッションを進め、一時停止・停止・シークを管理
- `ReplayBlockPlaybackPlanner`：累積ブロック変更を検証し、決定論的な適用計画へ変換
- `ReplayPlaybackTarget` / `NoOpReplayPlaybackTarget`：ブロック適用の port と安全な既定実装
- `BukkitReplayPlaybackTarget`：公開 Bukkit API のみでリプレイ専用ワールドへブロックを適用
- `replay.*` 設定の型付き検証と、リプレイ用の日本語メッセージ
- `ReplayService` / `ReplayScheduler`：非同期読み込み、メインスレッドでの完了反映、再生更新タスク、一時停止・再開・停止・シーク、ブロック適用と清扫
- `ReplayModule`：設定に応じた初期化と、停止時・再読み込み時のタスク解除
- `/sr replay <status|start|pause|stop|seek>`：権限チェック付きの再生操作
- 当時全 242 件のテストが成功。Paper 1.21.8 build 60 で op ボットによる `/sr replay` の状態操作とワールド非改変をスモーク確認し、Paper 1.21.8 + Multiverse-Core 5.8.2 でブロック配置／破壊の実適用を確認（PR #11 / #13 / #15 / #18、引数なしコマンド修正、PR #26 の初期 status 修正を含む）

### Phase 3 のデバッガー（サーバー不要テスト済み、`/sr debug` 接続済み、UI 未接続）

- `ReplayEventTrace` / `ReplayTraceEntry`：`ReplayTimeline.relativeNanos` 由来の経過時刻で全イベントを保持し、指定時刻以前と範囲を照会（トレース最大 10,000 件、照会 256 件）
- `ReplayBreakpoint`：種別・ワールド・連番の一致条件。複数指定時はすべて一致が必要（最大 32 件）
- `ReplayInspector` / `ReplayInspection`：現在イベント、投影状態、一致ブレークポイントを任意時刻から取得。検査してもカーソルは動かない
- `DebuggerLimits`：空文字、制御文字、上限超過を拒否する共通検証（文字列 128 文字）
- `/sr debug`：保存済みファイルを安全に解決して読み込み、任意時刻の現在イベント・投影状態・一致ブレークポイントを日本語で表示（`serverreplay.status` 権限）
- デバッガーの 30 件を含む全 285 件のテストが成功

### Phase 6 のカメラ／シネマティック／エクスポート（サーバー不要テスト済み、`/sr export` 接続済み、UI 未接続）

- `ReplayCameraPlanner` / `ReplayCameraPath`：スナップショット姿勢から既定 1000ms 間隔でカメラフレームを構築し、指定時刻以前のフレームを照会（最大 256 件）
- `ReplayCinematicScript` / `ReplayCinematicExporter`：セッション、経路、スナップショットマーカーを決定論的な LF テキストへ変換（マーカー最大 256 件、出力 8 MiB）
- `ReplayExportPaths` / `ReplayExportWriter`：記録ディレクトリ直下の検証済み `.camera.txt` だけへ一時ファイル経由で書き出し
- `/sr export <file> [focus] [interval-millis]`：保存済み `.srr` を明示指定し、`serverreplay.status` 権限でカメラ経路を生成して日本語応答（`ReplayService` は変更しない）
- コマンド接続 15 件を含む当時合計 316 件のテストが成功

### Phase 5 の解析／コンバット／ヒートマップ／検索（サーバー不要テスト済み、`/sr stats` / `/sr search` 接続済み、UI 未接続）

- `ReplayAnalyticsAnalyzer`：記録済みの参加・チャット・ブロック・コンテナ操作から参加者統計、ブロック統計、ヒートマップを導く（参加者 256、ブロック種別 256、セル 1024 件）
- `ReplayCombatAnalyzer`：将来契約のダメージ・死亡イベントだけを解釈し、現行記録では `Unavailable` を返す（実記録ありと主張しない）
- `ReplaySearchEngine`：経過時刻、種別、参加者、ワールド、全文で絞り、上限付きの結果と `truncated` を返す（既定 32、最大 128 件）
- `/sr stats <file> [cell-size]`：保存済み `.srr` を明示指定し、`serverreplay.status` 権限で統計・ヒートマップを日本語表示（表示は各セクション 5 件まで）
- `/sr search <file> <text> [limit]`：同じ権限で上限付き検索を行い、`§` と制御文字を拒否（表示 5 件、残りは省略件数）
- `AnalyticsSessionSource` / `ReplayFileAnalyticsSessionSource`：正規化済みパスだけを開き、パス拒否と読み込み失敗を分類
- コマンド接続 21 件を含む合計 351 件のテストが成功

### Phase 7 の Developer API（コアと `ApiModule` 接続済み、サーバー不要テストのみ）

- `ServerReplayApi` / `CustomEvent` / `CustomEventAck`：Bukkit 型を含まない公開契約と検証済み不変値（API バージョン 1.0.0）
- `ServerReplayApiProvider.get()`：プラグイン有効時にインストールされ、停止後や未インストール時は `UnavailableServerReplayApi` を返す
- `SessionCustomEventSink`：内部種別を `CUSTOM:<pluginId>:<type>` として名前空間を分け、既存記録セッションへ委譲
- `ApiModule`：初期化時に一度だけ公開し、停止時に同一インスタンスだけを解除（二重インストールは失敗）
- 追加 23 件のサーバー不要テストで合計 374 件が成功

### Phase 8 の高度ストレージ基盤（サーバー不要テスト済み、`/sr list` 接続済み、UI 未接続）

- `recording.integrity`：記録ファイルの SHA-256 マニフェストを 4 行固定・4096 バイト上限で書き出し、サイズとダイジェストの完全一致を検証（非認証・記録フロー未接続）
- `integration`：サーバー ID を英数字・`-`・`_` の 1〜64 文字に制限し、`recordsRoot/<serverId>/<fileName>` を既存の `ReplayPaths` で安全に解決（Bukkit／記録フロー未接続）
- `recording.catalog`：固定形式の `.srr` だけをファイル名昇順・最大 1024 件で一覧し、ファイル名・サイズ・マニフェスト有無だけを返す。省略可能なサーバー ID で `recordsRoot/<serverId>` だけを一覧可能
- `/sr list [server-id] [page]`：`serverreplay.status` 権限で保存済み記録を表示（20 件／ページ、最大 52 ページ）。単一の数値引数はページ番号、数値のサーバー ID はページを明示
- サーバー別一覧コアの追加 8 件を含む合計 420 件のテストが成功
- `/sr list` のサーバー ID 引数とページングを接続し、15 件の追加テスト（合計 428 件）が成功
- `recording.chunk`：形式 v1 のイベント単位分割、固定一覧 `<base>.chunks.txt`、SHA-256 検証に加え、検証済みチャンクの再結合を追加。再結合は 7 件の追加テスト（合計 446 件）で検証。記録／再生接続は未実装
- `recording.compression`：Zstandard 圧縮コンテナの圧縮・検証付き展開を追加。9 件の追加テスト（合計 455 件）で検証。自動圧縮・記録／再生接続・実サーバーは未検証
- `recording.index`：未圧縮の形式 v1 `.srr` から固定名 `recordings.db` の SQLite インデックスを再構築し、イベント本文を上限付きで検索。10 件の追加テスト（合計 465 件）で検証。自動再構築・記録フロー／`/sr` コマンド／UI 接続・圧縮済みファイルのインデックス化・実サーバーは未実装／未検証
- `recording.share`：共有ディレクトリ経由で固定名 `shared-recordings.txt` の一覧を作成し、厳密 UTF-8・SHA-256・上限を検証してから上書きせずに取り込み。10 件の追加テスト（当時合計 475 件）で検証。ネットワーク転送／認証／暗号化／自動同期／記録フロー／コマンド／UI 接続・実サーバーは未実装／未検証

### Phase 2 プレイヤー連続移動（設定・Bukkit 接続込み）

- `EventRecorder.playerMove`：`PLAYER_MOVE` を v1 互換の平坦フィールドとして記録。UUID 正規形、有限値、座標・pitch 範囲を境界で検証
- `recording.movement-enabled` / `recording.movement-interval-ticks`：既定は無効・5 tick。有効時だけ `PlayerMoveEvent` を間引きして記録
- `PlayerMovementLimits`：記録境界と再生索引で共通の検証・yaw 正規化・最短角補間ルール
- `PlayerMoveThrottle`：UUID ごとの最終採用 tick を保持し、間隔未満・同一 tick・後退時刻を拒否。追跡上限は既定 256 UUID（最大 1024）、退出時に破棄
- `RecordingListener.onPlayerMove`：有効時だけ位置と回転を数値へ変換して `EventRecorder` へ渡す。不正値は日本語コンソール警告へ落とす
- `ReplayPlayerMovementIndex`：経過時刻と連番でソートし、不正サンプルを除外。1 プレイヤー 2048 件・全体 16,384 件の上限で古いサンプルから破棄
- `ReplaySession.stateAt`：投影状態の姿勢を補間結果へ差し替え。サンプルが無い時刻はスナップショット姿勢を使う
- 8 件の新規テスト（専用実行 23 件、全体ビルド 495 件、0 failures / 0 errors / 0 skipped）で検証
- 実サーバー上での `PlayerMoveEvent` 発火、補間姿勢の実ワールド適用、実 Paper、Bukkit mock、ブラウザ、E2E、フル統合スイート、in-game コマンド、実サーバー CI、サポートティアは未検証
- 詳細は [プレイヤー連続移動設計](docs/PHASE2_PLAYER_MOVEMENT_DESIGN.md) を参照

### 全パイプライン統合検証（サーバー不要）

- 固定 `.srr` fixture から `EventRecorder` / `SnapshotRecorder`、`RecordingSession` / `RecordingBuffer`、`RecordingStorage`、`ReplayFileLoader`、`ReplaySession` / `ReplayTimeline`、`ReplayStateProjector`、実 planner、`ReplayService`、fake 適用 port までを 4 件のテストで接続検証
- ファイル全体の SHA-256、5 フレームへの分割、ブロック／コンテナ／コンテナ操作／看板／プレイヤー／エンティティ／チャットの適用、自然終了時の `reset` / `exit` / `delete`、破損ファイルの失敗閉じ、不正入力の記録境界拒否を確認
- 全体ビルドは `BUILD SUCCESSFUL`、`verifyJarContents` 成功、現在のツリーでは XML 73 ファイル / 495 tests / 0 failures / 0 errors / 0 skipped（連続移動コアと設定・間引き接続追加後）
- 実 Paper、Bukkit mock、他プラグイン実呼び出し、ブラウザ、E2E、フル統合スイート、in-game コマンド、実サーバー CI、サポートティアは未検証
- 詳細は [全パイプライン統合検証設計](docs/FULL_PIPELINE_INTEGRATION_DESIGN.md) を参照

詳細は [基本再生設計](docs/PHASE2_DESIGN.md)、[スナップショット索引設計](docs/PHASE2_SNAPSHOT_INDEX.md)、[再生セッション設計](docs/PHASE2_SESSION_DESIGN.md)、[状態投影設計](docs/PHASE2_PROJECTION_DESIGN.md)、[ブロック再生設計](docs/PHASE2_BLOCK_PLAYBACK_DESIGN.md)、[ブロック再生スモークエビデンス](docs/PHASE2_BLOCK_PLAYBACK_EVIDENCE.md)、[プレイヤー姿勢再生設計](docs/PHASE2_PLAYER_PLAYBACK_DESIGN.md)、[プレイヤー連続移動設計](docs/PHASE2_PLAYER_MOVEMENT_DESIGN.md)、[エンティティ姿勢再生設計](docs/PHASE2_ENTITY_PLAYBACK_DESIGN.md)、[初期地形再生設計](docs/PHASE2_INITIAL_TERRAIN_DESIGN.md)、[初期地形設定・取得境界設計](docs/PHASE2_INITIAL_TERRAIN_CONFIG_DESIGN.md)、[チャット記録・再生設計](docs/PHASE2_CHAT_PLAYBACK_DESIGN.md)、[コンテナ記録・再生設計](docs/PHASE2_CONTAINER_PLAYBACK_DESIGN.md)、[コンテナ操作イベント設計](docs/PHASE2_CONTAINER_EVENT_DESIGN.md)、[看板テキスト記録・再生設計](docs/PHASE2_SIGN_PLAYBACK_DESIGN.md)、[デバッガーコア設計](docs/PHASE3_DEBUGGER_CORE_DESIGN.md)、[カメラ／シネマティック／エクスポート設計](docs/PHASE6_CAMERA_EXPORT_DESIGN.md)、[解析／コンバット／ヒートマップ／検索設計](docs/PHASE5_ANALYTICS_SEARCH_DESIGN.md)、[Developer API](docs/API.md)、[Phase 7 Developer API 設計](docs/PHASE7_DEVELOPER_API_DESIGN.md)、[全パイプライン統合検証設計](docs/FULL_PIPELINE_INTEGRATION_DESIGN.md) を参照してください。

### 未実装

Zstandard 圧縮の自動化・記録フロー接続、SQLite インデックスの自動再構築・記録フロー／`/sr` コマンド／UI 接続・圧縮済み `.srr.zst` のインデックス化、認証付き改ざん検証（簡易 SHA-256 マニフェストと固定一覧の検証は追加済み）、プレイヤー連続移動の実サーバー上での `PlayerMoveEvent` 発火／補間姿勢の実ワールド適用（記録・時刻補間・opt-in 設定・間引きリスナーは追加済み）、プレイヤー / エンティティの実再生、チャット整形・チャンネル・完全な NBT・完全なインベントリ履歴・看板装飾／裏面の再生、スナップショット時点の完全な初期地形再現、デバッガーの UI 接続とタイムトラベル操作、ワールド再構築、解析／検索の UI 接続、コンバットイベントの実記録、エンティティ統計、カメラ UI 接続、実カメラ、レンダリング、動画・画像出力、比較、インポート、Developer API の拡張領域、マルチサーバー同期と共有ストレージ（サーバー ID 検証、上限付き一覧、共有ディレクトリ経由の固定一覧作成・検証・上書きしない取り込みコアは追加済み）。タイムラインと再生カーソルはコアとして実装済みで、ブロック再生は隔離ワールドへの配置／破壊 2 件の Paper スモークで確認した第一段にとどまります。`/sr replay` は状態表示と日本語応答に限定されます。

これらは後続フェーズの計画であり、現時点では利用できません。

## ディレクトリ構成

```text
ServerReplay/
├── .github/                  # CI、Issue / PR テンプレート
├── docs/                     # 設計・開発ドキュメント
├── gradle/wrapper/           # Gradle Wrapper
├── src/main/kotlin/          # Kotlin ソース
│   └── com/woxloi/serverreplay/
│       ├── ServerReplay.kt   # エントリーポイント
│       ├── core/             # ライフサイクル・設定・ログ・メッセージ
│       └── command/          # コマンドルーティング
├── src/main/resources/       # plugin.yml / config.yml
└── src/test/kotlin/          # 単体テスト
```

Phase 0 では、空のパッケージや意味のないプレースホルダークラスは作成していません。
`recording/`、`recording/format/`、`recording/storage/` は Phase 1 で、`replay/` は Phase 2 の初期スライスで、それぞれ実装を追加した時点で作成しました。
`debugger/` は Phase 3 のコア追加時に作成済みです。`camera/` は Phase 6 の、`analytics/` / `combat/` / `search/` は Phase 5 のコア追加時に作成しました。`api/` は Phase 7 の公開契約と接続段階で追加しました。`world/` / `integration/` などは、対応する実装を追加する時点で作成します。

## 開発ルール

- 作業ブランチ: `feature/*` / `fix/*` / `refactor/*`
- 統合ブランチ: `develop`、安定版: `main`
- コミットメッセージ: 英語の Conventional Commits
- ソース内コメント、KDoc、プレイヤー向けメッセージ、ドキュメント: 日本語
- クラス名・メソッド名・変数名・ファイル名・API 名: 英語
- リポジトリは非公開を維持し、公開ミラーを作成しない

## ビルド

```powershell
.\gradlew.bat build
.\gradlew.bat test
```

JAVA_HOME が Java 21 を指していることを確認してください。PATH の `java` が古いバージョンでも、Gradle のツールチェーン設定により Java 21 でコンパイルされます。

## ヘルプ表示

`/sr help` は次の形式で表示されます。ラベルは実際に入力したコマンド名に合わせて変化します。

```text
§7================§6[§bServerReplay§6]§7================
/sr help
/sr reload
/sr status
§7================§6[§bServerReplay§6]§7================
```

使用法に `a|b` や `<a|b>` の選択肢がある場合は、 `/sr test a` と `/sr test b` のように複数行へ展開します。

## ライセンス

MIT License（Copyright (c) 2026 woxloi）。[LICENSE](LICENSE) を参照してください。
