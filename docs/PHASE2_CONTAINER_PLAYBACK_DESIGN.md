# Phase 2 コンテナ記録・再生設計（第一段）

## 目的

チャットに続く「チャット／コンテナ／ブロック NBT」の一段として、スナップショット時点の
コンテナ入りスロットを v1 互換で記録し、リプレイ専用ワールドへ初期内容として適用する。
ここでは NBT やアイテムメタデータに触れず、公開 Bukkit API から得られる
スロット番号、`Material.name`、個数だけを扱う。

## 基本方針

- 記録対象は `BukkitSnapshotSource` が取得した初期地形パッチ内の座標だけとする。
- コンテナは 1 スナップショット最大 8 個、1 個あたり最大 54 スロット、
  スナップショット全体で最大 128 アイテムとする。
- `Block.getState()` が `org.bukkit.block.Container` の場合だけ読み取る。
- `ItemStack.getType().isItem()` が真の非空スロットだけを記録し、
  個別の取得失敗はコンテナ単位でスキップする。
- NBT、エンチャント、アイテム表示名、ロア、カスタム名、コンテナ名、塊単位の
  完全なワールド再構築は扱わない。
- `RecordingFormat.VERSION` は `1` のまま変更しない。
- 書き込み先は `ReplayWorldId` が指すリプレイ専用ワールドだけとし、
  NMS、サーバー内部、パケットには触れない。
- 同じ座標にブロック配置／破壊イベントがある場合は、初期コンテナの適用を外す。
  ブロック変更が後に起きたものとして扱うためである。
- 1 件でも検証に失敗したらコンテナ全体を適用せず、再生を失敗として専用ワールドを清掃する。

## 記録形式との互換性

`SNAPSHOT` イベントの平坦な `fields` に、次のキーを追加できるものとして扱う。

| キー | 値 |
|---|---|
| `container_count` | コンテナ数（0..8） |
| `containers[i].x` / `y` / `z` | 整数座標。地形と同じ範囲 |
| `containers[i].type` | `Material.name` と一致する大文字英数字・アンダースコア、最大 128 文字 |
| `containers[i].item_count` | アイテム数（0..54） |
| `containers[i].items[j].slot` | 0..53、1 コンテナ内で重複不可 |
| `containers[i].items[j].material` | `Material.name` と一致する大文字英数字・アンダースコア、最大 128 文字 |
| `containers[i].items[j].amount` | 1..64 |

コンテナが 0 個の場合は `container_count` も含めキーを追加しない。
`RecordingSnapshot.fromFields` はキーが無い旧 v1 レコードを
`containers = emptyList()` として復元する。件数、重複座標、重複スロット、
種別、座標、数値が不正な場合は日本語の `IllegalArgumentException` で拒否する。

## 投影と適用

`ReplayProjectedState.initialContainers` はスナップショット由来の不変一覧である。
`ReplayStateProjector` が起点スナップショットの `containers` から生成し、
同じ座標に `blockChanges` が存在するコンテナを取り除く。

`ReplayContainerPlaybackPlanner.plan(state)` は次を満たす。

- コンテナ数、総アイテム数、座標、種別、アイテム種別、スロットの重複を検証する。
- 1 件でも不正なら `Failure` とし、1 個も適用しない。
- 出力は入力順を保つ不変一覧とする。

`ReplayService` はブロック変更の後にコンテナを適用し、その後にプレイヤー姿勢、
エンティティ姿勢、チャットを適用する。チャットとは異なり、初期コンテナは
`seek` の後も現在スナップショットから再適用する。

## Bukkit adapter

`BukkitReplayPlaybackTarget.applyContainers` は次を行う。

1. メインスレッドと専用ワールドを確認する。
2. 記録されたブロック種別が `Material.isBlock` の完全一致であることを確認する。
3. 実際の `Container.inventory.size` に対してスロットが収まることを確認する。
4. アイテム種別が `Material.isItem` の完全一致であることを確認する。
5. `Inventory.clear()` と `Inventory.setItem()` だけですべてのスロットを置き換える。
6. 途中で失敗した場合は、変更済みコンテナを書き込み前の内容へ戻す。

`sendMessage` やチャットと同様、Adapter は公開 API だけを使い、
`ItemStack.clone()` による一時的な復元情報以外のライブオブジェクトは保持しない。

## 対象外

- NBT、アイテムメタデータ、ブロックエンティティのカスタムデータ。
- コンテナの開閉、スロット変更のイベント追跡、プレイヤー操作の同期。
  これらは[コンテナ操作イベント設計](PHASE2_CONTAINER_EVENT_DESIGN.md)で別段階として扱う。
- 初期地形パッチ外のコンテナ、全ワールドのコンテナ再構築。
- Paper 実サーバー、Bukkit mock、E2E、フル統合スイート、in-game コマンドによる検証。
- 一般提供、サポートティア、バージョン互換性の主張。

## 検証

Paper スモークは別段階とし、ここではサーバー不要テストのみを実行した。

- `& 'C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii\gradlew.bat' compileKotlin --console=plain --no-daemon`
  → `BUILD SUCCESSFUL in 36s`。
- `& 'C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii\gradlew.bat' test --rerun-tasks --console=plain --no-daemon`
  → `BUILD SUCCESSFUL in 52s`、`TESTS=228 FAILURES=0 ERRORS=0 SKIPPED=0 XML_FILES=38`。
- 追加したサーバー不要テストは 12 件（記録 3、再生プランナー 5、投影 2、service 2）。
  初回実行では重複スロットの検証を `assertFailsWith` の外で構築していたため 1 件が失敗し、
  `fromFields` 経由へ修正して再実行した結果が上記である。
- `& 'C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii\gradlew.bat' build --console=plain --no-daemon`
  → `BUILD SUCCESSFUL in 9s`（`verifyJarContents` と `check` を含む）。
- `git diff --check` → 差分警告なし。

実行時刻は 2026-11-26。Windows の非 ASCII パス問題を避けるため、Gradle は
`C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii` の junction 経由で実行した。
実サーバー、Bukkit mock、ブラウザ、E2E、フル統合スイート、in-game コマンドは未実施である。
