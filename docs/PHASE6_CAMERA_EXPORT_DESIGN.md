# Phase 6 カメラ／シネマティック／エクスポート設計（コアと `/sr export` 接続）

## 目的

Phase 6「camera / cinematic / export」のサーバー不要コアと、そのコマンド接続を定義する。
記録済みセッションのスナップショット姿勢から決定論的なカメラ経路を作り、シネマティック文書を
固定形式のテキストとして安全に書き出す。`/sr export` は保存済みファイルを明示指定してそのコアを呼び出す。
UI、実カメラ、レンダリング、動画・画像出力、インポートは含まない。

## 基本方針

- 公開済みの `ReplayTimeline` / `ReplaySession` / `ReplayProjectedState` と、スナップショット由来の
  `ReplayPlayerPose` / `ReplayEntityPose` だけを利用する。
- 経過時刻は `ReplaySnapshotEntry.elapsedNanos` を使う。`RecordingEvent.timestampNanos` は絶対時刻なので
  混同しない。
- `session.stateAt(elapsedNanos)` で投影状態を取得する。このメソッドはカーソルを変更しないため、
  経路を構築しても再生位置は動かない。
- 連続移動の補間、視野角（FOV）、実際のカメラエンティティ、ワールド変更、描画は扱わない。
- NMS、サーバー内部、パケットには触れない。`ReplayService` の公開契約は変更しない。
- 利用者向け文字列は `Messages` の日本語カタログへ集約し、例外本文や filesystem の詳細を送信しない。
- `RecordingFormat.VERSION` は変更せず、`.srr` 形式に新しいフィールドを追加しない。
- 出力は依存追加なしの決定論的な LF テキスト `.camera.txt` のみとする。

## コア構成

| クラス | 役割 |
|---|---|
| `CameraLimits` | 文字列・座標・姿勢・フレーム数・出力サイズの上限と検証 |
| `ReplayCameraFrame` | 経過時刻、連番、姿勢、追跡対象、ワールドを持つ不変な 1 フレーム |
| `ReplayCameraPath` | 時刻と連番の昇順を保証する不変な経路。`atOrBefore` を提供 |
| `ReplayCameraPlanResult` | `Success(path)` / `Failure(reason)` の結果型 |
| `ReplayCameraPlanner` | スナップショットから `ReplayCameraPath` を構築 |
| `ReplayCinematicScript` | セッション、ワールド、長さ、経路、マーカーを持つ不変な文書 |
| `ReplayCinematicExporter` | 文書をテキストへ変換し、検証済みパスへ書き出す |
| `ReplayExportPaths` | エクスポート先を記録ディレクトリ直下の固定拡張子へ解決 |
| `ReplayExportPathResult` / `ReplayExportResult` | パス解決と書き込みの結果型 |
| `ReplayExportWriter` | 一時ファイル経由で atomic に書き込む（非対応環境では置換移動） |

`ReplayCameraFrame` と `ReplayCameraPath` は渡されたコレクションを防御的にコピーする。
フレームの順序は「経過時刻が後、または同一時刻で連番が後」を要求し、逆順は生成時に拒否する。

## カメラ経路

`ReplayCameraPlanner.plan(session, focus, intervalMillis)` は `session.snapshotIndex.entries` を昇順に巡り、
直前の採用時刻から `intervalMillis` 以上進んだスナップショットだけをフレームにする。既定の間隔は
1000 ミリ秒である。同じスナップショット時刻のフレームは連番で順序を決める。

追跡対象の選択は次の通り。

- `focus` が null：各スナップショットの `playerPoses` から、名前→UUID の辞書順で最初のプレイヤー。
  プレイヤーがいなければ `entityPoses` から種別→UUID の辞書順で最初のエンティティ。
- `focus` 指定：UUID、プレイヤー名、またはエンティティ種別の完全一致。プレイヤーを先に探し、
  見つからなければエンティティを探す。該当がなければそのスナップショットは飛ばす。

各フレームは対象の x / y / z / yaw / pitch をそのまま保持する。補間も視点変更も行わない。
経路が空、間隔が 0 以下、追跡対象や姿勢が不正、件数や時刻が上限超過の場合は
`ReplayCameraPlanResult.Failure` で理由を返す。例外文を利用者へ直接渡す契約ではない。

## シネマティック文書

`ReplayCinematicScript` は `schemaVersion = 1` 固定で、次を保持する。

- `sessionId`：エクスポート元を識別する文字列。
- `world`：スナップショット由来のワールド名。
- `durationNanos`：タイムラインの長さ（0 以上）。
- `path`：カメラ経路。
- `markers`：スナップショット時刻と連番を持つ最大 256 件のマーカー。

`ReplayCinematicExporter.toText` は同一入力から常に同一の UTF-8 / LF テキストを返す。
数値は `Locale.ROOT` と `%.6f` で固定する。空白は `\s`、バックスラッシュは `\\`、
改行・復帰・タブは `\n` / `\r` / `\t` にエスケープする。ただし入力検証で制御文字は
事前に拒否されるため、通常の入力に改行は現れない。

