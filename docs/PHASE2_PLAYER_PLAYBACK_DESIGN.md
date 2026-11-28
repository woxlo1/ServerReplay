# Phase 2 プレイヤー姿勢再生設計（第一段）

## 目的

ブロック再生の次段として、記録済みスナップショットに含まれるプレイヤー姿勢を、
その再生セッションの参加者だけに適用する第一段の契約を定義する。
ここでは連続的な移動イベントや偽プレイヤーの生成は扱わない。連続移動の記録・補間と、
opt-in の `PlayerMoveEvent` 接続・間引き設定は
[プレイヤー連続移動設計](PHASE2_PLAYER_MOVEMENT_DESIGN.md) の別スライスとして追加済みである。

## 基本方針

- Lazy なライブオブジェクトは使わず、`RecordingSnapshot` の `PlayerSnapshot` を
  `ReplayPlayerPose` へ変換してから扱う。
- 適用先は `ReplayWorldId` が指すリプレイ専用ワールドだけとする。
- 対象は `ReplayWorldState.participants` の UUID と一致する姿勢だけとし、
  記録に含まれる他のプレイヤーは動かさない。
- 参加者が専用ワールドに居ない場合は対象外とし、元ワールドのプレイヤーを動かさない。
- 元ワールドへの書き込み、エンティティ生成、NMS は行わない。
- 不正値が 1 件でもあれば plan 全体を失敗とし、適用を始めない。
- `reset` は姿勢を元に戻さない。専用ワールドの削除が最終的な片付けである。

## データ契約

`ReplayProjectedState` は UUID 文字列をキーにした `playerPoses` を保持する。
値は `ReplayPlayerPose(uuid, name, x, y, z, yaw, pitch)` であり、
`ReplayStateProjector` が起点スナップショットから生成する。
`PLAYER_JOIN` は名前集合だけを更新し、姿勢は追加しない。
`PLAYER_QUIT` は名前集合と同名の姿勢を取り除く。

`ReplayPlayerPlaybackPlanner.plan(state, participants)` は次を満たす。

- 対象は `participants` に含まれる UUID の姿勢だけ。
- 出力は `(name, uuid)` の昇順で決定的。
- 1 フレーム最大 64 名。
- UUID は `UUID.toString()` と厳密に一致する文字列だけを受け付ける。
- `x` / `z` は ±30,000,000、`y` は `-64..319`。
- `pitch` は `-90..90`。`yaw` は有限値であれば受け付ける。
- NaN / Infinite は拒否する。
- 入力状態を変更しない。

## port と service

`ReplayPlaybackTarget` に
`applyPlayers(world: ReplayWorldId, poses: List<ReplayPlayerPose>): ReplayPlaybackResult`
を追加する。既定実装は何もしないため、既存の block-only 呼び出しは変わらない。

`ReplayService.applyPlayback()` はブロック計画とプレイヤー姿勢計画を先に検証し、
両方が成功した場合だけ target を呼ぶ。適用はブロック、プレイヤー姿勢の順である。
いずれかが失敗した場合は tick を止め、専用ワールドを片付け、`FAILED` とする。
`seek` は reset の後に両方を再適用する。

## Bukkit adapter

`BukkitReplayPlaybackTarget.applyPlayers()` はメインスレッドで動作し、
次を満たす。

1. `worldId.worldName` と名前が完全一致する `World` を取得する。
2. UUID からオンラインプレイヤーを取得し、現在ワールドが専用ワールドでなければ対象外とする。
3. プランナーと同じ姿勢検証を行い、実ワールドの高さ範囲で再検証する。
4. `Player#teleport(Location)` で姿勢を適用する。
5. 1 件でも失敗したら、移動済みプレイヤーを逆順に元位置へ戻して失敗を返す。
6. `reset` は元位置を復元しない。

## 検証方針

- サーバー不要テストで、決定順序、参加者フィルタ、入力不変性、上限、
  不正 UUID / 数値 / 座標 / pitch、`no-op target` を確認する。
- service テストで、参加者姿勢が port へ渡ること、適用失敗で停止と削除が起きることを確認する。
- Paper スモークは別段階とし、ここではサーバー不要テストのみを実行する。
- 実績: `test --rerun-tasks --console=plain --no-daemon` で 184 件成功
  （失敗 0、エラー 0、スキップ 0）。Paper スモークは未実施。

## このスライスで扱わないこと

- このスライス自体はスナップショット由来の静止姿勢のみを対象とし、`PLAYER_MOVE` の記録・補間は含めない（別スライスを参照）。
- 別スライスで `PLAYER_MOVE` を発行する Bukkit リスナーと間引き設定は追加済みだが、実サーバー上での `PlayerMoveEvent` 発火と補間姿勢の実ワールドへの適用は未検証。
- 記録に居ないプレイヤーのアバター生成、観戦カメラ、全プレイヤーの自動参加。
- エンティティ、チャット、コンテナ、ブロック NBT。
- スナップショット時点の初期地形の完全再現。
- E2E、フル統合スイート、CI 上での実サーバー実行、サポートティア、一般提供。
