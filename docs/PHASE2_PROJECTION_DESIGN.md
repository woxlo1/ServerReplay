# Phase 2 状態投影設計

## 目的

`RecordingSnapshot` を起点に、その後に発生した記録済みイベントをサーバーなしで適用し、
指定時刻時点の観測可能な状態を決定論的に導出する。Bukkit / Paper のワールドや
エンティティは変更しない。

## 対象範囲

| コンポーネント | 担当 |
|---|---|
| `ReplayProjectedState` | スナップショットとイベント適用後の不変な状態 |
| `ReplayBlockPosition` | ブロック変更の座標 |
| `ReplayStateProjector` | スナップショットへイベントを順に適用する変換処理 |

## データ契約

- 投影は `RecordingSnapshot` を必須とする。スナップショットの `world` / `timeTicks` /
  `raining` / `thundering` をそのまま保持する。
- 初期プレイヤー集合はスナップショットのプレイヤー名から生成する。
  同時にスナップショットの `PlayerSnapshot` を `ReplayPlayerPose` へ変換し、
  UUID 文字列をキーにした `playerPoses` を生成する。スナップショットはブロックを
  保持しないため、初期ブロック変更は空とする。
- `PLAYER_JOIN` / `PLAYER_QUIT` は `player` フィールドでプレイヤー集合を更新する。
  `PLAYER_QUIT` は同名の `playerPoses` も取り除く。`PLAYER_JOIN` は姿勢を追加しない。
- `BLOCK_PLACE` は `block_type` と `x` / `y` / `z` から配置を記録する。
  `BLOCK_BREAK` は同じ座標を破壊済みとして記録する。
- スナップショットと異なるワールドのイベント、未知種別、`SNAPSHOT` イベントは適用せず、無視数に数える。
  ワールド名が null のイベントは適用対象とする。
- 既知種別で必須フィールドが不足または不正な場合は、連番を含む日本語の
  `IllegalArgumentException` を投げる。
- イベント列の連番は厳密に増加しなければならない。
- `playerNames` と `blockChanges` は不変コピーとして返す。
- `blockChanges` の値が null の座標は破壊済み、文字列は配置されたブロック種別を表す。

## セッションとの統合

- `ReplaySession.stateAt(elapsedNanos)` は、その時刻以前で最新のスナップショットを選び、
  同じスナップショット時刻以降・指定時刻以前のイベントを適用して状態を返す。
- 対象スナップショットが存在しない場合は null を返す。
- このメソッドはカーソル状態を変更せず、同じ時刻から常に同じ状態を返す。

## このスライスで扱わないこと

- Bukkit スケジューラ、Paper のタスク、`/replay` コマンド、設定、UI。
- ワールドやエンティティの実体化、スナップショットの実サーバーへの再適用。
- ブロックの初期状態保持、コンテナ内容、チャット、移動、エンティティの補間。
- 投影結果の永続化、暗号化、マイグレーション。

## 検証方針

writer → reader → timeline → projector を一時ストリームと注入時刻で往復させ、
サーバーなしの単体テストで次を確認する。

- スナップショットだけからの初期状態。
- 参加・退出によるプレイヤー集合の更新。
- 配置・破壊によるブロック変更の記録。
- 他ワールド・未知種別・`SNAPSHOT` イベントの無視と計数。
- 必須情報不足、不正値、連番逆順の拒否。
- `stateAt()` がカーソルを動かさず、同じ時刻に同じ状態を返すこと。

検証が完了するまで、プレイヤー向けの再生機能が利用可能とは記載しない。

## 検証結果（PR #18）

PR #18 は 2026-11-24T09:51:55Z に `main` へマージされました。head は `ce78443`、マージコミットは `05917925985f78513f0e9cd946e33bd6690a5e91` です。ASCII junction `C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii` から次のコマンドを実行しています。

| コマンド | 結果 |
|---|---|
| `.\gradlew.bat test --console=plain --no-daemon` | `BUILD SUCCESSFUL in 20s`。109 件すべて PASSED。 |
| `.\gradlew.bat clean build --rerun-tasks --console=plain --no-daemon` | `BUILD SUCCESSFUL in 37s`。26 スイート / 109 テスト / failures 0 / errors 0 / skipped 0。 |
| `git diff --check` | 異常なし。 |

PR の必須チェックは `build` が 1m0s（run `45369223461` / job `138358833502`）、`test` が 54s（run `45369223435` / job `138358833557`）で pass しました。マージ後の `main` では Build run `45369234965`（1m17s）と Test run `45369234970`（1m18s）が success です。

この検証はサーバーなしのデータ処理に限定されます。Paper サーバー、Bukkit モック、ブラウザ、E2E、full integration suite、`/replay` コマンドは未実行です。
