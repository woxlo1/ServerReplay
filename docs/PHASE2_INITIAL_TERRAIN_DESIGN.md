# Phase 2 初期地形再生設計（第一段）

> 設定による取得範囲の変更は [初期地形設定・取得境界設計（第二段）](PHASE2_INITIAL_TERRAIN_CONFIG_DESIGN.md) を参照してください。

## 目的

これまでのブロック再生は、記録された配置・破壊イベントだけをリプレイ専用ワールドへ
上書きしていたため、記録開始直後の足元は生成地形のままだった。ここでは、
スナップショット時点のごく狭い床面だけを v1 互換で記録し、同じ専用ワールドへ
先に適用する第一段の契約を定義する。完全なワールド再構築は扱わない。

## 基本方針

- 起点は `BukkitSnapshotSource` が選んだ最初のワールドにいる参加者のうち、
  UUID が最小のプレイヤーの位置とする。参加者がいなければスポーン地点を使う。
- 原点周辺の 8×8、足元 Y の 1 つ下（`floor(y) - 1`）だけを記録する。
  最大 64 ブロックで、個別の取得失敗はスナップショット全体を失敗させずにスキップする。
- 保持するのは公開 Bukkit API から得た `Material.name` と整数座標だけである。
  NBT、ブロックエンティティ、照明、バイオーム、高さマップは保持しない。
- 書き込み先は `ReplayWorldId` が指すリプレイ専用ワールドだけとする。
  記録元ワールドへの書き込み、NMS、サーバー内部へのアクセスは行わない。
- `RecordingFormat.VERSION` は `1` のまま変更しない。
- 初期地形とイベント変更をまとめて検証し、1 件でも不正なら 1 ブロックも適用しない。
- 同じ座標はイベント変更が初期地形より後に起きているため、イベント変更で上書きする。
- 既存の `ReplayPlaybackTarget.apply` を再利用し、Bukkit adapter に新しい port は追加しない。

## 記録形式との互換性

`SNAPSHOT` イベントの平坦な `fields` に、次のキーを追加できるものとして扱う。

| キー | 値 |
|---|---|
| `terrain_count` | 地形ブロック数（0..64） |
| `terrain[i].x` / `y` / `z` | 整数座標（x / z は ±30,000,000、y は -64..319） |
| `terrain[i].type` | `Material.name` と一致する大文字英数字・アンダースコア、最大 128 文字 |

地形が 0 ブロックの場合は `terrain_count` も含めキーを追加しない。
`RecordingSnapshot.fromFields` はキーが無い旧 v1 スナップショットを
`terrain = emptyList()` として復元する。件数、重複座標、種別、座標、数値が不正な場合は
日本語の `IllegalArgumentException` を投げる。

## 投影と適用

`ReplayProjectedState.initialTerrain` は座標をキーにした不変マップである。
`ReplayStateProjector` が起点スナップショットの `terrain` から生成し、
後続の `SNAPSHOT` へ切り替わるとそのスナップショットの地形だけを保持する。

`ReplayBlockPlaybackPlanner.plan(state)` は次を満たす。

- 初期地形を先に置き、`state.blockChanges` を `putAll` して同じ座標を上書きする。
- 出力は Y、X、Z の昇順で決定的。
- 対象は初期地形とイベント変更の合計で、1 フレーム最大 4096 ブロック。
- 座標、空白、過長な種別は既存のブロック計画と同じ基準で失敗させる。
- `ReplayService` の `seek` では `reset` 後にこの計画を再適用する。

## Bukkit adapter

`BukkitReplayPlaybackTarget.apply` は既存の検証をそのまま使う。
`Material.getMaterial(type)` の完全一致、`material.isBlock`、
`World.getBlockAt(x, y, z).setType(material, false)` のみを用い、
未知マテリアルや座標範囲外は書き込み前に失敗を返す。

## 対象外

- 全チャンク、全ワールドの再構築、チャンク単位の遅延読み込み。
- ブロック NBT、ブロックエンティティの内容、照明、バイオーム、高さマップ、構造物。
- 連続的なプレイヤー／エンティティ移動と、地形の時間変化。
- Paper 実サーバー、Bukkit mock、E2E、フル統合スイート、in-game コマンドによる検証。
- 一般提供、サポートティア、バージョン互換性の主張。

## 検証

Paper スモークは別段階とし、ここではサーバー不要テストのみを実行する。

- `gradlew.bat test --rerun-tasks --console=plain --no-daemon`:
  `BUILD SUCCESSFUL in 44s`、`TESTS=206 FAILURES=0 ERRORS=0 SKIPPED=0`
- `gradlew.bat build --console=plain --no-daemon`: `BUILD SUCCESSFUL`（`verifyJarContents` を含む）
- `git diff --check`: 出力なし
- Paper 実サーバー、Bukkit mock、E2E、フル統合スイート、in-game コマンドは未実施。