出力形式は次の順である。

```text
SRREPLAY-CAMERA 1
session <id>
world <world>
duration-ns <nanos>
frames <count>
frame <elapsed-ns> <sequence> <x> <y> <z> <yaw> <pitch> <uuid> <name|-> <type|-> <world>
markers <count>
marker <elapsed-ns> <sequence> <world>
END
```

## 上限とパス検証

| 項目 | 上限 |
|---|---|
| カメラフレーム | 256 |
| マーカー | 256 |
| 文字列（セッション ID、ワールド名、追跡対象） | 128 文字、空不可、制御文字不可 |
| 出力 | UTF-8 で 8 MiB |

`ReplayExportPaths.resolve` は `[A-Za-z0-9_-]+\.camera\.txt` だけを受け付け、
`Path.toAbsolutePath().normalize()` と `toRealPath()` で記録ディレクトリ外と外部リンクを拒否する。
生の入力パスをファイル API へ渡さない。`ReplayExportWriter` は解決済みパスだけへ書き込み、
一時ファイルを atomic move で公開する。書き込み失敗時は一時ファイルを削除し、
例外本文を利用者へ返さず日本語の理由のみを保持する。

## コマンド接続

`/sr export <file> [focus] [interval-millis]` を追加した。`serverreplay.status` 権限を要求し、
既存の `ReplayService` や記録状態を変更しない。引数の範囲は 1〜3 個で、それ以外はヘルプを表示する。
`focus` は省略可能で、空文字は拒否する。`interval-millis` も省略可能で、省略時は
`ReplayCameraPlanner.DEFAULT_INTERVAL_MILLIS`（1000）を使い、数値変換失敗と 0 以下は拒否する。

入力は既存の `ReplayPaths.resolve` で検証し、`ReplayFileLoader` で読み込む。出力名は入力名から
`.srr` を除き、`ReplayExportPaths.EXTENSION`（`.camera.txt`）を付けて機械的に導出する。
文書の `sessionId` は拡張子を除いた入力名、ワールドは先頭フレームのワールド、
長さは `ReplayTimeline.durationNanos`、マーカーはスナップショット索引の先頭から最大 256 件である。

| クラス | 役割 |
|---|---|
| `CameraSessionSource` / `CameraSessionResult` | 入力セッションの読み込み境界。パス拒否と読み込み失敗を分類 |
| `ReplayFileCameraSessionSource` | `ReplayPaths` と `ReplayFileLoader` を使う実装 |
| `CinematicExportTarget` | 文書の書き込み境界 |
| `ReplayFileCinematicExportTarget` | `ReplayCinematicExporter` を使う実装 |
| `ExportSubcommand` | 権限・引数・経路生成・文書生成・書き込みと日本語応答を順序立てて実行 |

`ServerReplay` は既定の記録ディレクトリから `ReplayFileCameraSessionSource` と
`ReplayFileCinematicExportTarget` を生成し、`CommandModule` と `ServerReplayCommand` を通じて注入する。
依存が無い場合は利用不可の日本語を返す。経路生成・文書生成・書き込みの失敗は共通の失敗メッセージに
変換し、内部例外の本文を利用者へ渡さない。

## 対象外

- UI、実際のカメラ／ワールドへの適用、操作イベントの再生。
- 連続移動の補間、FOV、レンダリング、動画・画像出力、比較、インポート、検索。
- Paper 実サーバー、Bukkit mock、ブラウザ、E2E、フル統合スイート、in-game コマンドによる検証。
- 一般提供、サポートティア、バージョン互換性の主張。

## 検証

サーバー不要テストのみを実行した。実行時刻は 2026-11-26。
Windows の非 ASCII パス問題を避けるため、Gradle は
`C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii` の junction 経由で実行した。

- `& 'C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii\gradlew.bat' compileKotlin compileTestKotlin --console=plain --no-daemon`
  → 実装直後のフル実行は `BUILD SUCCESSFUL in 28s`、最終再実行は `BUILD SUCCESSFUL in 8s`（up-to-date）。
- `& 'C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii\gradlew.bat' test --rerun-tasks --console=plain --no-daemon`
  → 中途はテストのサンプル時刻が既定間隔と一致せず 2 件失敗。修正後の最終実行は
  `BUILD SUCCESSFUL in 38s`、`TESTS=316 FAILURES=0 ERRORS=0 SKIPPED=0 XML_FILES=51`。
- `& 'C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii\gradlew.bat' build --console=plain --no-daemon`
  → 最終実行は `BUILD SUCCESSFUL in 11s`（`verifyJarContents` と `check` を含む）。
- `git diff --check` → 差分警告なし。

コアのサーバー不要テストは 16 件（カメラ経路 8、エクスポート 5、パス検証 3）、
コマンド接続の追加テストは 15 件（`ExportSubcommand` 8、入力境界 3、出力境界 2、
コマンド登録 1、メッセージ 1）である。実サーバー、Bukkit mock、ブラウザ、E2E、
フル統合スイート、in-game コマンドは未実施である。
