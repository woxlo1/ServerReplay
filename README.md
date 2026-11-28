# ServerReplay

**The Ultimate Minecraft Replay & Debugging Platform**

ServerReplay は、Minecraft サーバー内で発生した出来事を記録・再生・調査・解析・再構築するためのプラグインです。既存のリプレイプラグインの機能を単に再現するのではなく、デバッグや開発支援を含む包括的なプラットフォームを目指します。

## 現在の状態

実装済みなのは **Phase 0（プロジェクト基盤）**、Phase 1（Recording Foundation）の基盤・設定・イベント取得・スナップショット・バイナリ形式 v1 の読み書き・バッファからファイルへの保存、および Phase 2（Basic Replay）のサーバー不要なコア（タイムライン、再生カーソル、スナップショット時刻索引、再生セッション、状態投影）と、Bukkit 側の再生 service / モジュール / `/sr replay` コマンドです。再生は `replay.enabled: true` で有効化されます。Paper 1.21.8 + Multiverse-Core 5.8.2 スモークでは、status/log 操作、不正パス拒否、停止時のタスク解除、隔離ワールドの作成 / 削除に加え、記録済みブロックの配置 / 破壊が隔離ワールドへ実際に適用され、元ワールドが不変であることを確認しました（[エビデンス](docs/PHASE2_BLOCK_PLAYBACK_EVIDENCE.md)）。スナップショット由来の参加者姿勢をリプレイ専用ワールドへ適用する第一段はサーバー不要テストのみで実装済みで、Paper スモークは未実施です。スナップショット由来のエンティティ姿勢を専用ワールドへ生成・更新する第一段もサーバー不要テストのみで実装済みです。参加者足元の 8×8 だけを記録して専用ワールドへ先に適用する初期地形の第一段もサーバー不要テストのみで実装済みです。取得範囲は `recording.terrain-enabled`（既定 true）と `recording.terrain-radius`（既定 4、1〜4）で設定できる第二段も追加済みで、記録形式 v1 の最大 64 ブロック契約は維持しています。チャット本文は `recording.chat-enabled: true` のときだけ記録し、リプレイ専用ワールドの参加者へ日本語の行として表示する第一段もサーバー不要テストのみで実装済みです。初期地形内のコンテナをスロット・種別・個数だけ記録して専用ワールドへ適用する第一段もサーバー不要テストのみで実装済みです。初期地形の床面上にある看板の 4 行を記録して専用ワールドへ適用する第一段もサーバー不要テストのみで実装済みです。コンテナのクリック／ドラッグ／close 後の確定内容を `CONTAINER_CHANGE` として記録し、座標ごとの最新内容を専用ワールドへ適用する第一段もサーバー不要テストのみで実装済みです。Phase 3 のデバッガーコア（イベントトレース、ブレークポイント、Inspector）もサーバー不要テストのみで実装済みです。`/sr debug <file> <millis> [type] [world] [sequence]` から保存済みファイルを明示指定して任意時刻を検査できる第一段もサーバー不要テストのみで実装済みです。Phase 6 のカメラ／シネマティック／エクスポートは、スナップショット姿勢から決定論的なカメラ経路を作り、検証済みの `.camera.txt` へ書き出すサーバー不要コアと、`/sr export <file> [focus] [interval-millis]` からの接続を実装済みです。プレイヤーの連続移動は `PLAYER_MOVE` 記録と時刻補間のサーバー不要コアに加え、opt-in の `PlayerMoveEvent` 接続と間引き設定も追加しました。エンティティの連続移動は `ENTITY_MOVE` 記録・時刻補間のサーバー不要コアに加え、opt-in の Paper `EntityMoveEvent` 接続と UUID 単位の間引き設定も追加しました（スナップショットに存在するエンティティの姿勢へ反映）。実サーバー上での発火と実ワールドへの適用は未検証です。エンティティ AI、完全な NBT、完全なインベントリ履歴、全ワールド再構築、看板の装飾・裏面、E2E、一般提供は主張しません。Phase 5 の解析／検索サーバー不要コア（参加者統計、ブロック統計、ヒートマップ、上限付き検索）と、保存済みファイルを明示指定する `/sr stats <file> [cell-size]` / `/sr search <file> <text> [limit]` 接続も追加済みです。コンバットは将来契約のみを定義し、現行 recorder にイベントが無いため記録なしを返します。Phase 7 の Developer API は公開契約・不変値・記録セッションへの変換コアに加え、`ServerReplay` のライフサイクルへの `ApiModule` 接続を追加済みです（サーバー不要テストのみ）。UI、実カメラ、レンダリング、動画・画像出力、インポート、比較、圧縮の記録フロー接続、SQLite インデックスの自動再構築・記録フロー／`/sr` コマンド／UI 接続、解析／検索の UI 接続、コンバット実記録、タイムトラベル操作は未実装です。Phase 8 の第一段として、記録ファイルの SHA-256 マニフェスト書き出しと完全一致検証を `recording.integrity` に追加済みです（非認証・記録フロー未接続・サーバー不要テストのみ）。第二段として、サーバー ID 検証とサーバー別記録レイアウトの安全な解決を `integration` に追加済みです（Bukkit／記録フロー未接続・サーバー不要テストのみ）。第三段として、保存済み `.srr` の上限付き一覧を `recording.catalog` に追加し、`/sr list` から参照できるようにしました（ダイジェスト検証・UI 未接続・サーバー不要テストのみ）。第四段として `/sr list` 接続、第五段としてサーバー別一覧コア、第六段として `/sr list` のサーバー ID 引数と 20 件／ページのページング（最大 52 ページ）を追加済みです（サーバー不要テストのみ、実サーバー未検証）。第七段として形式 v1 の記録をイベント数で分割し、固定一覧と SHA-256 で検証する `recording.chunk` を追加済みです。続いて検証済みチャンクを形式 v1 の 1 ファイルへ再結合するコアを追加しました（記録／再生接続なし、サーバー不要テストのみ）。第九段として、`recording.compression` に Zstandard 圧縮コンテナ（`SRZSTD01` + バージョン 1 + 展開後サイズ + SHA-256）の圧縮・検証付き展開コアを追加しました（サーバー不要テストのみ、自動圧縮・記録／再生接続・実サーバーは未検証）。第十段として、`recording.index` に固定名 `recordings.db` の SQLite インデックスを一時データベースと `PRAGMA quick_check` 経由の atomic move で再構築し、未圧縮の形式 v1 `.srr` のイベント本文を上限付きで検索するコアを追加しました（サーバー不要テストのみ、自動再構築・記録フロー／`/sr` コマンド／UI 接続・圧縮済みファイルのインデックス化・実サーバーは未実装／未検証）。第十一段として、`recording.share` に固定名 `shared-recordings.txt` の一覧作成・厳密 UTF-8 と SHA-256 の検証・全件検証後の上書きしない取り込みを追加しました（サーバー不要テストのみ、ネットワーク転送／認証／暗号化／自動同期／記録フロー／コマンド／UI 接続・実サーバーは未実装／未検証）。


