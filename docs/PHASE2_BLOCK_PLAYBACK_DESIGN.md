# Phase 2 ブロック再生設計（第一段）

## 目的

Phase 2 の実再生を、一度にプレイヤー / エンティティ / ワールド全体へ広げず、
「記録されたブロック変更だけをリプレイ専用ワールドへ適用する」第一段の契約を定義する。
この文書は設計契約と、第一段が実装・検証済みである状況を記録する。

現在の到達点は次のとおりである。

- サーバー不要のタイムライン、カーソル、スナップショット索引、状態投影、
  再生ランナー、`ReplayService`、コマンドは実装済みである。
- `ReplayStateProjector` は `ReplayProjectedState.blockChanges` に配置 / 破壊の
  累積変更を不変データとして保持する。スナップショットはブロック状態を保持しない。
- `ReplayBlockPlaybackPlanner`、適用先 port、`ReplayService` への統合、
  `BukkitReplayPlaybackTarget` を追加済みである。
- Paper 1.21.8 + Multiverse-Core 5.8.2 のスモークで、専用ワールドの作成、
  参加者の移動、元位置復帰、`stop` 後の削除、元ワールド非改変を確認済みである。
  詳細は `docs/REPLAY_WORLD_ISOLATION_DESIGN.md` を参照する。
- 同じ構成で、記録済みブロックの配置と破壊が専用ワールドへ実際に適用され、
  元ワールドが不変であることを確認済みである。
  詳細は [ブロック再生スモークエビデンス](PHASE2_BLOCK_PLAYBACK_EVIDENCE.md) を参照する。
- スナップショット由来の静的なプレイヤー姿勢とエンティティ姿勢はサーバー不要テスト済みだが、
  Paper スモークは未実施である。E2E とサポートティアは未検証である。
  ブロック再生も 2 座標のスモークエビデンスであり、一般提供ではない。

## 基本方針

- 変換はサーバー不要、`World` / `Block` / `Material` への書き込みは Bukkit adapter だけが行う。
- 書き込み先は、その再生セッションが作成した専用ワールドだけとする。
  `ReplayProjectedState.world` は記録元のワールド名であり、書き込み先として使わない。
- `replay.world.enabled: false` のときは実ブロック再生を行わない。
  既定の no-op target のままとし、元ワールドへ一切書き込まない。
- ワールド名は利用者入力から直接作らず、`ReplayWorldId` が生成した
  `replay_<id>_world` だけを port へ渡す。
- NMS やサーバー内部を使わず、Paper / Bukkit の公開 API だけを使う。
- 破損・不正・上限超過は部分的に適用せず、再生を失敗閉じする。

## データ契約

### サーバー不要のプランナー（実装済み）

`ReplayBlockPlaybackPlanner` を `replay` パッケージへ追加した。

```kotlin
object ReplayBlockPlaybackPlanner {
    fun plan(state: ReplayProjectedState): ReplayBlockPlaybackPlanResult
}
```

- `ReplayBlockPlaybackPlanResult.Success` は不変の `List<ReplayBlockChange>` を保持する。
- `ReplayBlockPlaybackPlanResult.Failure` は日本語の理由を保持する。
- `ReplayBlockChange` は `ReplayBlockPosition` と `blockType: String?` を持つ。
  `blockType` が null の座標は破壊、`STONE` のような文字列は配置を表す。
- 入力の `ReplayProjectedState` は変更しない。
- 出力は `(y, x, z)` の昇順で並べ、同じ入力から常に同じ順序を返す。

制限はすべてプランナーで検証し、1 件でも違反があれば plan 全体を失敗とする。

| 項目 | 制限 |
|---|---|
| 1 フレームの変更数 | 最大 4096 件 |
| `blockType` | 1〜128 文字、空白のみは拒否 |
| `x` / `z` | `-30_000_000` 以上 `30_000_000` 以下 |
| `y` | `-64` 以上 `319` 以下 |

座標上限は Paper 1.21.8 の安全側の下限 / 上限であり、adapter はさらに
実際の `World.minHeight` / `World.maxHeight - 1` で再検証する。
将来のバージョンで範囲が変わっても、adapter の実ワールド範囲チェックが残る。

### 適用先 port（実装済み）

`ReplayPlaybackTarget` を追加した。Bukkit 型を含めず、fake を注入できるようにする。

```kotlin
interface ReplayPlaybackTarget {
    fun apply(world: ReplayWorldId, changes: List<ReplayBlockChange>): ReplayPlaybackResult
    fun reset(world: ReplayWorldId): ReplayPlaybackResult
}
```

- `ReplayPlaybackResult.Success(appliedCount: Int)` と
  `ReplayPlaybackResult.Failure(reason: String)` を返す。
- `NoOpReplayPlaybackTarget` を既定実装とし、既存の呼び出しと挙動を変えない。
- `reset` は adapter 内部の追跡情報だけを破棄する。元ワールドや記録元ワールドを
  書き戻さず、専用ワールドの削除を最終的な片付けとする。
- 書き込み先を port が受け取るのは `ReplayWorldId` だけであり、生のファイル名や
  記録元ワールド名は渡さない。

## ReplayService との統合（実装済み）

- `ReplayService` に `playbackTarget: ReplayPlaybackTarget = NoOpReplayPlaybackTarget`
  を追加した。
- `ReplayRunner` の sink を service 内で包み、まずブロック再生を行い、
  成功したときだけ既存のデバッグ sink を呼ぶ。
