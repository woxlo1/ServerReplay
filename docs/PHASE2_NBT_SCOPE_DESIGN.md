# Phase 2 NBT スコープ設計（第一段）

## 目的

ROADMAP の「次の段階は完全な NBT」を、Bukkit/Paper 公開 API の範囲で実装可能な
スライスに分解する。この文書は第一段として、コンテナに含まれる `ItemStack` の
**公開 API で取得・復元できる限定的な ItemMeta** を記録・再生対象にする契約を定義する。

ここでいう「NBT」は、ユーザーが期待する「アイテムの詳細情報」を指す運用上の呼称であり、
任意の NBT バイナリ/タグツリーをそのまま保存・復元することを意味しない。
NMS、リフレクション、サーバー内部、パケット、未公開シリアライザには触れない。

## 背景

現在のコンテナ記録・再生は `slot`、`material`、`amount` だけを保持する。

- `ContainerItemSnapshot` / `ReplayContainerItem` はスロット番号、`Material.name`、個数のみを保持する。
- `BukkitSnapshotSource` は `Container` インベントリから非空 `ItemStack` の `type` と `amount` だけを記録する。
- `BukkitReplayPlaybackTarget.applyContainers` は `Inventory.clear()` 後に `ItemStack(material, amount)` を置き、ItemMeta を復元しない。
- `PHASE2_CONTAINER_PLAYBACK_DESIGN.md` と `PHASE2_CONTAINER_EVENT_DESIGN.md` は NBT、アイテムメタデータ、エンチャント、表示名等を対象外としている。

このため、名前付きアイテム、Lore、エンチャント、本、ポーション等の見た目/意味情報は
再生時に失われる。本設計はその差分を、公開 API で安全に扱える範囲から段階的に埋める。

## 基本方針

- **公開 API のみ**: Bukkit/Paper 公開 API で取得・適用できるデータだけを扱う。
  NMS、`Craft*` 実装、リフレクション、`ObjectInputStream`、任意バイト列復元、パケットは使わない。
- **第一段はコンテナアイテムのみ**: 対象は `SNAPSHOT` のコンテナ要約と `CONTAINER_CHANGE`
  に含まれるアイテム。プレイヤーインベントリ、エンダーチェスト、装備、ドロップアイテム、
  エンティティ NBT、ブロックエンティティ NBT 全般は第一段では扱わない。
- **additive な v1 互換**: `RecordingFormat.VERSION` は `1` のまま維持する。
  既存の `slot` / `material` / `amount` は意味を変えない。ItemMeta は追加フィールドとして表現し、
  旧レコードに無い場合は「ItemMeta なし（現行どおりのプレーン ItemStack）」として読む。
- **fail-closed**: 不正な ItemMeta フィールドは記録境界・読込・投影・planner・adapter の
  各層で拒否する。1 件でも不正ならそのコンテナ/変更イベント/投影全体を部分適用しない。
- **専用ワールド限定**: 書き込み先は `ReplayWorldId` が指すリプレイ専用ワールドだけ。
  記録元ワールド、通常ワールド、プレイヤー実インベントリへは書かない。
- **決定的な表現**: 記録形式は平坦な文字列フィールドを基本とし、順序が意味を持つ配列
  （Lore、エンチャント等）は明示的な index 付きキーで表現する。Map/Set の走査順に依存しない。
- **サイズ上限を先に固定**: ItemMeta は任意長になりやすいため、フィールド数・文字数・
  エントリ数・イベントあたり総量に上限を設ける。上限超過は拒否する。
- **既存の非目標を維持**: 完全なインベントリ履歴、全ワールド再構築、エンティティ AI、
  プレイヤーインベントリ同期、一般提供/サポートティアの主張は行わない。

## 第一段の対象候補（Bukkit/Paper 公開 API）

第一段で採用を検討する ItemMeta フィールドは、公開 API で取得・適用でき、文字列/数値/列挙値に
正規化できるものに限定する。最終的な採用フィールドは、実装時の API 確認とテストで確定する。

| 候補 | 想定 API | 第一段の扱い | 備考 |
|---|---|---|---|
| 表示名 | `ItemMeta.displayName()` / legacy 文字列 getter のどちらかを設計で確定 | 候補 | Adventure Component と legacy String の表現をどちらに正規化するか要決定 |
| Lore | `ItemMeta.lore()` / legacy 文字列 getter | 候補 | 行数・1行文字数の上限が必要 |
| エンチャント | `ItemMeta.enchants` | 候補 | キーは `NamespacedKey` 文字列へ正規化。レベル上限が必要 |
| 耐久/ダメージ | `Damageable.damage` | 候補 | `Damageable` 実装時のみ。最大耐久は material から検証可能か要確認 |
| 修復コスト | `Repairable.repairCost` | 候補 | アイテム種別による妥当性確認が必要 |
| CustomModelData | `ItemMeta.hasCustomModelData()/getCustomModelData()` | 候補 | 整数 1 件の単純フィールド |
| ItemFlags | `ItemMeta.itemFlags` | 候補 | enum 名の固定集合。順序は名前昇順で正規化 |
| Unbreakable | `ItemMeta.isUnbreakable` | 候補 | boolean |