Phase 0 で利用できるもの:

- Gradle Wrapper によるビルド（Groovy DSL）
- Java 21 ツールチェーンと Kotlin 2.1.20
- Paper 1.21.8 API（`api-version: '1.21.8'`）
- プラグインのエントリーポイントとライフサイクル
- モジュールマネージャー（登録順の初期化、逆順の停止、失敗時のロールバック）
- 設定マネージャー（`config.yml` の読み込み・再読み込み・型検証）
- プレイヤー向け Prefix と日本語メッセージ、コンソール向け日本語ログ
- `/serverreplay`（別名 `/sr`）の `help` / `reload` / `status` / `replay`
- 単体テスト環境（JUnit 5 + kotlin-test）

Phase 1 で追加されたもの:

- 不変な `RecordingEvent`（連番・時刻・種別・ワールド・追加情報）
- 上限付き FIFO の `RecordingBuffer`（破棄件数の明示的な記録）
- `RecordingSession` と `RecordingManager`（連番、状態遷移、セッション管理）
- `recording.enabled` / `recording.buffer-capacity` の型付き読み込みと検証
- 参加・退出・ブロック破壊・ブロック設置の記録（`recording.storage-enabled: true` でディスク保存可能）
- 定期スナップショット（ワールド時刻・天候・プレイヤー姿勢）
- 独自バイナリ形式 v1（`.srr`）のライター／リーダーと CRC32 検証
- 一時ファイルからの atomic move による安全な保存と、バッファの定期排水（設定で有効化）
- Paper 1.21.8 でのスモーク検証（プラグイン有効化・`server.srr` 保存・正常停止）

Phase 2 で追加されたもの（サーバー不要テスト済み、Paper スモークで status/log 操作を確認）:

