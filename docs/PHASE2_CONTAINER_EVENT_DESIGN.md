# Phase 2 コンテナ操作イベント設計

## 目的

「チャット／コンテナ／ブロック NBT」の残りとして、コンテナを開いた後のクリック、
ドラッグ、閉じる操作を追跡し、操作後の内容をリプレイ専用ワールドへ反映する。
NBT、アイテムメタデータ、エンチャント、表示名、コンテナ名、完全なインベントリ履歴は扱わない。

## 基本方針

- `RecordingFormat.VERSION` は `1` のままとし、additive なイベント種別を追加する。
- 公開 Bukkit API の `InventoryClickEvent`、`InventoryDragEvent`、`InventoryCloseEvent` だけを購読する。
- クリック／ドラッグは `MONITOR` の後、`plugin.server.scheduler.runTask` で次の tick に内容を読む。
- 閉じる操作は確定済みとして、その場で内容を読む。
- `inventory.holder` が `org.bukkit.block.Container` の場合だけ記録する。
- 非空スロットのスロット番号、`Material.name`、個数だけを記録する。
- 1 イベント最大 54 スロット、8 座標、128 アイテムを上限とする。
- 座標、種別、スロット、個数、重複が不正なら記録境界と再生投影の両方で拒否する。
- 同じ座標にブロック配置／破壊イベントがある場合は、コンテナ変更の適用から外す。
- 1 件でも検証に失敗したら変更一覧全体を適用せず、再生を失敗として専用ワールドを清掃する。
- `seek` では過去の操作を再現せず、現在の投影状態に残る最新内容だけを再適用する。
- NMS、サーバー内部、パケットには触れない。

## 記録形式

`CONTAINER_CHANGE` イベントの `fields` は次のとおりである。

| キー | 値 |
|---|---|
| `player` | 操作者名（1..64 文字、制御文字なし） |
| `block_type` | `Material.name` と一致する大文字のブロック種別名 |
| `x` / `y` / `z` | 整数座標。初期コンテナと同じ範囲 |
| `item_count` | アイテム数（0..54） |
| `items[i].slot` | 0..53、1 イベント内で重複不可 |
| `items[i].material` | `Material.name` と一致する大文字のアイテム種別名 |
| `items[i].amount` | 1..64 |

旧レコードに `CONTAINER_CHANGE` が無くても読み込みは変わらない。
`EventRecorder.containerChange` は `ContainerSnapshot` の既存検証を使い、
不正な値を event buffer へ渡す前に拒否する。

## 投影と判定

`ReplayStateProjector` は `CONTAINER_CHANGE` を座標をキーにした `LinkedHashMap` へ入れ、
同じ座標の後続イベントで上書きする。したがって再生側は全操作履歴ではなく、
各座標の最新内容だけを受け取る。

`item_count` と実際の `items[i]` キーが一致しない場合、不足・余分なフィールドがある場合、
数値や種別が不正な場合は日本語の `IllegalArgumentException` で投影全体を拒否する。
同じ座標に `blockChanges` がある場合は、初期コンテナと同じく変更の適用から外す。

## 再生計画と適用

`ReplayContainerChangePlaybackPlanner.plan(state)` は初期コンテナと同じ
`ReplayContainerPlaybackPlanner.validate` を使い、件数、総アイテム数、座標、種別、
アイテム種別、スロットの重複を検証する。1 件でも不正なら `Failure` とし、
`ReplayService` は target を呼ばずに再生を停止し、専用ワールドを清掃する。

`ReplayPlaybackTarget.applyContainerChanges` は既定で no-op であり、
`BukkitReplayPlaybackTarget` は既存の `applyContainers` へ委譲する。
書き込みは `Inventory.clear()` と `Inventory.setItem()` だけを使い、
途中で失敗した場合は書き込み前の内容へ戻す。

## 対象外

- 完全な NBT、アイテムメタデータ、エンチャント、表示名、コンテナ名。
- click / drag ごとの差分、完全なインベントリ履歴、アイテムの移動元と移動先。
- ブロックエンティティのカスタムデータ、初期地形パッチ外のコンテナ再構築。
- Paper 実サーバー、Bukkit mock、ブラウザ、E2E、フル統合スイート、in-game コマンドによる検証。
- 一般提供、サポートティア、バージョン互換性の主張。

## 検証

Paper スモークは別段階とし、ここではサーバー不要テストのみを実行した。

- `& 'C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii\gradlew.bat' compileKotlin compileTestKotlin --console=plain --no-daemon`
  → 記録側は `BUILD SUCCESSFUL in 34s`、再生側追加後は `BUILD SUCCESSFUL in 44s`。
- `& 'C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii\gradlew.bat' test --rerun-tasks --console=plain --no-daemon`
  → 最終実行は `BUILD SUCCESSFUL in 40s`、`TESTS=255 FAILURES=0 ERRORS=0 SKIPPED=0 XML_FILES=40`。
- 追加したサーバー不要テストは 13 件（記録 2、再生プランナー 6、投影 3、service 2）。
  初回実行では service テストが空の初期コンテナ呼び出しを想定していず 1 件が失敗したため、
  実際の `applyContainers(..., 0)` 呼び出しを期待値へ反映して再実行した。
- `& 'C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii\gradlew.bat' build --console=plain --no-daemon`
  → `BUILD SUCCESSFUL in 11s`（`verifyJarContents` と `check` を含む）。
- `git diff --check` → 差分警告なし。

実行時刻は 2026-11-26。Windows の非 ASCII パス問題を避けるため、Gradle は
`C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii` の junction 経由で実行した。
実サーバー、Bukkit mock、ブラウザ、E2E、フル統合スイート、in-game コマンドは未実施である。
