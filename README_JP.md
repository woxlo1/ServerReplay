# ServerReplay（日本語版）

## 概要

ServerReplay は Minecraft サーバー内の出来事を記録し、再生し、調査し、解析し、再構築するためのプラグインです。単なるリプレイプラグインではなく、デバッグ・開発支援・分析を含むプラットフォームを目標としています。

対象環境は Minecraft 1.21.8 / Paper / Java 21 です。他のバージョンやサーバー実装は、検証されるまで対応を主張しません。

## 実装状況

Phase 0（プロジェクト基盤）と、Phase 1（Recording Foundation）の初期スライスが実装されています。

### 実装済み

- Gradle Wrapper（Groovy DSL、Gradle 8.10.2）
- Kotlin 2.1.20 / Java 21 ツールチェーン
- Paper 1.21.8 API 依存（`compileOnly`）
- `ServerReplay` メインクラス、`onEnable` / `onDisable`
- `ModuleManager`、`ServerReplayModule`、`ConfigurationModule`、`CommandModule`
- `PluginLogger`、`ConsoleMessages`、`ServerReplayPrefix`、`Messages`
- `ConfigManager`、`ConfigParser`、`ServerReplayConfig`
- `/serverreplay` / `/sr` と `help` / `reload` / `status` サブコマンド
- `plugin.yml`、`config.yml`、JUnit 5 による単体テスト
- GitHub Actions（Build / Test）、Issue / PR テンプレート、MIT ライセンス

Phase 1 初期スライスで実装済みのもの:

- `RecordingEvent`：連番、時刻、種別、ワールド名、追加情報を持つ不変データ
- `RecordingBuffer`：上限付き FIFO、容量超過時の破棄件数記録
- `RecordingSession`：連番付与、時刻付与、開始・停止状態
- `RecordingManager`：セッションの生成・取得・停止

### 未実装

Bukkit のイベント取得、スナップショット、ストレージエンジン、独自バイナリ形式、Zstandard 圧縮、SQLite インデックス、永続化、再生システム、タイムライン、デバッガー、ワールド再構築、解析、コンバット解析、カメラスタジオ、検索、Developer API、マルチサーバー対応。

これらは Phase 1 以降の計画であり、現時点では利用できません。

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
`recording/`、`replay/`、`storage/` などは、対応する実装を追加する時点で作成します。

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
