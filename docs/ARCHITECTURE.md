# アーキテクチャ

## 原則

- Paper / Bukkit API は `compileOnly` とし、実行時はサーバーが提供する。
- NMS やサーバー内部実装は使用しない。機能検出と capability 報告を行う。
- メインスレッドでは重いファイル I/O や圧縮を行わない（Phase 1 以降の記録エンジンで適用）。
- 状態は不変の記録データへ変換してから、非同期処理へ渡す。
- ユーザー向け文字列は日本語のメッセージ定義へ集約する。
- 空のパッケージや意味のないプレースホルダークラスは作らない。

## パッケージ構成（現在）

```text
com.woxloi.serverreplay
├── ServerReplay                 # エントリーポイント（JavaPlugin）
├── core
│   ├── config                   # ConfigurationModule, ConfigManager, ConfigParser, ServerReplayConfig
│   ├── message                  # ConsoleMessages, ServerReplayPrefix, Messages
│   └── module                   # ServerReplayModule, ModuleManager, PluginLogger
├── command
│   ├── CommandModule            # コマンド登録モジュール
│   ├── ServerReplayCommand      # CommandExecutor / TabCompleter
│   ├── SubcommandRegistry       # サブコマンド検索（Bukkit 非依存）
│   ├── CommandEnvironment       # サブコマンド共有情報
│   ├── Subcommand               # サブコマンド契約
│   ├── UsageFormatter           # ヘルプ使用法の展開（Bukkit 非依存）
│   ├── Permissions              # 権限ノード定数
│   ├── debug                    # DebugSubcommand, DebugSessionSource, ReplayFileDebugSessionSource
│   ├── export                   # ExportSubcommand, CameraSessionSource, CinematicExportTarget, ReplayFile*
│   ├── help                     # HelpSubcommand
│   ├── list                     # ListSubcommand, RecordingCatalogSource, DirectoryRecordingCatalogSource
│   ├── reload                   # ReloadSubcommand
│   ├── replay                   # ReplaySubcommand
│   ├── search                   # SearchSubcommand
│   ├── stats                    # StatsSubcommand, AnalyticsSessionSource, ReplayFileAnalyticsSessionSource
│   └── status                   # StatusSubcommand
├── recording
│   ├── session                  # RecordingManager, RecordingSession, RecordingBuffer, RecordingEvent ほか
│   ├── snapshot                 # SnapshotRecorder, SnapshotTask, SnapshotSource, 各 Snapshot 型
│   ├── format                   # 記録ファイル形式 v1（Bukkit 非依存）
│   ├── compression              # RecordingCompressor, RecordingCompressionLimits, RecordingCompressionResults
│   ├── integrity                # RecordingIntegrity, IntegrityLimits, IntegrityResult
│   ├── catalog                  # RecordingCatalog, RecordingEntry, RecordingCatalogResult
│   ├── chunk                    # RecordingChunker, ChunkManifest, ChunkLimits（Phase 8・分割と検証）
│   ├── index                    # RecordingIndex, RecordingIndexLimits, RecordingIndexResults（Phase 8・SQLite）
│   ├── share                    # SharedRecordings, SharedRecordingLimits, SharedRecordingResults（Phase 8・共有受け渡し）
│   └── storage                  # フラッシュと永続化
├── replay
│   ├── model                    # ReplayFrame, ReplayProjectedState など不変データ型
│   ├── file                     # ReplayFileLoader, ReplayPaths, ReplaySnapshotIndex, ReplaySession
│   ├── playback                 # 各種 PlaybackPlanner, ReplayPlaybackTarget, ReplayStateProjector
│   └── runtime                  # ReplayService, ReplayRunner, ReplayScheduler, Bukkit 接続
├── debugger
│   ├── model                    # ReplayBreakpoint, ReplayEventTrace, ReplayInspection, ReplayTraceEntry
│   └── runtime                  # ReplayInspector
├── camera
│   ├── plan                     # ReplayCameraPlanner, ReplayCameraPath, CameraLimits ほか
│   └── export                   # ReplayCinematicExporter, ReplayCinematicScript, ReplayExport*
├── analytics / combat / search  # 機能単位の小さなパッケージ（下位分割なし）
├── integration                  # ServerId, ServerRecordingLayout, ServerRecordingDirectoryResult（Phase 8・サーバー別記録レイアウト）
└── api                          # 公開契約 1.0.0（互換性維持のため下位分割なし）
```