## 第一段で扱わないもの

- 任意 NBT タグ、SNBT、バイナリ NBT、`PersistentDataContainer` 全体の汎用ダンプ。
- ブロックエンティティ NBT（シュルカーボックス内容、banner pattern、beehive 等）。
- エンティティ NBT、属性、AI、ポーション雲などエンティティ状態。
- プレイヤーインベントリ、エンダーチェスト、装備スロット、カーソルアイテム。
- 本 (`BookMeta`)、署名済み本、地図、ポーション/矢の効果、花火、頭テクスチャ、
  バンドル内容、コンテナアイテム内コンテナ等の複合メタデータ。
- アイテム属性修飾子、トリム、食べ物/ツールコンポーネント、Data Components の完全再現。
- 既存の `material` / `amount` / `slot` 検証を緩める変更。
- 実サーバーでの発火/適用確認、Bukkit mock、E2E、フル統合スイート、in-game コマンド、
  実サーバー CI、サポートティア、一般提供の主張。

## 記録形式案（v1 互換、additive）

`RecordingFormat.VERSION` は `1` のまま。既存キーは変更しない。
ItemMeta はコンテナアイテムの追加キーとして記録する。キーが無い場合は ItemMeta なしとして扱う。

### `SNAPSHOT` コンテナアイテムの追加キー案

既存の `containers[i].items[j].slot/material/amount` に加え、以下のような平坦キーを追加する案。

| キー案 | 値 | 上限案 |
|---|---:|---|
| `containers[i].items[j].meta_count` | メタフィールド数。0 の場合は省略可 | 0..16 |
| `containers[i].items[j].meta.name` | 表示名 | 1..128 文字 |
| `containers[i].items[j].meta.lore_count` | Lore 行数 | 0..32 |
| `containers[i].items[j].meta.lore[k]` | Lore 1行 | 0..128 文字 |
| `containers[i].items[j].meta.enchant_count` | エンチャント数 | 0..16 |
| `containers[i].items[j].meta.enchants[k].key` | `namespace:key` | 1..128 文字 |
| `containers[i].items[j].meta.enchants[k].level` | エンチャントレベル | 1..255 |
| `containers[i].items[j].meta.damage` | ダメージ値 | 0..32767 |
| `containers[i].items[j].meta.repair_cost` | 修復コスト | 0..65535 |
| `containers[i].items[j].meta.custom_model_data` | CustomModelData | 32-bit signed int |
| `containers[i].items[j].meta.unbreakable` | `true`/`false` | boolean |
| `containers[i].items[j].meta.flag_count` | ItemFlag 数 | 0..16 |
| `containers[i].items[j].meta.flags[k]` | ItemFlag enum 名 | 1..64 文字 |

上限は設計案であり、実装時に既存の記録サイズ・検証コスト・再生コストを見て調整する。
調整する場合は設計文書・テスト・`RECORDING_FORMAT.md` を同時に更新する。

### `CONTAINER_CHANGE` の追加キー案

`fields.items[i].slot/material/amount` に同様の `fields.items[i].meta.*` キーを追加する案。
`item_count` の意味は変えない。meta が無いアイテムは既存どおり 3 キーのみ。

### 互換性

- 旧 v1 レコード: meta キーが無ければ `meta = empty` として読み、現行の `ItemStack(material, amount)` を適用する。
- 新レコード読み込み: 未知の `meta.*` キーは第一段では拒否する（fail-closed）。将来拡張時は明示的な互換方針を設計する。
- 欠落/重複/余分なキー、上限超過、数値不正、enum/key 不正は日本語 `IllegalArgumentException` または planner failure として拒否する。
- `container_count` / `item_count` / `meta_count` / `lore_count` / `enchant_count` / `flag_count` は実キー数と一致しなければならない。

## モデル案

既存モデルを壊さず、item 用の不変メタデータモデルを追加する案。

- `recording.snapshot.ContainerItemMetaSnapshot`（仮称）
  - 表示名、Lore、エンチャント、ダメージ、修復コスト、CustomModelData、Unbreakable、ItemFlags を保持。
  - すべて検証済み・正規化済み・不変。
- `ContainerItemSnapshot(slot, material, amount, meta?)`
  - `meta` は nullable。既存呼び出し互換のためデフォルト `null` を検討する。
- `ReplayContainerItem(slot, material, amount, meta?)`
  - 投影/再生側の不変モデル。recording 側モデルから変換する。
- `EventRecorder.containerChange(...)`
  - `ContainerItemSnapshot.meta` を含む平坦フィールドへ変換する。
- `RecordingSnapshot.toFields/fromFields` / `ReplayStateProjector`
  - additive キーの読み書きと検証を追加する。

命名・配置は実装時に既存の `recording.snapshot` / `replay.model` / `replay.playback`
パッケージ構造に合わせて確定する。

