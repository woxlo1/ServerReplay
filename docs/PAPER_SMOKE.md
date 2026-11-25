# Paper スモーク検証

## リプレイ再生の検証状況（2026-11-25）

2026-11-25 の再スモークで、`replay.enabled: true` の Paper 1.21.8 build 60 上において
権限付き `/sr replay` の `status` / `start` / `pause` / `seek` / 再開 / `stop`、
不正パス拒否、停止後のタスク解除、ワールド非改変を確認しました。
初回 `status` が「無効」を返す不具合は PR #26 で修正し、修正後の JAR で再確認しています。

ただし、これはstatus/log のみの Phase 2 スモークです。プレイヤー、エンティティ、
ブロックの実再生、ワールド再構築、サポートティア、一般提供は主張しません。

## 2026-11-24 の検出結果

`paper-1.21.8-60.jar`（SHA-256 `8de7c52c3b02403503d16fac58003f1efef7dd7a0256786843927fa92ee57f1e`）を
一時ディレクトリで起動し、ビルド済み JAR を `plugins/` へ配置して有効化を試みました。

結果は失敗でした。

```text
java.lang.NoClassDefFoundError: kotlin/jvm/internal/Intrinsics
Caused by: java.lang.ClassNotFoundException: kotlin.jvm.internal.Intrinsics
at org.bukkit.plugin.java.PluginClassLoader.loadClass0(PluginClassLoader.java:205)
```

`jar tf` で確認すると、成果物に `kotlin/` のクラスが含まれていませんでした。
`runtimeClasspath` には `org.jetbrains.kotlin:kotlin-stdlib:2.1.20` がありましたが、
通常の `jar` タスクは依存関係を同梱しません。

このため、それまでの「ビルド成功」はサーバー上でプラグインが有効化できることを意味しませんでした。

## 修正方針

- `jar` タスクで `runtimeClasspath` を成果物へ展開する。
- 署名ファイルと依存側の `MANIFEST.MF` は除外する。
- `check` から `verifyJarContents` を実行し、`kotlin/jvm/internal/Intrinsics.class` の存在を確認する。
- 修正後に同じ Paper スモークを再実行し、保存ファイルの生成を確認する。

## 修正後の検証結果（2026-11-24）

3 回目のスモークで次を確認しました。

| 項目 | 結果 |
|---|---|
| サーバー起動 | `SERVER_READY` |
| プラグイン有効化 | `Enabling ServerReplay v0.1.0-SNAPSHOT` の後、日本語の開始ログを出力。有効化エラーなし |
| サーバー停止 | `SERVER_EXITED code=0`、`stop` コマンドで正常停止 |
| 保存ファイル | `plugins/ServerReplay/records/server.srr`、1,669 バイト |
| 書き出しログ | `記録を保存しました（イベント数: 10）: plugins\ServerReplay\records\server.srr` |
| リーダー検証 | `RecordingFileReader` で読み込み成功。magic `SRREC`、session `server`、events `10` |
| 先頭イベント | `SNAPSHOT`、world `smoke`、フィールドに `time_ticks` / `raining` / `player_count` を含む |

`RecordingFileReader` はチェックサムも検証するため、ファイル全体の CRC32 が一致しています。
サーバー上の日本語ログは Windows コンソールの符号化により `?` として表示されましたが、
ソースとテスト上のメッセージは日本語です。

## コマンドと長時間稼働の検証（2026-11-24）

マージ後 `main` 相当のビルドを使い、コンソールからコマンドを入力して約 39 秒間稼働させました。

| 項目 | 結果 |
|---|---|
| `serverreplay help` | 区切り線と `/serverreplay help` / `/serverreplay reload` / `/serverreplay status` を表示 |
| `sr status` | `サーバー情報: 0.1.0-SNAPSHOT / 有効モジュール: configuration, command, recording / デバッグログ: 無効` を表示 |
| `serverreplay reload` | 設定再読み込みログと完了メッセージを表示。終了コード 0 |
| `sr unknownsub` | `不明なサブコマンド: unknownsub` を表示。サーバーは停止しない |
| サーバー停止 | `SERVER_EXITED code=0` |
| 保存ファイル | `plugins/ServerReplay/records/server.srr`、2,977 バイト |
| リーダー検証 | `session=server`、`events=18`、先頭イベントは `SNAPSHOT`（world `smoke`） |
| 保存ログ | `記録を保存しました（イベント数: 18）: plugins\ServerReplay\records\server.srr` |

`server.srr` のイベント数は 3 回目のスモーク（10 件）より増えており、
約 39 秒間の稼働中もスナップショットが蓄積され、停止時に正しく完成しました。
入力したのはいずれもコンソールからのコマンドです。

## 実プレイヤーイベントの検証（2026-11-24）

MCProtocolLib `1.21.7-1` の一時ボットを `online-mode=false` の Paper 1.21.8 build 60 へ接続しました。
1.21.7 と 1.21.8 はどちらもプロトコル 772 です。ボットの参加を確認した後、
コンソールから `gamemode creative SmokeBot` を送り、スポーン直下に置いた土に対して
`START_DIGGING` パケットを送信しました。