- `activeWorld == null`、または投影状態が null のときは `apply` を呼ばない。
- `state.blockChanges` は選択中のスナップショット以降の累積変更なので、
  同じフレームを再適用しても同じ座標へ同じ値を書くだけになる。
  スナップショットが切り替わると古い変更は累積から外れる。
- `apply` が失敗した場合は tick をキャンセルし、専用ワールドを片付け、
  `FAILED` とする。コンソールへ日本語で記録し、発行者へは詳細を出さない。
- `seek` が成功したら、必要に応じて `reset` の後に当該時刻の投影状態を適用する。
  投影状態が存在しなければ `reset` だけを行う。
- `cleanupWorld()` は `exit` / `delete` の前に必ず `reset` を呼ぶ。
  `reset` が失敗しても `exit` / `delete` は続行し、清掃失敗として扱う。
- 次の経路はすべて既存の `cleanupWorld()` を通るため、同じ `reset` 契約を使う。
  `stop`、設定再読み込み、プラグイン無効化、自然終了、致命的な tick 失敗。

## Bukkit adapter（実装済み）

`BukkitReplayPlaybackTarget` を追加した。Multiverse-Core の型には依存せず、
Bukkit の公開 API だけを使用する。

1. メインスレッドで呼ばれていることを確認する。
2. `worldId.worldName` と名前が完全一致する `World` を取得する。
   見つからない、または名前が異なる場合は失敗とする。
3. プランナー済みの変更を順に検証する。
   - 配置: `Material.getMaterial(blockType)` が非 null かつ `isBlock` であること。
   - 破壊: `blockType == null` の場合のみ `Material.AIR` を使う。
   - 座標が実際のワールドの高さ範囲と水平上限に収まっていること。
4. 1 件でも不正なら、何も書き込まずに失敗を返す。
5. 検証後に `World.getBlockAt(x, y, z).setType(material, false)` を呼ぶ。
   連鎖的な physical update を抑え、NMS を使わない。
6. `reset` は adapter 内部の状態を空にするだけで、ブロックを元に戻さない。

未知のマテリアル名、大文字小文字の曖昧一致、エイリアス解決は行わない。
記録時は `Material.name` を文字列化しているため、完全一致だけを許可する。

## ユーザー向け表示とメッセージ

- 既存の `Messages` / `ConsoleMessages` カタログへ、適用件数、失敗理由、
  reset 失敗を表す日本語を追加する。コードへ直接文字列を書かない。
- プレイヤーへ内部例外、絶対パス、座標一覧、マテリアル解決の詳細は表示しない。
- 再生が始まったことやブロックが再生されたことを一般提供として告知しない。
  Paper スモークで確認済みでも、第一段はスモークエビデンスであり、
  プレイヤー / エンティティ再生を含む「利用可能」という主張はしない。

## 検証方針

### サーバー不要テスト（実行済み）

- 配置と破壊の変換、決定論的な順序、入力状態の不変性。
- 上限超過、不正座標、空白 / 過長な blockType、未知マテリアル相当の文字列。
  adapter の `STONE` / `AIR` の解決は Paper スモークで確認済みである。
- fake target による service テストで、次を確認する。
  - 専用ワールドが有効なときだけ `apply` が呼ばれる。
  - 投影状態が null のときは `apply` が呼ばれない。
  - `apply` 失敗時に tick 停止、清扫、`FAILED` になる。
  - `stop` / 再読み込み / 無効化 / 自然終了 / 致命失敗 / `seek` で `reset` が呼ばれる。
  - no-op target では既存の status / log 動作が変わらない。

### Paper スモーク（実行済み）

- Paper 1.21.8 + Multiverse-Core 5.8.2 で、`replay.world.enabled: true` と
  ブロック配置 / 破壊イベント入りの一時 `.srr` を使った。
- 専用ワールド内の対象座標が記録どおりに変わること、元ワールドが不変であること、
  `stop` 後に専用ワールドと Multiverse 登録が消えることを確認した。
- ログ、座標、サーバー終了コードを記録した。
- 確認結果は [ブロック再生スモークエビデンス](PHASE2_BLOCK_PLAYBACK_EVIDENCE.md) に記載する。
- 成功してもスモークエビデンスであり、サポートティアや E2E は主張しない。

## このスライスで扱わないこと

- 連続的なプレイヤー移動、エンティティ AI / NBT、チャット、コンテナ内容、ブロック NBT。
- スナップショット時点の初期地形の完全再現。参加者足元の 8×8 に限る第一段は
  [初期地形再生設計](PHASE2_INITIAL_TERRAIN_DESIGN.md) を参照する。
- 専用ワールド削除失敗時のブロック単位の復元。失敗時は清掃失敗として警告する。
- デバッガー、カメラ、解析、永続化、公開 API、一般提供。
- Bukkit モックを導入した検証と、実装前の「再生可能」という主張。

## 実装順序と完了状況

1. 本設計を記録する（完了）。
2. `ReplayBlockChange`、プランナー、port、no-op 実装とサーバー不要テスト（完了）。
3. `ReplayService` への注入と清扫経路のテスト（完了）。
4. Bukkit / Multiverse adapter と `ServerReplay` への注入（完了）。
5. Paper スモークと、確認結果を記録する最終エビデンス（完了）。

各段階は別 PR で統合した。この文書は第一段の完了を記録するものであり、
実装が完了していない機能を利用可能とは記載しない。
