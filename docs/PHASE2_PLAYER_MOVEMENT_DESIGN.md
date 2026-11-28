# Phase 2 プレイヤー連続移動記録・補間設計（設定・Bukkit 接続込み）

## 目的

スナップショット由来の静止姿勢だけでは再現できなかったプレイヤーの連続移動を、
記録形式 v1 の `PLAYER_MOVE` イベントと、時刻索引による補間として扱う。
第一段でサーバー不要な記録・索引・補間を追加し、第二段で opt-in の設定と
`PlayerMoveEvent` 接続を追加した。実サーバー上での発火と実ワールド適用は検証していない。

## 基本方針

- Bukkit のライブオブジェクトを記録・再生コアへ渡さない。リスナーで文字列と数値へ変換する。
- 記録境界（`EventRecorder.playerMove`）で 1 件ごとに検証し、不正値はセッションへ渡さない。
- 再生索引は不正サンプルを個別に除外し、1 件の不正でタイムライン全体を失敗させない。
- 補間は直前サンプルと直後サンプルだけを使い、タイムライン開始からの経過時刻だけで決まる。
- スナップショットより古いサンプル、別ワールドのサンプルは使わない。
- サンプルが無い時刻はスナップショットと通常イベントから導いた姿勢をそのまま使う。
- 保持数は 1 プレイヤー 2048 件、タイムライン全体 16,384 件とし、古いものから破棄する。
- 移動記録は既定で無効とし、`PlayerMoveEvent` は設定で明示的に有効化したときだけ間引く。
- 元ワールドへの書き込み、NMS、実ワールドのプレイヤー移動は行わない。

## 設定契約

| キー | 既定値 | 内容 |
|---|---|---|
| `recording.movement-enabled` | `false` | `PlayerMoveEvent` からの記録を有効にするか |
| `recording.movement-interval-ticks` | `5` | 移動サンプルの間隔。1 以上 20 以下（20 tick = 1 秒） |

`ConfigParser` が真偽値と整数範囲を検証し、不正なら日本語の理由で読み込みを失敗させる。
`ConfigManager.valuesFrom` が両方のキーを `FileConfiguration` から渡し、
`RecordingModule` が有効フラグと間隔を `RecordingListener` へ渡す。
起動時には日本語の構成ログを出す。

## 記録データ契約

`RecordingFormat.VERSION` は `1` のまま、`type = PLAYER_MOVE` のイベントを追加する。

| 項目 | 内容 |
|---|---|
| `world` | 移動時のワールド名。null 可 |
| `fields.player` | プレイヤー名（1..64 文字、制御文字なし） |
| `fields.uuid` | `UUID.toString()` と一致する小文字の正規 UUID |
| `fields.x` / `y` / `z` | 有限の座標。x / z は ±30,000,000、y は -64..319 |
| `fields.yaw` | 有限値を -180.0 以上 180.0 未満へ正規化した値 |
| `fields.pitch` | 有限値。-90..90 |

記録境界で UUID、有限値、座標と回転の範囲を検証し、不正値はセッションへ渡さない。
旧レコードに `PLAYER_MOVE` が無くても読み込みは変わらない。

## 間引きゲート

`PlayerMoveThrottle` は server-free で、UUID ごとに直前の採用 tick だけを保持する。

- 初回サンプルは採用する。
- 採用時刻から `movement-interval-ticks` 未満のサンプルは拒否する。
- 拒否されたサンプルは採用時刻を進めないため、高頻度イベントで間引きが無限に延期されない。
- 同じ tick、または時刻が後退したサンプルは拒否する（オーバーフロー時は大きな経過として扱う）。
- UUID は正規形だけをキーにし、不正なら例外を投げる。
- 追跡する UUID は既定 256 件、上限 1024 件。上限到達時は最古の項目を破棄する。
- `PlayerQuitEvent` で UUID の採用時刻を破棄する。

ここでいう tick は `System.nanoTime()` を 50ms 単位へ丸めた単調値であり、
Bukkit のサーバー tick と同期しない。間引き専用で、記録時刻には使わない。

## Bukkit 接続

`RecordingListener.onPlayerMove` は `EventPriority.MONITOR` で、キャンセル済みイベントを無視する。
有効時だけプレイヤー名、ワールド名、正規 UUID、位置、yaw、pitch を取得し、
間引きで採用されたサンプルだけを `EventRecorder.playerMove` へ渡す。
Bukkit オブジェクトはリスナー内で値へ変換し、バッファや保存処理へ渡さない。
UUID・数値・取得時の例外は日本語のコンソール警告へ落とし、記録セッション全体を止めない。

## 再生索引と補間

`ReplayPlayerMovementIndex.from(timeline)` は `PLAYER_MOVE` だけを抽出し、
経過時刻と連番で安定ソートして UUID ごとに保持する。
`posesAt(elapsedNanos, minimumElapsedNanos, world, playerNames, fallback)` は次を返す。

- `fallback` に存在する UUID: 有効サンプルがあれば補間姿勢、なければ元の姿勢。
- `fallback` に無い UUID: 有効サンプルがあり、名前が `playerNames` に含まれる場合だけ追加。
- 座標と pitch は線形補間、`yaw` は最短角補間（差を ±180 へ丸めてから補間）。
- 補間結果が範囲外なら直前サンプルの姿勢へ戻す。

`ReplaySession.stateAt(elapsedNanos)` は投影状態の `playerPoses` をこの索引の結果へ差し替える。
`ReplayPlayerPlaybackPlanner` の検証境界は変更せず、座標・角度の上限を
`PlayerMovementLimits` に集約した。

## 検証結果

- `./gradlew.bat test --tests 'com.woxloi.serverreplay.core.config.ConfigParserTest' --tests 'com.woxloi.serverreplay.core.ConfigManagerValuesTest' --tests 'com.woxloi.serverreplay.recording.movement.PlayerMoveThrottleTest' --console=plain --no-daemon`
  - `BUILD SUCCESSFUL`、23 tests / 0 failed
- `./gradlew.bat clean build --console=plain --no-daemon`
  - `BUILD SUCCESSFUL`、`verifyJarContents` 成功
  - XML 73 ファイル / 495 tests / 0 failures / 0 errors / 0 skipped
- `git diff --check`: exit 0

設定テストは既定値、範囲内の指定値、型不正、範囲外（0 / 21）を確認する。
間引きテストは初回採用、間隔、拒否サンプルが採用時刻を進めないこと、時刻後退、
UUID 単位の独立、上限破棄、退出時破棄、不正入力を確認する。

## このスライスで扱わないこと

- 実 Paper / Bukkit mock 上での `PlayerMoveEvent` 発火と、補間姿勢の実ワールド適用。
- アニメーション、乗り物、テレポート理由、乗り換え、エンティティの連続移動。
- 実カメラ、レンダリング、動画出力、一般提供。