- `RecordingSnapshot.fromFields`：`SNAPSHOT` イベントの平坦なフィールドから不変スナップショットを復元
- `ReplayFileLoader` / `ReplayTimeline`：`.srr` から開始時刻・終了時刻・期間を導出
- `ReplayState` / `ReplayCursor`：注入された経過時刻だけに依存する再生位置と状態遷移
- スナップショット索引：時刻指定で直前の `SNAPSHOT` を検索（同刻は連番が後のものを採用）
- `ReplayFrame` / `ReplaySession`：カーソルとスナップショット索引を統合し、注入された時刻からイベントとスナップショットを取得
- `ReplayStateProjector`：スナップショットへ参加・退出・ブロック配置／破壊を適用した状態を導出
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
- `TerrainPatchSettings` / `recording.terrain-enabled` / `recording.terrain-radius`：有無と半径（1〜4、既定 4）を設定し、最大 64 ブロックの v1 契約を維持（サーバー不要テスト済み）
- `recording.chat-enabled`：チャット本文の記録は既定で無効。有効時のみ `PLAYER_CHAT` を記録し、非同期イベントから main スレッドへ移送
- `ReplayChatMessage` / `ReplayChatPlaybackPlanner` / `applyChat`：対象ワールドのチャットだけを検証し、専用ワールド内のプレイヤーへ日本語で表示（サーバー不要テスト済み、Paper スモーク未実施）
- `ContainerSnapshot` / `ContainerItemSnapshot`：初期地形内のコンテナをスロット・種別・個数だけ記録する v1 互換拡張（最大 8 コンテナ / 128 アイテム）
- `ReplayContainerState` / `ReplayContainerPlaybackPlanner` / `applyContainers`：同じ座標のブロック変更を外し、専用ワールドへコンテナ初期内容を適用（サーバー不要テスト済み、Paper スモーク未実施）
- `EventRecorder.containerChange` / `CONTAINER_CHANGE`：click / drag / close 後のコンテナ内容をスロット・種別・個数だけ記録（最大 8 座標 / 128 アイテム）
- `ReplayContainerChangePlaybackPlanner` / `applyContainerChanges`：座標ごとの最新内容を検証し、専用ワールドへ全スロット置換で適用（サーバー不要テスト済み、Paper スモーク未実施）
- `SignSnapshot`：初期地形の床面上にある看板の 4 行を記録する v1 互換拡張（最大 8 看板 / 32 行）
- `ReplaySignState` / `ReplaySignPlaybackPlanner` / `applySigns`：同じ座標のブロック変更を外し、公開 API で看板 4 行を専用ワールドへ適用（サーバー不要テスト済み、Paper スモーク未実施）
- `ReplayPaths`：利用者指定のファイル名を検証し、記録ディレクトリ配下へ解決
- `ReplayRunner`：注入された単調時計でセッションを進め、一時停止・停止・シークを管理
- `replay.*` 設定の型付き検証と、リプレイ用の日本語メッセージ
- `ReplayService` / `ReplayScheduler`：非同期読み込み、再生更新タスク、一時停止・再開・停止・シーク
- `ReplayModule`：設定に応じたモジュール初期化と停止時のタスク解除
- `/sr replay <status|start|pause|stop|seek>`：権限チェック付きの再生操作
- `/sr debug <file> <millis> [type] [world] [sequence]`：権限チェック付きの記録ファイル検査（保存済みファイルを明示指定）
- 当時全 242 件のテストが成功。Paper 1.21.8 build 60 で op ボットによる `/sr replay` の状態操作とワールド非改変をスモーク確認（PR #11 / #13 / #15 / #18、引数なしコマンド修正、PR #26 の初期 status 修正を含む）

Phase 3 のデバッガー（サーバー不要テスト済み、`/sr debug` 接続済み、UI 未接続）:

- `ReplayEventTrace` / `ReplayTraceEntry`：`ReplayTimeline.relativeNanos` 由来の経過時刻で全イベントを保持し、時刻以前と範囲を照会（最大 10,000 件／照会 256 件）
- `ReplayBreakpoint`：種別・ワールド・連番の一致条件。複数指定時はすべて一致が必要（最大 32 件）
- `ReplayInspector` / `ReplayInspection`：現在イベント、投影状態、一致ブレークポイントを任意時刻から取得。検査でカーソルは動かさない
- `DebuggerLimits`：空・制御文字・上限超過を拒否する共通検証（文字列 128 文字）
- `/sr debug`：保存済みファイルを安全に解決して読み込み、任意時刻の現在イベント・投影状態・一致ブレークポイントを日本語で表示（`serverreplay.status` 権限）
- デバッガーの 30 件を含む全 285 件のテストが成功

