# 全パイプライン統合検証設計（サーバー不要）

## 目的

記録境界から再生適用 port までを、サーバー不要の実コンポーネントだけで一続きに検証する。
Bukkit mock、実 Paper、他プラグインの実呼び出し、ブラウザ、E2E、in-game コマンドを使わない。
この文書は「サーバー不要コンポーネントの接続検証」を記録するものであり、
フル統合スイート、実サーバー CI、サポートティア、一般提供を意味しない。

## 対象範囲

以下の経路を同じテスト内で通す。

1. `EventRecorder` / `SnapshotRecorder` が記録境界へ値を渡す。
2. `RecordingSession` が連番と注入時刻を付け、`RecordingBuffer` が FIFO で保持する。
3. `RecordingStorage` が形式 v1 の `.srr` を一時ファイルから完成ファイルへ公開する。
4. `ReplayFileLoader` / `ReplayTimeline` がファイルを読み込み、開始時刻・終了時刻・期間を導出する。
5. `ReplaySession` / `ReplayCursor` / `ReplaySnapshotIndex` が注入経過時刻でフレームを進める。
6. `ReplayStateProjector` がスナップショットへイベントを適用する。
7. 実 `ReplayBlockPlaybackPlanner` / `ReplayContainerPlaybackPlanner` /
   `ReplayContainerChangePlaybackPlanner` / `ReplaySignPlaybackPlanner` /
   `ReplayPlayerPlaybackPlanner` / `ReplayEntityPlaybackPlanner` /
   `ReplayChatPlaybackPlanner` が検証済みの適用計画を作る。
8. `ReplayService` が fake scheduler、fake `ReplayWorldGateway`、fake `ReplayPlaybackTarget` を通して
   適用と終了時清掃を行う。

Bukkit adapter（`BukkitReplayPlaybackTarget`、`MultiverseReplayWorldGateway`、
`BukkitReplayScheduler`）は経路に含まれない。

## 決定論的 fixture

`src/test/kotlin/com/woxloi/serverreplay/integration/FullPipelineFixture.kt` に固定値を置く。

- セッション ID: `fullpipe`
- ファイル名: `fullpipe.srr`
- 作成時刻: `1_000` ナノ秒
- 記録時刻: `1_000` / `1_010` / `1_020` / `1_030` / `1_040` / `1_050` ナノ秒
- イベント列: `SNAPSHOT` → `PLAYER_JOIN` → `BLOCK_PLACE` → `CONTAINER_CHANGE`
  → `PLAYER_CHAT` → `BLOCK_BREAK`
- タイムライン期間: `50` ナノ秒
- ファイル全体の SHA-256:
  `b433c19cfa1abc89b9493bb1fc4b2c5fffd0ce3d49671cf653484e5e83b8b37e`

スナップショットは参加者 1 名、エンティティ 1 体、地形 2 ブロック、コンテナ 1 台、看板 1 枚を持つ。
時計、乱数、現在時刻、スレッド順に依存する値は使わない。

## 検証した境界

`FullPipelineIntegrationTest` の 4 件で次を確認する。

- fixture が固定時刻・固定順で形式 v1 ファイルへ書き出され、全バイト SHA-256 が固定値と一致する。
- 読み込んだタイムラインのセッション ID、作成時刻、期間、イベント種別、連番が期待値と一致する。
- fake scheduler を 5 回進めると 5 フレームへイベントが分割され、自然終了で反復タスクが解除される。
- 専用ワールド gateway が `isAvailable` → `create` → `enter` → `exit` → `delete` の順で呼ばれ、
  target が同じワールド ID に対して `reset` を 1 回受け取る。
- 初期地形 2 ブロック、配置 1 ブロック、破壊 1 ブロックの最終状態が期待どおりであり、
  同じ座標の初期地形がイベント変更で上書きされる。
- コンテナ初期内容、コンテナ操作後の最新内容、看板 2 行、参加者姿勢、エンティティ姿勢、
  チャット 1 件がそれぞれ fake target へ渡る。
- 破損ファイルでは読み込み失敗となり、反復タスクは登録されず、target は一切呼ばれない。
  gateway は `isAvailable` のみで、ワールド作成・移動・削除は行わない。
- 記録境界が制御文字入りチャットと範囲外コンテナ座標を拒否し、有効なイベントだけが
  完成ファイルへ保存される。ドロップ件数は 0 である。

## 実行した検証

2026-11-28、Windows 11、JDK 21、Gradle 8.10.2 Wrapper。
日本語を含む絶対パスでは Gradle test worker がテストクラスを読み込めないため、
`C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii` の ASCII ジャンクションから実行した。
OneDrive 配下の古い `build` ディレクトリは事前に PowerShell で削除した。

| コマンド | 結果 |
|---|---|
| `.\gradlew.bat clean test --tests 'com.woxloi.serverreplay.integration.*' --console=plain --no-daemon` | `BUILD SUCCESSFUL`。`FullPipelineIntegrationTest` 4 件すべて `PASSED`（同じパターンで `ServerRecordingLayoutTest` 14 件も実行） |
| `.\gradlew.bat clean build --console=plain --no-daemon` | `BUILD SUCCESSFUL`。`verifyJarContents` 成功 |
| XML 集計 | `XML_FILES=71 TESTS=479 FAILURES=0 ERRORS=0 SKIPPED=0` |
| `git diff --check` | exit 0、出力なし |

## 今回のスライスで検証しないこと

- 実 Paper / Bukkit mock / Multiverse-Core / 他プラグインの実呼び出し。
- ブラウザ、E2E、フル統合スイート、in-game コマンド、実サーバー CI。
- サポートティア、一般提供、複数 Minecraft バージョン、複数サーバー実装。
- 完全な NBT、連続移動、AI、全ワールド再構築。

サーバー不要の 4 件と全体ビルドの成功は、上記コンポーネントの接続確認に限定される。