## ライフサイクル

```text
onEnable
  ├─ PluginLogger 生成
  ├─ ConfigManager 生成
  ├─ ModuleManager 生成
  ├─ ConfigurationModule 登録
  ├─ CommandModule 登録
  └─ initializeAll
       ├─ 成功: 有効化ログ
       └─ 失敗: 初期化済みモジュールを逆順停止 → プラグイン無効化

onDisable
  └─ shutdownAll（初期化の逆順）
```

`ModuleManager` は、あるモジュールの初期化に失敗すると、それまでに初期化済みのモジュールを逆順で停止します。
これにより、設定だけ読み込まれてコマンドが未登録、といった中途半端な状態を残しません。

## 依存関係

```text
ServerReplay
  └─ ModuleManager
       ├─ ConfigurationModule ──> ConfigManager ──> ConfigParser
       └─ CommandModule ──> ServerReplayCommand ──> SubcommandRegistry
                                                ├─ HelpSubcommand
                                                ├─ ReloadSubcommand
                                                └─ StatusSubcommand
```

モジュール間の直接参照は持たせず、依存はコンストラクタで明示的に注入します。
`ConfigParser` と `SubcommandRegistry` は Bukkit に依存しないため、サーバーなしでテストできます。

## パッケージの追加状況

`recording` とその下の `format` / `storage` は Phase 1 で追加済みです。`replay` は Phase 2 のサーバー不要コアとして追加済みです。タイムライン、再生カーソル、スナップショット索引、再生セッション、状態投影は `replay` 配下の `model` / `file` / `playback` / `runtime` へ機能別に配置しています。`debugger` は Phase 3 のサーバー不要コアとして追加済みで、`/sr debug` から保存済みファイルを明示指定して検査できます。`camera` は Phase 6 のサーバー不要コアとして追加済みで、スナップショット姿勢から経路を組み、決定論的な `.camera.txt` を書き出します。`/sr export` から保存済みファイルを明示指定して同じコアを呼び出せます。`analytics` / `combat` / `search` は Phase 5 のサーバー不要コアとして追加済みで、記録済みイベントから統計、ヒートマップ、上限付き検索を導きます。`/sr stats` / `/sr search` から保存済みファイルを明示指定して同じコアを呼び出せます。現行 recorder はコンバットイベントを発行しないため、コンバット解析は記録なしを返します。`api` は Phase 7 の公開契約と接続段階として追加済みで、Bukkit 型を含まない公開契約と不変値、カスタムイベントを既存記録セッションへ渡す境界を提供します。`ApiModule` が `ServerReplay` の初期化・停止に合わせて API を公開・解除します（サーバー不要テストのみ）。`recording.integrity` は Phase 8 の最初のスライスとして、記録ファイルの SHA-256 マニフェスト書き出しと完全一致検証を提供します（非認証・記録フロー未接続・サーバー不要テストのみ）。`integration` は続くスライスとして、検証済みサーバー ID とサーバー別記録ディレクトリの安全な解決を提供します。`ServerRecordingLayout.resolveDirectory` が ID だけからディレクトリを解決し、ファイルパス解決と共有します（Bukkit 接続・記録フロー接続・実サーバー検証は未実施）。`recording.catalog` は保存済み `.srr` を固定形式だけ・上限 1024 件・ファイル名昇順で一覧する読み取り専用コアです。`command.list` の `DirectoryRecordingCatalogSource` がこのコアを `/sr list` へ接続し、`serverreplay.status` 権限でファイル名・サイズ・マニフェスト有無を日本語表示します（ダイジェスト検証、UI 接続は未実装）。`/sr list [server-id] [page]` は英数字・`-`・`_` のサーバー ID だけを通し、1〜52 のページ番号で 20 件ずつ表示します。単一の数値引数はページ番号として扱い、数値のサーバー ID はページを明示します。`recording.chunk` は形式 v1 の記録をイベント数で分割し、各チャンクの SHA-256 を固定形式の一覧へ記録して検証します。`RecordingChunker.join` は検証済みチャンクを形式 v1 へ再結合し、セッション情報・連番・上限・出力先の衝突を拒否します（記録フロー／再生への接続は未実装）。`recording.compression` は Zstandard フレームと 52 バイト固定ヘッダー（展開後サイズと SHA-256）を検証する圧縮・展開コアを提供します。固定形式のファイル名だけを扱い、既存ファイルを上書きしません（記録フロー／再生、実サーバー、複数 OS のネイティブ動作は未検証）。