Phase 6 のカメラ／シネマティック／エクスポート（サーバー不要テスト済み、`/sr export` 接続済み、UI 未接続）:

- `ReplayCameraPlanner` / `ReplayCameraPath`：スナップショット姿勢から既定 1000ms 間隔でカメラフレームを構築し、指定時刻以前のフレームを照会（最大 256 件）
- `ReplayCinematicScript` / `ReplayCinematicExporter`：セッション、経路、スナップショットマーカーを決定論的な LF テキストへ変換（マーカー最大 256 件、出力 8 MiB）
- `ReplayExportPaths` / `ReplayExportWriter`：記録ディレクトリ直下の検証済み `.camera.txt` だけへ一時ファイル経由で書き出し
- `/sr export <file> [focus] [interval-millis]`：保存済み `.srr` を明示指定し、`serverreplay.status` 権限でカメラ経路を生成して日本語応答（`ReplayService` は変更しない）
- コマンド接続 15 件を含む当時合計 316 件のテストが成功

Phase 5 の解析／コンバット／ヒートマップ／検索（サーバー不要テスト済み、`/sr stats` / `/sr search` 接続済み、UI 未接続）:

- `ReplayAnalyticsAnalyzer`：記録済みの参加・チャット・ブロック・コンテナ操作から参加者統計、ブロック統計、ヒートマップを導く（参加者 256、ブロック種別 256、セル 1024 件）
- `ReplayCombatAnalyzer`：将来契約のダメージ・死亡イベントだけを解釈し、現行記録では `Unavailable` を返す（実記録ありと主張しない）
- `ReplaySearchEngine`：経過時刻、種別、参加者、ワールド、全文で絞り、上限付きの結果と `truncated` を返す（既定 32、最大 128 件）
- `/sr stats <file> [cell-size]`：保存済み `.srr` を明示指定し、`serverreplay.status` 権限で統計・ヒートマップを日本語表示（表示は各セクション 5 件まで）
- `/sr search <file> <text> [limit]`：同じ権限で上限付き検索を行い、`§` と制御文字を拒否（表示 5 件、残りは省略件数）
- `AnalyticsSessionSource` / `ReplayFileAnalyticsSessionSource`：正規化済みパスだけを開き、パス拒否と読み込み失敗を分類
- コマンド接続 21 件を含む合計 351 件のテストが成功
- 詳細は [解析／検索設計](docs/PHASE5_ANALYTICS_SEARCH_DESIGN.md) を参照

Phase 7 の Developer API（コアと `ApiModule` 接続済み、サーバー不要テストのみ）:

- `ServerReplayApi` / `CustomEvent` / `CustomEventAck`：Bukkit 型を含まない公開契約と検証済み不変値（API バージョン 1.0.0）
- `ServerReplayApiProvider.get()`：プラグイン有効時にインストールされ、停止後や未インストール時は `UnavailableServerReplayApi` を返す
- `SessionCustomEventSink`：内部種別を `CUSTOM:<pluginId>:<type>` として名前空間を分け、既存記録セッションへ委譲
- `ApiModule`：初期化時に一度だけ公開し、停止時に同一インスタンスだけを解除（二重インストールは失敗）
- 追加 23 件のサーバー不要テストで合計 374 件が成功
- 詳細は [Developer API](docs/API.md) と [Phase 7 設計](docs/PHASE7_DEVELOPER_API_DESIGN.md) を参照

## プレイヤー連続移動（設定・Bukkit 接続込み）

- `EventRecorder.playerMove` が `PLAYER_MOVE` を v1 形式の平坦フィールドとして記録し、UUID・有限値・座標・pitch を境界で検証
- `recording.movement-enabled`（既定 false）と `recording.movement-interval-ticks`（既定 5、1〜20）で opt-in の記録と間引きを設定
- `PlayerMoveThrottle` が UUID ごとの最終採用 tick を持ち、間隔未満・同一 tick・後退時刻を拒否。追跡上限は既定 256 UUID（最大 1024）
- `RecordingListener.onPlayerMove` が有効時だけ `PlayerMoveEvent` を間引きし、位置と回転を数値へ変換してから `EventRecorder` へ渡す。退出時に追跡を破棄
- `ReplayPlayerMovementIndex` が不正サンプルを除外し、直前／直後サンプルで座標・pitch を線形補間し、yaw を最短角補間
- `ReplaySession.stateAt` が補間済み姿勢を返す。1 プレイヤー 2048 件・全体 16,384 件の上限で古いサンプルを破棄
- 8 件の新規テスト（専用実行 23 件、全体ビルド 495 件、0 failures / 0 errors / 0 skipped）で検証
- 実サーバー上での `PlayerMoveEvent` 発火、補間姿勢の実ワールド適用、実 Paper、Bukkit mock、ブラウザ、E2E、フル統合スイート、in-game コマンド、実サーバー CI、サポートティアは未検証
- 詳細は [プレイヤー連続移動設計](docs/PHASE2_PLAYER_MOVEMENT_DESIGN.md) を参照

