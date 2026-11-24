# Phase 2 サーバー統合設計（Paper スモーク未検証）

## 目的

サーバー不要リプレイコアを、Bukkit / Paper のライフサイクル、設定、コマンド、
スケジューラへ接続する方法を定義する。コア、設定、メッセージ、Bukkit 側の
`ReplayService` / `ReplayModule` / `ReplaySubcommand` は実装済みである。
ただし、実 Paper サーバー上での再生コマンドとタスク動作は未検証であり、
リプレイ再生が利用可能であるとは主張しない。

## 前提とする実装済みコア

- `ReplayFileLoader` / `ReplayTimeline`：`.srr` の読み込みと時刻・連番の検証。
- `ReplayCursor` / `ReplayState`：注入された経過時刻だけに依存する状態遷移。
- `ReplaySnapshotIndex` / `ReplaySession` / `ReplayFrame`：時刻指定のスナップショット検索とセッション。
- `ReplayStateProjector` / `ReplayProjectedState`：スナップショットとイベントからの状態投影。

これらは Bukkit に依存せず、同じ入力から同じ結果を返す。サーバー側はこのコアを呼び出すだけとし、
コアへ Bukkit オブジェクトや実時刻を直接渡さない。

## 対象範囲（実装済み・Paper 未検証）

| コンポーネント | 担当 |
|---|---|
| `ReplayPaths` | 利用者指定のファイル名を検証し、記録ディレクトリ配下へ解決する |
| `ReplayRunner` | 注入された単調時計と経過時刻で `ReplaySession` を進めるサーバー不要の駆動部 |
| `ReplayService` | 読み込み・再生状態・スケジューラタスクを管理する Bukkit 側の service |
| `ReplayModule` | `ModuleManager` への登録とライフサイクル反映 |
| `ReplaySubcommand` | `/sr replay` の権限・引数検証・応答 |
| `ConfigParser` 拡張 | `replay.*` 設定の型付き読み込みと検証 |
| `Messages` / `ConsoleMessages` 拡張 | プレイヤー向け・コンソール向けの日本語応答 |

表のコンポーネントはすべて実装済みである。`ReplayService` は
`ReplayScheduler` の境界越しに Bukkit スケジューラを使い、
Bukkit モックではなく fake scheduler でサーバー不要に検証している。

## 設定契約

- `replay.enabled`（既定 `false`）：false の場合、`ReplayModule` は何も登録しない。
- `replay.tick-interval-ticks`（既定 `1`、許可範囲 `1`〜`20`）：再生更新間隔。
  上限を超える値は起動時および再読み込み時に拒否する。
- `replay.default-file`（既定なし）：`start` にファイル名を省略した場合に使うファイル名。
  設定されていなければ省略時にエラーを返す。
