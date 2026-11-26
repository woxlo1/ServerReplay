# Phase 2 エンティティ姿勢再生設計（第一段）

## 目的

プレイヤー姿勢再生の次段として、スナップショット時点に存在したプレイヤー以外の
エンティティ姿勢を記録し、リプレイ専用ワールドへ適用する第一段の契約を定義する。
ここでは連続的な移動イベント、AI、NBT、生成・削除イベント、アニメーションは扱わない。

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

## 対象外

- 連続的なエンティティ移動の記録・補間、AI、NBT、生成・削除イベント、乗り物、
  発射物、アニメーション。
- 記録に無いプレイヤーのアバター生成。
- 初期地形の再構築。
- Paper 実サーバー、Bukkit mock、E2E、フル統合スイート、in-game コマンドによる検証。
- 一般提供、サポートティア、バージョン互換性の主張。

## 検証

Paper スモークは別段階とし、ここではサーバー不要テストのみを実行する。

- `gradlew.bat test --rerun-tasks --console=plain --no-daemon`:
  `BUILD SUCCESSFUL`、`TESTS=198 FAILURES=0 ERRORS=0 SKIPPED=0`
- `gradlew.bat build --console=plain --no-daemon`: `BUILD SUCCESSFUL`（`verifyJarContents` を含む）
- `git diff --check`: 出力なし
- Paper 実サーバー、Bukkit mock、E2E、フル統合スイート、in-game コマンドは未実施。