## 全パイプライン統合検証（サーバー不要）

- 固定 `.srr` fixture から記録境界、保存、読み込み、タイムライン、状態投影、実 planner、`ReplayService`、fake 適用 port までを 4 件のテストで接続検証
- 全バイト SHA-256、5 フレームへの分割、ブロック／コンテナ／看板／プレイヤー／エンティティ／チャットの適用、自然終了時の reset / exit / delete、破損ファイルの失敗閉じ、不正入力の記録境界拒否を確認
- `.\gradlew.bat clean build --console=plain --no-daemon` が `BUILD SUCCESSFUL`、`verifyJarContents` 成功、現在のツリーでは XML 73 ファイル / 495 tests / 0 failures / 0 errors / 0 skipped（連続移動コアと設定・間引き接続追加後）
- 実 Paper、Bukkit mock、他プラグイン実呼び出し、ブラウザ、E2E、フル統合スイート、in-game コマンド、実サーバー CI、サポートティアは未検証
- 詳細は [全パイプライン統合検証設計](docs/FULL_PIPELINE_INTEGRATION_DESIGN.md) を参照

## 必要環境

| 項目 | バージョン |
|---|---|
| Minecraft | 1.21.8 |
| サーバー | Paper |
| Java | 21 |
| Kotlin | 2.1.20 |
| Gradle | 8.10.2（Wrapper） |

## ビルドとテスト

```powershell
.\gradlew.bat build
.\gradlew.bat test
```

生成物は `build/libs/ServerReplay-0.1.0-SNAPSHOT.jar` です。
Linux / macOS では `./gradlew build`、`./gradlew test` を使用してください。

## 設定

| 項目 | 既定値 | 内容 |
|---|---|---|
| `general.debug` | `false` | デバッグログの有無 |
| `recording.enabled` | `false` | 記録の有効／無効 |
| `recording.buffer-capacity` | `8192` | メモリ上のイベントバッファ容量（1 以上） |
| `recording.snapshot-interval-ticks` | `100` | スナップショットの取得間隔（tick、1 以上） |
| `recording.chat-enabled` | `false` | チャット本文を記録するか |
| `recording.movement-enabled` | `false` | `PlayerMoveEvent` から移動サンプルを記録するか |
| `recording.movement-interval-ticks` | `5` | 移動サンプルの間隔（tick、1〜20） |
| `recording.terrain-enabled` | `true` | 初期地形パッチを記録するか |
| `recording.terrain-radius` | `4` | 初期地形パッチの半径（1〜4、8×8〜2×2） |
| `recording.storage-enabled` | `false` | `records/server.srr` への保存を有効にするか |

記録は既定で無効です。記録を有効にしても、ファイル保存は既定で無効のためイベントはメモリ上のバッファに留まります。`recording.storage-enabled: true` にすると、10 秒ごとに非同期でフラッシュし、プラグイン停止時に `plugins/ServerReplay/records/server.srr` を完成させます。保存処理では圧縮や暗号化は行いません。別途 `recording.compression` コアで `.srr.zst` を扱えますが、自動圧縮は未実装です。
再生・解析の設定は、各フェーズで実装と同時に追加します。

## コマンド

| コマンド | 権限 | 内容 |
|---|---|---|
| `/sr help` | なし | 利用可能なサブコマンドを表示 |
| `/sr reload` | `serverreplay.admin` | 設定を再読み込み |
| `/sr status` | `serverreplay.status` | バージョン・有効モジュール・設定状態を表示 |
| `/sr list [server-id] [page]` | `serverreplay.status` | 保存済み `.srr` をファイル名順に一覧表示（サーバー別、20 件／ページ、最大 52 ページ） |
| `/sr stats <file> [cell-size]` | `serverreplay.status` | 保存済みリプレイの統計とヒートマップを表示 |
| `/sr search <file> <text> [limit]` | `serverreplay.status` | 保存済みリプレイのイベントを検索 |

