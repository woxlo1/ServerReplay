# Phase 2 再生セッション設計

## 目的

`ReplayCursor` と `ReplaySnapshotIndex` を統合し、サーバーなしで再生位置・イベント抽出・
その時点のスナップショットを一つのセッションとして扱えるようにする。
Bukkit / Paper のスケジューラ、コマンド、設定、UI には依存しない。

## 対象範囲

| コンポーネント | 担当 |
|---|---|
| `ReplayFrame` | 指定時刻までに発生したイベントと、その時点のスナップショットの不変な組 |
| `ReplaySession` | タイムライン、カーソル、スナップショット索引をまとめた状態遷移と現在状態の提供 |

## データ契約

- `ReplaySession` は `ReplayTimeline` を受け取り、内部で `ReplayCursor` と
  `ReplaySnapshotIndex` を生成する。
- 時刻は `System.nanoTime()` を使用せず、呼び出し側が `advanceTo(elapsedNanos)` へ渡す。
- `start()` / `pause()` / `reset()` / `seek()` / `seekElapsed()` はカーソルへ委譲する。
- `advanceTo(elapsedNanos)` は再生中の場合のみ `ReplayFrame` を返す。
  再生中でない場合は null を返し、状態は変更しない。
- `ReplayFrame.events` はカーソルがその時刻までに抽出したイベント列の defensive copy。
- `ReplayFrame.snapshot` は指定時刻以前で最新のスナップショット。存在しなければ null。
- `currentSnapshot()` は現在の再生位置の経過時刻におけるスナップショットを返す。
- 空タイムラインの `advanceTo()` は空イベント・null スナップショットのフレームを返し、
  状態を `ENDED` にする。
- `ENDED` からの再開は暗黙に行わず、`reset()` または `seek()` を要求する。

## このスライスで扱わないこと

- Bukkit スケジューラ、Paper のタスク、`/replay` コマンド、設定、UI。
- プレイヤー / エンティティ / ブロックの実再生とワールド再構築。
- スナップショットの再適用、イベントの再適用、デバッガー、カメラ、解析。
- セッションの永続化、暗号化、マイグレーション。

## 検証方針

writer → reader → timeline → session を一時ストリームと注入時刻で往復させ、
サーバーなしの単体テストで次を確認する。

- 初期状態、`start()` / `pause()` / `reset()` / `seek()` の遷移。
- 指定時刻までのイベント抽出と、その時点のスナップショットの一致。
- 再生中でない場合の null、空タイムライン、範囲外時刻の拒否。
- フレームのイベント列 defensive copy。
- `ENDED` からの明示的な再開。

検証が完了するまで、プレイヤー向けの再生機能が利用可能とは記載しない。

## 検証結果（PR #15）

PR #15 は 2026-11-24T09:37:18Z に `main` へマージされました。head は `b47f755`、マージコミットは `ba6e09d9aadc4dc77173a9aabed0f271ac78bf20` です。ASCII junction `C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii` から次のコマンドを実行しています。

| コマンド | 結果 |
|---|---|
| `.\gradlew.bat test --console=plain --no-daemon` | `BUILD SUCCESSFUL in 18s`。101 件すべて PASSED。 |
| `.\gradlew.bat clean build --rerun-tasks --console=plain --no-daemon` | `BUILD SUCCESSFUL in 34s`。25 スイート / 101 テスト / failures 0 / errors 0 / skipped 0。 |
| `git diff --check` | 異常なし。 |

PR の必須チェックは `build` が 47 秒（run `45366903726` / job `138350852893`）、`test` が 57 秒（run `45366903901` / job `138350853640`）で pass しました。マージ後の `main` では Build run `45366942239`（1m7s）と Test run `45366942201`（1m20s）が success です。

この検証はサーバーなしのデータ処理に限定されます。Paper サーバー、Bukkit モック、ブラウザ、E2E、full integration suite、`/replay` コマンドは未実行です。