| 項目 | 結果 |
|---|---|
| ボット側接続 | `BOT_LOGIN`、`BOT_DIG_SENT`、`BOT_DISCONNECTED` |
| サーバー側参加 | `SmokeBot joined the game` |
| 対象ブロック | `setblock 7 73 2 minecraft:dirt replace` で土を配置 |
| ブロック破壊 | `execute unless block 7 73 2 minecraft:dirt run say DIG_CHECK=not-dirt` が発動 |
| サーバー側退出 | `SmokeBot left the game` |
| サーバー停止 | `SERVER_EXITED code=0` |
| 保存ファイル | `plugins/ServerReplay/records/server.srr`、10,406 バイト |
| リーダー検証 | `session=server`、`events=44`、`counts={SNAPSHOT=41, PLAYER_JOIN=1, BLOCK_BREAK=1, PLAYER_QUIT=1}` |
| 参加イベント | `sequence=19`、`type=PLAYER_JOIN`、`world=smoke`、`fields={player=SmokeBot}` |
| 破壊イベント | `sequence=31`、`type=BLOCK_BREAK`、`world=smoke`、`fields={player=SmokeBot, block_type=DIRT, x=7, y=73, z=2}` |
| 退出イベント | `sequence=37`、`type=PLAYER_QUIT`、`world=smoke`、`fields={player=SmokeBot}` |

これにより、実サーバー上でプレイヤー参加、ブロック破壊、プレイヤー退出が
`.srr` へ記録され、`RecordingFileReader` で読み戻せることを確認しました。

## プレイヤー権限の検証（2026-11-24）

非 op の `SmokeBot` に `ServerboundChatCommandPacket` で実際のコマンドを送り、
権限ゲートを確認しました。`deop SmokeBot` は既に非 op だったため
`Nothing changed. The player is not an operator` となりました。

| 項目 | 結果 |
|---|---|
| ボット側送信 | `serverreplay help` / `serverreplay status` / `serverreplay reload` |
| サーバー側ログ | `SmokeBot issued server command: /serverreplay help` / `status` / `reload` |
| `help` | 区切り線と 3 つの使用法を表示（権限なしでも許可） |
| `status` | `[ServerReplay] このコマンドを実行する権限がありません。` |
| `reload` | `[ServerReplay] このコマンドを実行する権限がありません。` |
| 設定再読み込み | 拒否されたため実行されず、サーバーは `SERVER_EXITED code=0` で停止 |

ボットが受信した `ClientboundSystemChatPacket` を Adventure のテキストコンポーネントから
平文へ変換し、UTF-8 ファイルへ直接書き出して文言を確認しました。

```text
MESSAGE=================[ServerReplay]================
MESSAGE=/serverreplay help
MESSAGE=/serverreplay reload
MESSAGE=/serverreplay status
MESSAGE=================[ServerReplay]================
COMMAND=serverreplay status
MESSAGE=[ServerReplay] このコマンドを実行する権限がありません。
COMMAND=serverreplay reload
MESSAGE=[ServerReplay] このコマンドを実行する権限がありません。
```

## リプレイ再生コマンドの検証（2026-11-25）

PR #26 の修正を含む JAR（SHA-256 `1825e02d45be3994a0763351673994c7e8646e7def05093f210989f7ad94c686`）を
`plugins/` へ配置し、`recording.enabled: false` / `replay.enabled: true` /
`replay.tick-interval-ticks: 1` / `replay.max-file-size-mib: 64` で起動しました。
`plugins/ServerReplay/records/server.srr`（7,799 バイト）を再生対象としています。

| 項目 | 結果 |
|---|---|
| サーバー起動・停止 | コンソール・ボットの両スモークで `SERVER_READY` と `SERVER_EXITED code=0` |
| プラグイン有効化 | `Enabling ServerReplay v0.1.0-SNAPSHOT`、有効化エラーなし |
| 初期 `status` | `[ServerReplay] リプレイ: 未再生 / 経過: 0ms / ファイル: なし` |
| `start server.srr` | `[ServerReplay] リプレイを読み込んでいます: server.srr` |
| 再生中 `status` | `[ServerReplay] リプレイ: 再生中 / 経過: 1792ms / ファイル: server.srr` |
| `pause` / 一時停止 `status` | `[ServerReplay] リプレイを一時停止しました。` / `一時停止 / 経過: 3802ms` |
| `seek 1000` / 引数なし `start` | `[ServerReplay] リプレイを 1000ms へ移動しました。` / `リプレイを再開しました。` |
| 再開後 `status` | `[ServerReplay] リプレイ: 再生中 / 経過: 3012ms / ファイル: server.srr` |
| `stop` / 停止後 `status` | `[ServerReplay] リプレイを停止しました。` / `未再生 / 経過: 0ms / ファイル: なし` |
| 停止後の不正パス | `[ServerReplay] リプレイファイルを指定できません: ファイル名は英数字、'-'、'_' と '.srr' のみ使用できます。` |
| ワールド非改変 | `BASELINE_DIRT` と `REPLAY_BOT_WORLD_UNCHANGED` を確認 |
| エラー | サーバーログに `ERROR` / `Exception` なし。標準エラーは Paper の更新警告 2 行のみ |

