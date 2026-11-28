# Phase 2 エンティティ姿勢再生設計

## 目的

プレイヤー姿勢再生の次段として、スナップショット時点に存在したプレイヤー以外の
エンティティ姿勢を記録し、リプレイ専用ワールドへ適用する契約を定義する。
第一段はスナップショット由来の静止姿勢のみを扱い、連続的な移動イベント、AI、NBT、
生成・削除イベント、アニメーションは含めない。連続移動の記録・補間と opt-in の
Paper `EntityMoveEvent` 接続は第二段として別途追加した。

## 基本方針

- ライブエンティティは保持せず、公開 Bukkit API から取得した UUID / 種別 / 座標 /
  視点だけを不変データとして記録・再生する。
- 記録対象は `BukkitSnapshotSource` が選んだ最初のワールドのエンティティのうち、
  `Player` ではないものだけとする。プレイヤーは既存の `PlayerSnapshot` が担当し、重複させない。
- 取得は UUID の昇順で最大 128 体に切り詰め、個別の取得失敗はスナップショット全体を
  失敗させずにスキップする。
- エンティティの生成・テレポート先は `ReplayWorldId` が指すリプレイ専用ワールドだけとする。
- 元ワールドへの書き込み、NMS、サーバー内部へのアクセスは行わない。
- 不正値が 1 件でもあれば plan 全体を失敗とし、1 体も生成・移動しない。
- 生成済みエンティティは記録 UUID で追跡し、後続フレームではテレポートして姿勢を更新する。
- `reset` は追跡中のエンティティを削除する。ブロックやプレイヤー姿勢を元に戻さず、
  専用ワールドの削除が最終的な片付けである。
- 生成・テレポート失敗時は、今回更新したエンティティを逆順に戻す。
  新規生成分は削除し、既存分は直前の位置へテレポートする。

## 記録形式との互換性

`RecordingFormat.VERSION` は `1` のまま変更しない。`SNAPSHOT` イベントの平坦な
`fields` に、次のキーを追加できるものとして扱う。

| キー | 値 |
|---|---|
| `entity_count` | エンティティ数（0..128） |
| `entities[i].uuid` | UUID の文字列表現 |
| `entities[i].type` | `EntityType.name` と一致する大文字の種別名 |
| `entities[i].x` / `y` / `z` | 座標（有限値） |
| `entities[i].yaw` / `pitch` | 視点（有限値、pitch は -90..90） |

エンティティが 0 体の場合は `entity_count` も含めキーを追加しない。
`RecordingSnapshot.fromFields` はキーが無い旧 v1 スナップショットを
`entities = emptyList()` として復元する。数値、種別、件数、重複 UUID が不正な場合は
日本語の `IllegalArgumentException` を投げる。

## 投影と適用

`ReplayProjectedState.entityPoses` は UUID 文字列をキーにした
`ReplayEntityPose(uuid, type, x, y, z, yaw, pitch)` の不変マップである。
`ReplayStateProjector` が起点スナップショットから生成する。

`ReplayEntityPlaybackPlanner.plan(state)` は次を満たす。

- 出力は `(type, uuid)` の昇順で決定的。
- 1 フレーム最大 128 体。
- UUID は `UUID.toString()` と厳密に一致する文字列だけを受け付ける。
- 種別は大文字英数字とアンダースコアだけ、最大 64 文字。
- 座標は x / z が ±30,000,000、y が -64..319、pitch が -90..90。
- すべての数値が有限値でなければならない。

`ReplayService` はブロック計画・プレイヤー姿勢計画・エンティティ姿勢計画をすべて
検証してから順に適用する。いずれかが失敗した場合は再生を停止し、ワールドを清掃する。
`seek` 時は `reset` の後にすべてを再適用する。

## Bukkit adapter

`BukkitReplayPlaybackTarget.applyEntities` は次を満たす。

- メインスレッド以外では失敗を返す。
- エンティティ種別は `EntityType.valueOf(name).name == name` の完全一致だけを解決する。
- 専用ワールドが見つからない場合は失敗を返す。
- 既知 UUID が専用ワールドに生存していればテレポートし、それ以外は
  `World.spawnEntity(Location, EntityType)` で生成する。
- 各操作は `RuntimeException` と `LinkageError` を捕捉し、成功通知を偽らない。

## 第二段: 連続エンティティ移動