## 検証・適用の流れ

1. **記録境界**
   - Bukkit `ItemStack` から公開 API で候補フィールドを読む。
   - 文字列は長さ・制御文字・正規化ルールを検証する。
   - エンチャントキー、ItemFlag 名、数値範囲、件数上限を検証する。
   - 変換できない/上限超過のアイテムは、そのイベント/スナップショット要素を fail-closed で拒否する方針を基本とする（記録継続のために黙って落とす場合は別途設計判断が必要）。
2. **読込/投影**
   - `RecordingSnapshot.fromFields` と `ReplayStateProjector.containerChange` が additive meta キーを厳密に検証する。
   - 旧レコードは meta なしとして読む。
3. **planner**
   - 既存の件数/座標/slot/material/amount 検証に加え、meta の件数・文字数・enum/key・数値範囲を検証する。
   - 不正があれば `Failure` を返し、target を呼ばない。
4. **Bukkit adapter**
   - メインスレッド・専用ワールド・座標・container 種別・slot を既存どおり検証する。
   - `ItemStack(material, amount)` を作成した後、検証済み meta を公開 API で適用する。
   - `ItemMeta` 適用に失敗した場合はそのコンテナ書き込みを失敗として rollback し、再生失敗を返す。
   - 適用順は決定的に固定する（例: name/lore/enchants/damage/flags/...）。

## 上限案

| 対象 | 上限案 | 理由 |
|---|---:|---|
| meta フィールド数 / item | 16 | 不要な肥大化を防ぐ |
| 表示名 | 128 文字 | 既存の文字列上限と整合 |
| Lore 行数 | 32 | チャット/看板より余裕を持ちつつ上限を固定 |
| Lore 1行 | 128 文字 | ログ/保存サイズの暴走防止 |
| エンチャント数 / item | 16 | 通常アイテムを十分カバーしつつ上限化 |
| エンチャントレベル | 1..255 | 異常値拒否 |
| ItemFlag 数 / item | 16 | enum 全量より十分小さい固定上限 |
| 1 コンテナあたり meta 総文字数 | 4096 文字案 | 1 イベントの肥大化防止。実装時に再評価 |

既存の `ContainerSnapshot` 上限（8 containers/snapshot, 54 slots/container, 128 items/snapshot）
は維持する。meta 追加により 1 レコードのバイト数は増えるため、必要なら
`item meta total size` の別上限を追加する。

## テスト方針（実装時）

実装 PR では少なくとも以下のサーバー不要テストを追加する。

- 記録境界: ItemMeta 正規化、上限超過、制御文字、不正 key/enum/数値の拒否。
- 形式互換: 旧レコード（meta キーなし）が現行どおり読める。新レコードの欠落/余分/重複キー拒否。
- 投影: `SNAPSHOT` と `CONTAINER_CHANGE` の meta が `ReplayProjectedState` に反映される。
- planner: 不正 meta で `Failure`、部分適用なし。
- service/target 契約: fake target が受け取る `ReplayContainerItem.meta` を検証する。
- Bukkit adapter: サーバー不要で可能な範囲は契約テストに留め、実 Paper/Bukkit mock は未検証として明記する。

## 未解決事項

実装前に決める必要がある項目:

- **文字列表現**: Adventure Component を使うか、legacy 文字列を使うか。
  Paper 1.21 系の公開 API と既存コードの依存方針に合わせて決める。
- **エンチャント表現**: `NamespacedKey` の完全文字列を使うか、旧名互換を持つか。
- **未知 meta キーの扱い**: 将来拡張のため無視するか、第一段は fail-closed で拒否するか。
  安全側の既定は fail-closed。
- **記録失敗の粒度**: 不正 meta のアイテムだけ除外するか、コンテナ/イベント全体を拒否するか。
  部分的な黙殺は再現性を落とすため、原則拒否を第一候補とする。
- **サイズ上限の最終値**: `RECORDING_FORMAT.md`、`RecordingFileReader` の最大サイズ、
  replay planner 上限との整合。

## 対象外

- 任意 NBT の完全再現、SNBT 入出力、バイナリ NBT 保存。
- NMS/CraftBukkit リフレクション、未公開内部 API、パケット。
- プレイヤーインベントリ/エンダーチェスト/装備/ドロップアイテムの完全再現。
- ブロックエンティティ・エンティティの完全 NBT。
- 実 Paper サーバー、Bukkit mock、E2E、フル統合スイート、in-game コマンドによる検証。
- 一般提供、サポートティア、バージョン互換性の主張。

## 検証

この変更は設計ドキュメントの追加のみであり、実装・テストコードの変更は含まない。
この段階では Gradle テスト、ビルド、実サーバー検証は実行していない。

- `git diff --check` → exit 0（差分の空白/改行エラーなし）。

実 Paper、Bukkit mock、ブラウザ、E2E、フル統合スイート、in-game コマンド、
実サーバー CI、サポートティア、一般提供は未検証である。
