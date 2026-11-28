# Phase 2 プレイヤー連続移動記録・補間設計（サーバー不要コア）

## 目的

スナップショット由来の静止姿勢だけでは再現できなかったプレイヤーの連続移動を、
記録形式 v1 の `PLAYER_MOVE` イベントと、時刻索引による補間として扱う第一段の契約を定義する。
ここでは Bukkit の `PlayerMoveEvent` 接続、設定、実サーバー適用は扱わない。

## 基本方針

- Bukkit のライブオブジェクトを記録・再生コアへ渡さない。
- 記録境界（`EventRecorder.playerMove`）で 1 件ごとに検証し、不正値はセッションへ渡さない。
- 再生索引は不正サンプルを個別に除外し、1 件の不正でタイムライン全体を失敗させない。
- 補間は直前サンプルと直後サンプルだけを使い、タイムライン開始からの経過時刻だけで決まる。
- スナップショットより古いサンプル、別ワールドのサンプルは使わない。
- サンプルが無い時刻はスナップショットと通常イベントから導いた姿勢をそのまま使う。
- 保持数は 1 プレイヤー 2048 件、タイムライン全体 16,384 件とし、古いものから破棄する。
- 元ワールドへの書き込み、NMS、実ワールドのプレイヤー移動は行わない。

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

`PLAYER_MOVE` が無い旧 v1 ファイル、フィールドが壊れたイベントは読み込み自体は成功する。
再生索引が不正サンプルとして数え、補間から除外する。

呼び出し側は `PlayerMoveEvent` を毎 tick そのまま渡さず、間引きしてから
`EventRecorder.playerMove` へ渡す前提とする。このスライスには間引き機構は含まれない。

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

## 検証方針

- `EventRecorderTest`: 正規化して記録する正常系、UUID / 座標 / pitch / 名前の異常系。
- `ReplayPlayerMovementIndexTest`: 線形・最短角補間、スナップショット前と別ワールドの除外、
  不正サンプルの除外、プレイヤー単位と全体の上限トリミング。
- `ReplaySessionTest`: `stateAt` が補間済み姿勢を返すこと。
- Dedicated テスト 22 件（既存を含む）成功。全体ビルドは 487 件、
  failures 0 / errors 0 / skipped 0、`verifyJarContents` 成功。
- 実 Paper、Bukkit mock、`PlayerMoveEvent`、設定、実カメラ、ブラウザ、E2E、
  フル統合スイート、in-game コマンド、実サーバー CI、サポートティアは未検証。

## このスライスで扱わないこと

- `PlayerMoveEvent` の購読、間引き頻度、設定による有効／無効。
- 補間姿勢を専用ワールドの実プレイヤーへ適用する変更。
- アニメーション、乗り物、テレポート理由、乗り換え、エンティティの連続移動。
- 実カメラ、レンダリング、動画出力、一般提供。