- ファイル名は `[A-Za-z0-9_-]+\.srr` のみを許可する。`/`、`\`、`..`、絶対パス、
  記録ディレクトリ外へ解決される値は拒否する。
- 解決後の正規パスは `plugins/ServerReplay/records` の正規パス配下でなければならない。
- 読み込み前にファイルサイズを確認し、上限を超える場合は読み込まない。上限は
  `replay.max-file-size-mib`（既定 `64`）で設定する。
- 設定が不正な場合は fail closed とし、再生モジュールを初期化しない。
  再生中に再読み込みが要求された場合は、まず再生を停止してから設定を適用する。
- `ConfigParser` は上記のキーを型付きで読み込み、`config.yml` にも安全側の既定値を記載済みである。
  `replay.default-file` は未設定を許容し、設定された場合のみファイル名形式を検証する。

## 権限とコマンド契約

- 新しい権限 `serverreplay.replay`（`default: op`）を `plugin.yml` に追加する。
  `start` / `pause` / `stop` / `seek` はこの権限を要求する。
- `status` は既存の `serverreplay.status` を要求する。
- コマンド形式は `/sr replay <status|start|pause|stop|seek>` とする。
  `start [file]` のファイル名は省略可能で、省略時は `replay.default-file` を使う。
- `seek <millis>` はミリ秒で受け取り、`Math.multiplyExact` でナノ秒へ変換する。
  負値・オーバーフロー・範囲外は日本語の理由で拒否する。
- 引数が不正な場合は使用方法を表示する。権限がない場合は既存の
  `Messages.noPermission()` と同じ日本語応答を返す。
- プレイヤーへは内部例外や絶対パスを表示しない。詳細はコンソールへ日本語で記録する。

## スレッドとライフサイクル

- モジュール登録順は `Configuration` → `Recording` → `Replay` → `Command` とする。
  コマンドが `ReplayService` を注入できるように、`Command` は `Replay` より後に置く（実装済み）。
- ファイル読み込みは非同期スケジューラで行い、完了結果をメインスレッドへ渡してから
  `ReplaySession` を生成する。読み込み中は `status` と `stop` 以外を拒否する。
- 再生更新はメインスレッドのスケジューラで行い、各 tick に
  `ReplayRunner.tick()` を呼び出す。コア側はスケジューラを持たない。
- 時計は `() -> Long` の単調ナノ秒を注入する。開始時に基準時刻を取り、
  `elapsedNanos = current - startedAt` を `Math.subtractExact` で求める。
  `System.currentTimeMillis()` は使用しない。
- 停止、プラグイン無効化、設定再読み込みの順に、タスクを先にキャンセルし、
  その後で service の状態を破棄する。無効化後にコールバックが残らないようにする。

## 出力契約

- `ReplayRunner` は `ReplayFrame` と、必要に応じて `ReplayProjectedState` を sink へ渡す。
  sink は Bukkit 側に置き、コアは送信先を知らない。
- Phase 2 のサーバー側出力は状態表示と日本語メッセージに限定する。
  プレイヤー、エンティティ、ブロック、ワールドへの変更は行わない。
- 更新表示は毎 tick ではなく、状態変化時または最大 1 秒に 1 回に抑える。
- 破損ファイル、必須情報不足、不正値が発生した場合はセッションを開始せず、
  `FAILED` 状態で停止する。部分的に再生を続けない。

## セキュリティ

- ファイル入力は利用者指定のファイル名だけとし、生のパス文字列をファイル API へ渡さない。
- 権限チェックはコマンドの実行前に失敗する。権限不足での状態変更は行わない。
- NMS やサーバー内部へアクセスせず、Paper API の公開機能だけを使う。
- 公開 HTTP エンドポイント、シークレット、実ホスト名は導入しない。
- 実ワールドを変更しないため、再生による地形改変やブロック改変は発生しない。

## 検証方針（サーバー不要テストは実行済み、Paper スモークは未実行）

- サーバー不要の単体テストで、注入時刻による進行、pause / stop / seek、
  二重開始で基準時刻が変わらないこと、経過時刻のオーバーフロー拒否を確認する（実行済み、8 件）。
- ファイル名検証の単体テストで、区切り文字、`..`、絶対パス、有効名を確認する（実行済み、3 件）。
- 設定の単体テストで、既定値、型、間隔の範囲、ファイル名形式、上限を確認する（追加 4 件、既存 1 件も拡張）。
- メッセージの単体テストで、日本語、プレフィックス、色コードなしを確認する（実行済み、2 件）。
- fake scheduler による service テストで、非同期読み込み、メインスレッド完了、
  タスクキャンセル、一時停止と再開、破損ファイルの fail closed を確認する（実行済み、8 件）。
- コマンドテストで、権限拒否、引数検証、応答、補完を確認する（実行済み、6 件）。
- Bukkit モックは使用していない。Paper スモークで、プラグイン有効化、
  `replay.enabled: true`、権限のある実コマンド、停止時のタスク解除を確認してから、
  初めて利用可能と記載する。
- 現時点ではサーバー不要テストのみ実行済みで、実 Paper サーバー上での再生は未実行である。

## このスライスで扱わないこと

- Paper スモーク、Bukkit モック、実プレイヤーによるコマンド実行。
- プレイヤー / エンティティ / ブロックの実再生とワールド再構築。
- デバッガー、カメラ、解析、永続化、暗号化、マイグレーション。
- 「`/sr replay` が利用可能」というユーザー向けの主張。

## 検証結果（ReplayPaths）

| コマンド | 結果 |
|---|---|
| `.\gradlew.bat test --tests "*ReplayPathsTest" --console=plain --no-daemon` | `BUILD SUCCESSFUL in 14s`。3 件すべて PASSED。 |
| `.\gradlew.bat clean build --rerun-tasks --console=plain --no-daemon` | `BUILD SUCCESSFUL in 22s`。28 スイート / 113 テスト / failures 0 / errors 0 / skipped 0。 |
| `git diff --check` | 出力なし。 |

この検証はサーバー不要のパス解決に限定される。Bukkit モック、Paper スモーク、コマンド実行は未実行である。

## 検証結果（ReplayRunner）

| コマンド | 結果 |
|---|---|
| `.\gradlew.bat test --tests "*ReplayRunnerTest" --console=plain --no-daemon` | `BUILD SUCCESSFUL in 16s`。8 件すべて PASSED。 |
| `.\gradlew.bat clean build --rerun-tasks --console=plain --no-daemon` | `BUILD SUCCESSFUL in 39s`。29 スイート / 121 テスト / failures 0 / errors 0 / skipped 0。 |

この検証は注入時計によるサーバー不要の再生駆動に限定される。Bukkit スケジューラ、
Paper スモーク、実コマンドは未実行であり、リプレイ再生が利用可能であるとは主張しない。

## 検証結果（replay.* 設定と日本語メッセージ）

| コマンド | 結果 |
|---|---|
| `.\\gradlew.bat test --tests "*ConfigParserTest" --tests "*ConfigManagerValuesTest" --tests "*MessagesTest" --console=plain --no-daemon` | `BUILD SUCCESSFUL in 27s`。20 件すべて PASSED。 |
| `.\\gradlew.bat clean build --rerun-tasks --console=plain --no-daemon` | `BUILD SUCCESSFUL in 40s`。29 スイート / 127 テスト / failures 0 / errors 0 / skipped 0。 |
| `git diff --check` | 出力なし。 |

この検証は設定パーサー、設定マップ変換、日本語メッセージに限定される。

## 検証結果（Bukkit 統合・サーバー不要テスト）

| コマンド | 結果 |
|---|---|
| `.\gradlew.bat test --tests "*ServerReplayCommandTest" --tests "*ReplaySubcommandTest" --tests "*ReplayServiceTest" --console=plain --no-daemon` | `BUILD SUCCESSFUL in 24s`。15 件すべて PASSED。 |
| `.\gradlew.bat clean build --rerun-tasks --console=plain --no-daemon` | `BUILD SUCCESSFUL in 44s`。31 スイート / 141 テスト / failures 0 / errors 0 / skipped 0。 |
| `git diff --check` | 出力なし。 |

この検証は fake scheduler と Bukkit 型の Proxy を使ったサーバー不要テストに限定される。
Bukkit モック、Paper スモーク、実プレイヤーによるコマンド実行は未実行であり、
リプレイ再生が利用可能であるとは主張しない。