ヘルプは、入力に使用したコマンドラベル（`serverreplay` または `sr`）で表示します。

```text
§7================§6[§bServerReplay§6]§7================
/sr help
/sr reload
/sr status
§7================§6[§bServerReplay§6]§7================
```

使用法に `a|b` や `<a|b>` の選択肢がある場合は、`/sr test a` と `/sr test b` のように 1 行ずつ表示します。

## リポジトリ

このリポジトリは非公開です。可視性を変更せず、公開ミラーや成果物の公開を行わないでください。詳細は [SECURITY.md](SECURITY.md) と [CONTRIBUTING.md](CONTRIBUTING.md) を参照してください。

## ドキュメント

- [アーキテクチャ](docs/ARCHITECTURE.md)
- [開発環境](docs/DEVELOPMENT.md)
- [記録形式（v1 と Zstandard 圧縮コンテナを記載）](docs/RECORDING_FORMAT.md)
- [基本再生設計（初期スライス実装済み）](docs/PHASE2_DESIGN.md)
- [スナップショット索引設計（実装済み）](docs/PHASE2_SNAPSHOT_INDEX.md)
- [再生セッション設計（実装済み）](docs/PHASE2_SESSION_DESIGN.md)
- [状態投影設計（実装済み）](docs/PHASE2_PROJECTION_DESIGN.md)
- [ブロック再生設計（第一段実装済み）](docs/PHASE2_BLOCK_PLAYBACK_DESIGN.md)
- [ブロック再生 Paper スモークエビデンス](docs/PHASE2_BLOCK_PLAYBACK_EVIDENCE.md)
- [プレイヤー姿勢再生設計（第一段実装済み・スモーク未実施）](docs/PHASE2_PLAYER_PLAYBACK_DESIGN.md)
- [プレイヤー連続移動設計（Core・設定・Bukkit 接続実装済み・実サーバー未検証）](docs/PHASE2_PLAYER_MOVEMENT_DESIGN.md)
- [エンティティ姿勢再生設計（第二段まで実装済み・スモーク未実施）](docs/PHASE2_ENTITY_PLAYBACK_DESIGN.md)
- [初期地形再生設計（第一段実装済み・スモーク未実施）](docs/PHASE2_INITIAL_TERRAIN_DESIGN.md)
- [初期地形設定・取得境界設計（第二段実装済み・実サーバー未検証）](docs/PHASE2_INITIAL_TERRAIN_CONFIG_DESIGN.md)
- [チャット記録・再生設計（第一段実装済み・スモーク未実施）](docs/PHASE2_CHAT_PLAYBACK_DESIGN.md)
- [コンテナ記録・再生設計（第一段実装済み・スモーク未実施）](docs/PHASE2_CONTAINER_PLAYBACK_DESIGN.md)
- [コンテナ操作イベント設計（第一段実装済み・スモーク未実施）](docs/PHASE2_CONTAINER_EVENT_DESIGN.md)
- [看板テキスト記録・再生設計（第一段実装済み・スモーク未実施）](docs/PHASE2_SIGN_PLAYBACK_DESIGN.md)
- [デバッガー設計（コアと `/sr debug` 接続、第一段実装済み）](docs/PHASE3_DEBUGGER_CORE_DESIGN.md)
- [カメラ／シネマティック／エクスポート設計（コアと `/sr export` 接続、第一段実装済み）](docs/PHASE6_CAMERA_EXPORT_DESIGN.md)
- [ストレージ統合](docs/STORAGE_INTEGRATION.md)
- [Paper スモーク検証](docs/PAPER_SMOKE.md)
- [Developer API（コアとプラグイン接続、サーバー不要検証）](docs/API.md)
- [Phase 7 Developer API 設計](docs/PHASE7_DEVELOPER_API_DESIGN.md)
- [ロードマップ](docs/ROADMAP.md)
- [全パイプライン統合検証設計](docs/FULL_PIPELINE_INTEGRATION_DESIGN.md)
- [参考資料](docs/REFERENCES.md)
- [日本語版 README](README_JP.md)

## ライセンス

MIT License。詳細は [LICENSE](LICENSE) を参照してください。Copyright (c) 2026 woxloi。
ライセンスに関係なく、リポジトリは非公開のままです。
