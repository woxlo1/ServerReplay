# アーキテクチャ

## 原則

- Paper / Bukkit API は `compileOnly` とし、実行時はサーバーが提供する。
- NMS やサーバー内部実装は使用しない。機能検出と capability 報告を行う。
- メインスレッドでは重いファイル I/O や圧縮を行わない（Phase 1 以降の記録エンジンで適用）。
- 状態は不変の記録データへ変換してから、非同期処理へ渡す。
- ユーザー向け文字列は日本語のメッセージ定義へ集約する。
- 空のパッケージや意味のないプレースホルダークラスは作らない。

## Phase 0 の構成

```text
com.woxloi.serverreplay
├── ServerReplay              # エントリーポイント（JavaPlugin）
├── core
│   ├── ServerReplayModule    # モジュール契約
│   ├── ModuleManager         # 初期化・停止の順序管理
│   ├── ConfigurationModule   # 設定読み込みモジュール
│   ├── ConfigManager         # config.yml の読み込み
│   ├── ConfigParser          # 型付き変換と検証（Bukkit 非依存）
│   ├── ServerReplayConfig    # 設定値
│   ├── ConfigLoadResult      # 成功 / 失敗の結果型
│   ├── PluginLogger          # ログレベル付きロガー
│   ├── ConsoleMessages       # コンソール向け日本語ログ
│   ├── ServerReplayPrefix    # プレイヤー向け共通 Prefix
│   └── Messages              # プレイヤー向け日本語メッセージ
└── command
    ├── CommandModule         # コマンド登録モジュール
    ├── ServerReplayCommand   # CommandExecutor / TabCompleter
    ├── SubcommandRegistry    # サブコマンド検索（Bukkit 非依存）
    ├── CommandEnvironment    # サブコマンド共有情報
    ├── Subcommand            # サブコマンド契約
    ├── HelpSubcommand
    ├── ReloadSubcommand
    ├── StatusSubcommand
    └── Permissions           # 権限ノード定数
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

`recording` とその下の `format` / `storage` は Phase 1 で追加済みです。`replay` は Phase 2 のサーバー不要コアとして追加済みです。タイムライン、再生カーソル、スナップショット索引、再生セッション、状態投影は独立パッケージではなく `replay` に配置しています。`debugger` は Phase 3 のサーバー不要コアとして追加済みで、`/sr debug` から保存済みファイルを明示指定して検査できます。`camera` は Phase 6 のサーバー不要コアとして追加済みで、スナップショット姿勢から経路を組み、決定論的な `.camera.txt` を書き出します。`/sr export` から保存済みファイルを明示指定して同じコアを呼び出せます。`analytics` / `combat` / `search` は Phase 5 のサーバー不要コアとして追加済みで、記録済みイベントから統計、ヒートマップ、上限付き検索を導きます。`/sr stats` / `/sr search` から保存済みファイルを明示指定して同じコアを呼び出せます。現行 recorder はコンバットイベントを発行しないため、コンバット解析は記録なしを返します。`api` は Phase 7 の公開契約と接続段階として追加済みで、Bukkit 型を含まない公開契約と不変値、カスタムイベントを既存記録セッションへ渡す境界を提供します。`ApiModule` が `ServerReplay` の初期化・停止に合わせて API を公開・解除します（サーバー不要テストのみ）。

| パッケージ | 担当フェーズ | 状況 | 目的 |
|---|---|---|---|
| `recording` / `recording.format` / `recording.storage` | Phase 1 | 追加済み | イベント取得、スナップショット、バッファ、独自バイナリ形式、保存 |
| `replay` | Phase 2 | サーバー不要コア追加済み | タイムライン、再生カーソル、状態遷移、スナップショット索引、再生セッション、状態投影（サーバー統合と実再生は未実装） |
| `debugger` | Phase 3 | コアと `/sr debug` 接続済み | Event Trace、Breakpoint、Inspector、安全なファイル読み込み（UI 未接続） |
| `world` | Phase 4 | 未追加 | 隔離環境でのワールド再構築 |
| `analytics` / `combat` | Phase 5 | コアと `/sr stats` 接続済み | 参加者・ブロック統計、ヒートマップ、将来契約のみのコンバット解析（実記録なし、UI 未接続） |
| `camera` | Phase 6 | コアと `/sr export` 接続済み | スナップショット由来のカメラ経路、シネマティック文書、決定論的テキストエクスポート（UI 未接続） |
| `search` | Phase 5 | コアと `/sr search` 接続済み | 時刻・種別・参加者・ワールド・全文の上限付き検索（UI 未接続） |
| `api` | Phase 7 | コアと `ApiModule` 接続済み | 外部プラグイン向け公開 API（バージョン 1.0.0、不変値、カスタムイベント記録、ライフサイクル接続。実サーバー呼び出しと拡張領域は未検証／未実装） |
| `integration` | Phase 8 | 未追加 | マルチサーバー連携 |