`ENTITY_MOVE` は v1 互換の平坦フィールドとして記録する。`RecordingFormat.VERSION` は変更しない。

| キー | 値 |
|---|---|
| `type` | `ENTITY_MOVE` |
| `world` | 移動時のワールド名。null 可 |
| `fields.uuid` | `UUID.toString()` と一致する小文字の正規 UUID |
| `fields.type` | `EntityType.name` と一致する大文字英数字・アンダースコア（最大 64 文字） |
| `fields.x` / `y` / `z` | 有限の座標。x / z は ±30,000,000、y は -64..319 |
| `fields.yaw` | 有限値を -180.0 以上 180.0 未満へ正規化した値 |
| `fields.pitch` | 有限値。-90..90 |

記録側の契約は次のとおりである。

- `EventRecorder.entityMove` が UUID、種別、有限値、座標、回転を境界で検証し、
  不正値をセッションへ渡さない。
- `RecordingListener.onEntityMove` は Paper の `EntityMoveEvent` を `MONITOR` 優先度で受け取り、
  `recording.entity-movement-enabled: true` のときだけ記録する。
- `EntityMoveEvent` は `LivingEntity` のみを対象とし、プレイヤーは `PlayerMoveEvent` 側で記録するため
  `Player` を除外して重複を避ける。
- Bukkit のライブオブジェクトはリスナー内で UUID・文字列・数値へ変換し、記録コアへ渡さない。
- 既存の UUID 単位の `PlayerMoveThrottle` をエンティティ UUID にも共用し、間隔未満・同一 tick・
  後退時刻を拒否する。追跡 UUID は既定 256 件（最大 1024 件）で最古から破棄する。
- 拒否は日本語コンソール警告へ落とし、セッション全体を失敗させない。
- `recording.entity-movement-interval-ticks` は既定 10 で、1〜20 の整数だけを受け付ける。

再生側の契約は次のとおりである。

- `ReplayEntityMovementIndex` が `ENTITY_MOVE` だけを抽出し、不正サンプルを個別に除外する。
- 保持数は個体ごと 1024 件、全体 8192 件とし、古いサンプルから破棄する。
- 補間は直前と直後のサンプルだけを使い、座標・pitch を線形補間し、yaw を最短角補間する。
- 補間対象はスナップショット由来の `entityPoses` に存在する UUID だけとする。
  生成・削除イベントを記録しないため、存在しない UUID を追加しない。
- スナップショットより古いサンプルと別ワールドのサンプルは使わない。
- `ReplaySession.stateAt` が補間済みエンティティ姿勢を投影状態へ反映する。

## 対象外

- エンティティの AI、NBT、生成・削除イベント、乗り物、発射物、アニメーション。
- 記録に無いエンティティやプレイヤーのアバター生成。
- 初期地形の完全な再構築。
- 実サーバー上での `EntityMoveEvent` 発火、Bukkit mock、補間姿勢の実ワールド適用、ブラウザ、
  E2E、フル統合スイート、in-game コマンド、実サーバー CI、サポートティア、一般提供。

## 検証

Paper スモークは別段階とし、ここではサーバー不要テストのみを実行する。

- コアの専用実行: `./gradlew.bat test --tests 'com.woxloi.serverreplay.recording.session.EventRecorderTest' --tests 'com.woxloi.serverreplay.replay.playback.ReplayEntityMovementIndexTest' --tests 'com.woxloi.serverreplay.replay.file.ReplaySessionTest' --console=plain --no-daemon`（ASCII junction 経由）
  - `BUILD SUCCESSFUL`、25 tests / 0 failed
- 第二段落の専用実行: 上記に `ConfigParserTest` / `ConfigManagerValuesTest` / `PlayerMoveThrottleTest` を加えた同じ形式のコマンド
  - `BUILD SUCCESSFUL`、49 tests / 0 failed（XML 集計: 6 ファイル / 49 tests / 0 failures / 0 errors / 0 skipped）
- `./gradlew.bat clean build --console=plain --no-daemon`: `BUILD SUCCESSFUL`、`verifyJarContents` 成功
  - XML 集計: 74 ファイル / 504 tests / 0 failures / 0 errors / 0 skipped
- `git diff --check`: exit 0、出力なし
- 実サーバー上での `EntityMoveEvent` 発火、Bukkit mock、補間姿勢の実ワールド適用、ブラウザ、E2E、フル統合スイート、in-game コマンド、実サーバー CI、サポートティアは未実施。