| パッケージ | 担当フェーズ | 状況 | 目的 |
|---|---|---|---|
| `core` / `core.config` / `core.message` / `core.module` | Phase 0 | 追加済み | 設定、メッセージ、モジュール生命周期（機能別サブパッケージへ再編） |
| `command` / `command.*` | Phase 0 | 追加済み | 登録・共通契約はルート、各サブコマンドは機能別サブパッケージ |
| `recording` / `recording.session` / `recording.snapshot` / `recording.format` / `recording.storage` | Phase 1 | 追加済み | イベント取得、スナップショット、バッファ、独自バイナリ形式、保存 |
| `replay` / `replay.model` / `replay.file` / `replay.playback` / `replay.runtime` | Phase 2 | サーバー設計コア追加済み | タイムライン、再生カーソル、状態遷移、スナップショット索引、再生セッション、状態投影（サーバー統合と実再生は未実装） |
| `debugger` / `debugger.model` / `debugger.runtime` | Phase 3 | コアと `/sr debug` 接続済み | Event Trace、Breakpoint、Inspector、安全なファイル読み込み（UI 未接続） |
| `world` | Phase 4 | 未追加 | 隔離環境でのワールド再構築 |
| `analytics` / `combat` | Phase 5 | コアと `/sr stats` 接続済み | 参加者・ブロック統計、ヒートマップ、将来契約のみのコンバット解析（実記録なし、UI 未接続） |
| `camera` / `camera.plan` / `camera.export` | Phase 6 | コアと `/sr export` 接続済み | スナップショット由来のカメラ経路、シネマティック文書、決定論的テキストエクスポート（UI 未接続） |
| `search` | Phase 5 | コアと `/sr search` 接続済み | 時刻・種別・参加者・ワールド・全文の上限付き検索（UI 未接続） |
| `api` | Phase 7 | コアと `ApiModule` 接続済み | 外部プラグイン向け公開 API（バージョン 1.0.0、不変値、カスタムイベント記録、ライフサイクル接続。実サーバー呼び出しと拡張領域は未検証／未実装） |
| `recording.integrity` | Phase 8 | サーバー不要コア追加済み | 記録ファイルの SHA-256 マニフェスト書き出しと完全一致検証（非認証、記録フロー・コマンド未接続） |
| `recording.catalog` | Phase 8 | コアと `/sr list` 接続済み | 保存済み `.srr` の上限付き一覧（省略可能サーバー ID による絞り込み、ファイル名・サイズ・マニフェスト有無のみ、20 件／ページ・最大 52 ページ、UI 未接続） |
| `recording.chunk` | Phase 8 | サーバー不要コア追加済み | 形式 v1 のイベント単位分割、固定一覧と SHA-256 検証、検証済みチャンクの再結合（接続は未実装） |
| `recording.compression` | Phase 8 | サーバー不要コア追加済み | Zstandard コンテナの圧縮・展開、ヘッダー／SHA-256／形式 v1 検証（記録フロー・再生・実サーバー未検証） |
| `integration` | Phase 8 | サーバー不要コア追加済み | サーバー ID 検証、サーバー別ディレクトリとファイルの安全な解決（Bukkit／記録フロー未接続） |