修正前のスモークでは初期 `status` が `[ServerReplay] リプレイ再生は無効です。` を返し、
再生中の `start ../evil.srr` は「すでに再生中」でパス検証まで到達していませんでした。
PR #26 で初期状態を設定から反映し、ボットのコマンド順を停止後に変更して再検証しました。

プレイヤー向け日本語は Windows コンソールの文字化けを避けるため、
MCProtocolLib ボットが `ClientboundSystemChatPacket` を平文へ変換し、
`replay-components.log` へ UTF-8 で書き出して確認しています。

## 実行環境

- Paper 1.21.8 build 60（安定版、SHA-256 は上記）
- Java 21（Eclipse Adoptium 21.0.11）
- Windows 11
- サーバー設定: `online-mode=false`。記録スモークは `recording.enabled=true` /
  `recording.storage-enabled=true` / `snapshot-interval-ticks=20`、リプレイスモークは
  `recording.enabled=false` / `replay.enabled=true` / `replay.tick-interval-ticks=1`。
- サーバーデータは `C:\Users\satos\AppData\Local\Temp\opencode\sr-paper-smoke` に置き、リポジトリへはコミットしていない。
- 一時ボットは `C:\Users\satos\AppData\Local\Temp\opencode\sr-bot` に置き、MCProtocolLib `1.21.7-1` を使用した。
- 権限スモークの受信メッセージは `permission-components.log` に UTF-8 で書き出した。Windows コンソールの
  符号化による文字化けを避けるため、ボット側でコンポーネントを平文へ変換してファイルへ保存した。

## 実行したコマンド（抜粋）

```powershell
# Paper の取得と検証
Invoke-WebRequest -Uri '<fill-data.papermc.io の download URL>' -Headers @{ 'User-Agent' = 'ServerReplay-smoke/1.0.0 (https://github.com/woxlo1/ServerReplay)' } -OutFile paper.jar
Get-FileHash -Algorithm SHA256 -LiteralPath paper.jar

# ビルドと JAR 内容確認
.\gradlew.bat clean build --console=plain --no-daemon
jar tf build\libs\ServerReplay-0.1.0-SNAPSHOT.jar | Select-String 'kotlin/jvm/internal/Intrinsics.class'

# 実サーバー起動・停止
powershell -NoProfile -ExecutionPolicy Bypass -File run-smoke.ps1

# コマンド入力と長時間稼働（一時スクリプト）
powershell -NoProfile -ExecutionPolicy Bypass -File run-commands-smoke.ps1

# 実プレイヤー参加・ブロック破壊（一時スクリプトと一時ボット）
powershell -NoProfile -ExecutionPolicy Bypass -File run-player-smoke.ps1

# 非 op プレイヤーの権限拒否（一時スクリプトと一時ボット）
powershell -NoProfile -ExecutionPolicy Bypass -File run-permission-smoke.ps1

# リプレイ再生コマンド（コンソール / op ボット、一時スクリプト）
powershell -NoProfile -ExecutionPolicy Bypass -File run-replay-smoke.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File run-replay-bot-smoke.ps1

# 保存ファイルの読み戻し
javac -cp ServerReplay-0.1.0-SNAPSHOT.jar -d . VerifySrr.java
java -cp 'ServerReplay-0.1.0-SNAPSHOT.jar;.' VerifySrr plugins\ServerReplay\records\server.srr
javac -cp ServerReplay-0.1.0-SNAPSHOT.jar -d . VerifyEvents.java
java -cp 'ServerReplay-0.1.0-SNAPSHOT.jar;.' VerifyEvents plugins\ServerReplay\records\server.srr
```

`run-smoke.ps1` は.NET の `ProcessStartInfo` で Java 21 を起動し、`Done` を待ってから
8 秒待機し、`stop` を標準入力へ送る一時スクリプトです。
`run-commands-smoke.ps1` は同じ起動処理の後、4 つのコマンドを順に送り、
30 秒待機してから `stop` を送ります。
`run-player-smoke.ps1` は、土ブロックを配置してから一時ボットを起動し、
ボットのログインを検出するとコンソールでクリエイティブへ切り替え、
掘削後にブロック状態と記録ファイルを確認して `stop` を送ります。
`run-permission-smoke.ps1` は、非 op のボットに 3 つのコマンドを送り、
サーバー側の発行ログとボット側の受信メッセージを確認して `stop` を送ります。
`run-replay-smoke.ps1` はコンソールからリプレイコマンドを順に送り、
`run-replay-bot-smoke.ps1` は op ボットから同じ操作を送って日本語メッセージを UTF-8 で記録します。
いずれもリポジトリには含めません。
