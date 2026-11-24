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

### Not implemented

- Zstandard 圧縮、SQLite インデックス、バッファからファイルへの自動書き出しと永続化。
- 再生エンジン、デバッガー、解析、Developer API、マルチサーバー対応。
