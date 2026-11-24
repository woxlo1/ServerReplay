# Phase 2 基本再生設計

## 目的

Phase 1 で保存した `.srr` をサーバーなしで読み込み、決定論的なタイムラインと
再生カーソルを提供する。最初のスライスは純 Kotlin のデータ処理だけとし、
Bukkit のスケジューラ、コマンド、設定、UI には依存しない。

## 対象範囲

| コンポーネント | 担当 |
|---|---|
| `ReplayFileLoader` | `RecordingFileReader` を呼び出し、タイムラインへ変換する |
| `ReplayTimeline` | セッション情報とイベント列から開始時刻・終了時刻・再生期間を導出する |
| `ReplayCursor` / `ReplayState` | 注入された経過時刻に対する再生位置と状態遷移を管理する |
| `RecordingSnapshot.fromFields` | `SNAPSHOT` イベントの平坦なフィールドを不変スナップショットへ復元する |

## データ契約

- `ReplayTimeline` は `RecordingFile` の `sessionId` / `createdAtNanos` / `events` を保持する。
  イベント列は defensive copy とし、不変データとして扱う。
- 開始時刻は先頭イベントの `timestampNanos`、終了時刻は末尾イベントの
  `timestampNanos` とする。イベントが空の場合は両方 `createdAtNanos` とし、
  再生期間は 0 とする。
- イベント時刻は非減少、連番は厳密に増加しなければならない。
  バッファ破棄による連番の欠損は許可し、タイムライン上も欠損のまま保持する。
- 再生時刻は `System.nanoTime()` ではなく呼び出し側が `advanceTo(elapsedNanos)` へ渡す。
  カーソルはスケジューラを持たず、同じ入力に対して同じイベント列を返す。
- カーソル状態は `IDLE` / `PLAYING` / `PAUSED` / `ENDED` の 4 種類とする。
  `ENDED` からの再開は暗黙に行わず、`reset()` または `seek()` を要求する。
- `RecordingSnapshot.fromFields` は必須キーが不足した場合に `null` を返す。
  数値・真偽値・プレイヤー情報が不正な場合は日本語の `IllegalArgumentException` を投げる。

## このスライスで扱わないこと

- Bukkit / Paper 上の実再生、エンティティやブロックの再構築。
- `/serverreplay replay` コマンド、`replay.enabled` 設定、プラグインモジュール登録。
- 圧縮、SQLite インデックス、チャンク分割、暗号化、マイグレーション。
- デバッガー、タイムトラベル、カメラ、解析、Developer API。

## 検証方針

writer → reader → timeline → cursor を一時ストリームと注入時刻で往復させ、
サーバーなしの単体テストで次を確認する。

- タイムラインの開始・終了・期間、空ファイル、連番欠損、不正な順序の拒否。
- カーソルの初期状態、時刻シーク、範囲外シーク、再生中のイベント抽出、末尾到達。
- スナップショットの `toFields()` → `fromFields()` 往復、0 人、必須キー不足、不正値の拒否。
- 破損した `.srr` が `RecordingFormatException` として拒否されること。

検証が完了するまで、再生機能を「利用可能」とは記載しない。

## 検証結果（PR #11）

PR #11 はマージコミット `82dfba2` で `main` へ統合されました。ASCII junction `C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii` から次のコマンドを実行しています。

| コマンド | 結果 |
|---|---|
| `.\gradlew.bat clean build --rerun-tasks --console=plain --no-daemon` | `BUILD SUCCESSFUL in 34s`。23 スイート / 86 テスト / failures 0 / errors 0 / skipped 0。 |
| `.\gradlew.bat test --console=plain --no-daemon` | `BUILD SUCCESSFUL in 22s`。86 件すべて PASSED。 |
| `git diff --check` | 異常なし。 |

PR の必須チェックは `build` が 43 秒、`test` が 51 秒で pass しました。マージ後の `main` では Build run `45363530325`（1m0s）と Test run `45363530170`（1m21s）が success です。

この検証はサーバーなしのデータ処理に限定されます。Paper サーバー、Bukkit モック、ブラウザ、E2E、full integration suite、`/replay` コマンドは未実行です。

時刻指定のスナップショット検索は [スナップショット索引設計](PHASE2_SNAPSHOT_INDEX.md) の追加スライスとして実装・検証済みです。
カーソルと索引を統合したサーバー不要の再生セッションは [再生セッション設計](PHASE2_SESSION_DESIGN.md) に記録しています。
スナップショットとイベントから状態を導出する変換は [状態投影設計](PHASE2_PROJECTION_DESIGN.md) に記録しています。
サーバー統合の契約は [サーバー統合設計](PHASE2_SERVER_INTEGRATION_DESIGN.md) に記録しており、そのサーバー不要スライスとして `ReplayPaths` と `ReplayRunner` を実装・検証しました。
