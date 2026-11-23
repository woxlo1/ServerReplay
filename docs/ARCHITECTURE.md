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

## 今後追加するパッケージ

次のパッケージは、対応する実装を追加する時点で作成します。Phase 0 では作成しません。

| パッケージ | 担当フェーズ | 目的 |
|---|---|---|
| `recording` | Phase 1 | イベント取得、スナップショット、バッファ |
| `storage` | Phase 1 | 独自バイナリ形式、圧縮、メタデータ |
| `replay` | Phase 2 | 再生セッションと再生制御 |
| `timeline` | Phase 2 / 3 | タイムラインとイベント順序 |
| `debugger` | Phase 3 | Inspector、Event Trace、Breakpoint |
| `world` | Phase 4 | 隔離環境でのワールド再構築 |
| `analytics` / `combat` | Phase 5 | 統計とヒートマップ |
| `camera` / `search` | Phase 6 | カメラワークと検索 |
| `api` | Phase 7 | 外部プラグイン向け公開 API |
| `integration` | Phase 8 | マルチサーバー連携 |
