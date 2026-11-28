# Phase 2 看板テキスト記録・再生設計（第一段）

## 目的

「チャット／コンテナ／ブロック NBT」の一段として、スナップショット時点の看板 4 行を
v1 互換で記録し、リプレイ専用ワールドへ初期状態として適用する。
NBT やコンポーネント装飾には触れず、公開 Bukkit API の `Sign.getLine` / `Sign.setLine`
が扱う文字列だけを対象にする。

## 基本方針

- 走査対象は `BukkitSnapshotSource` が取得した初期地形パッチの x/z とし、
  看板は床面の上に立つため高さは `terrain.y + 1` とする。
- `Block.getState()` が `org.bukkit.block.Sign` の場合だけ読み取る。
- 1 スナップショット最大 8 看板、1 看板最大 4 行、1 行最大 128 文字、
  スナップショット全体で最大 32 行とする。
- 制御文字を含む行、過長行、重複座標は記録時点でスキップまたは拒否する。
- NBT、コンポーネント装飾、裏面、wax / glow、色、編集可否、初期地形パッチ外の看板、
  看板変更イベントの追跡は扱わない。
- 記録側の行長上限は 128 文字だが、実サーバーが行を切り詰める可能性があり、
  文中の完全一致は主張しない。地形の最上層の 1 つ上は build 範囲外のため記録しない。
- `RecordingFormat.VERSION` は `1` のまま変更しない。
- 書き込み先は `ReplayWorldId` が指すリプレイ専用ワールドだけとし、
  NMS、サーバー内部、パケットには触れない。
- 同じ座標にブロック配置／破壊イベントがある場合は、初期看板の適用を外す。
- 1 件でも検証に失敗したら看板全体を適用せず、再生を失敗として専用ワールドを清掃する。

## 記録形式との互換性

`SNAPSHOT` イベントの平坦な `fields` に、次のキーを追加できるものとして扱う。

| キー | 値 |
|---|---|
| `sign_count` | 看板数（0..8） |
| `signs[i].x` / `y` / `z` | 整数座標。地形と同じ範囲 |
| `signs[i].type` | `Material.name` と一致する大文字英数字・アンダースコア、最大 128 文字 |
| `signs[i].line_count` | 行数（0..4） |
| `signs[i].lines[j]` | 最大 128 文字、制御文字不可、空行可 |

看板が 0 個の場合は `sign_count` も含めキーを追加しない。
`RecordingSnapshot.fromFields` はキーが無い旧 v1 レコードを `signs = emptyList()` として復元する。
件数、座標、種別、行数、行テキストが不正な場合は日本語の `IllegalArgumentException` で拒否する。

## 投影と適用

`ReplayProjectedState.initialSigns` はスナップショット由来の不変一覧である。
`ReplayStateProjector` が起点スナップショットの `signs` から生成し、
同じ座標に `blockChanges` が存在する看板を取り除く。

`ReplaySignPlaybackPlanner.plan(state)` は次を満たす。

- 看板数、総行数、座標、種別、行テキスト、重複座標を検証する。
- 1 件でも不正なら `Failure` とし、1 枚も適用しない。
- 出力は入力順を保つ不変一覧とする。

`ReplayService` はブロック変更とコンテナの後に看板を適用し、その後にプレイヤー姿勢、
エンティティ姿勢、チャットを適用する。コンテナと同様、初期看板は `seek` の後も
現在スナップショットから再適用する。

## Bukkit adapter

`BukkitReplayPlaybackTarget.applySigns` は次を行う。

1. メインスレッドと専用ワールドを確認する。
2. 記録された座標がワールドの範囲内であることを確認する。
3. 記録された種別が `Material.isBlock` の完全一致であることを確認する。
4. 対象の `Block.getState()` が `Sign` であることを確認する。
5. 行の長さと制御文字を検証してから、4 行すべてを `setLine` で置き換えて `update()` する。
6. 途中で失敗した場合は、変更済み看板を書き込み前の 4 行へ戻す。

`Sign.getLine` / `Sign.setLine` は非推奨 API であるため、呼び出し箇所だけに
`@Suppress("DEPRECATION")` を付与する。

## 対象外

- 完全な NBT、アイテム／テキスト装飾、裏面、wax / glow、色、編集可否。
- 看板の内容変更イベントの追跡、プレイヤー操作の同期。
- 初期地形パッチ外の看板、全ワールドの看板再構築。
- Paper 実サーバー、Bukkit mock、E2E、フル統合スイート、in-game コマンドによる検証。
- 一般提供、サポートティア、バージョン互換性の主張。

## 検証

Paper スモークは別段階とし、ここではサーバー不要テストのみを実行した。

- `& 'C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii\gradlew.bat' compileKotlin compileTestKotlin --console=plain --no-daemon`
  → `BUILD SUCCESSFUL in 52s`（高さ境界ガード追加前の確認）。
- `& 'C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii\gradlew.bat' test --rerun-tasks --console=plain --no-daemon`
  → 当時の最終実行は `BUILD SUCCESSFUL in 1m`、`TESTS=242 FAILURES=0 ERRORS=0 SKIPPED=0 XML_FILES=39`。
- 追加したサーバー不要テストは 14 件（記録 3、再生プランナー 7、投影 2、service 2）。
  初回実行では不正な `ReplaySignState` を `assertFailsWith` の外で構築していたため 2 件が失敗し、
  構築時拒否の検証へ修正して再実行した。高さ境界ガード追加後も全件成功した。
- `& 'C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii\gradlew.bat' build --console=plain --no-daemon`
  → 最終実行は `BUILD SUCCESSFUL in 9s`（`verifyJarContents` と `check` を含む）。
- `git diff --check` → 差分警告なし。

実行時刻は 2026-11-26。Windows の非 ASCII パス問題を避けるため、Gradle は
`C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii` の junction 経由で実行した。
同じ最終検証を非 ASCII のリポジトリパスから実行したときは既知の test worker 問題で失敗したが、
コード失敗ではない。実サーバー、Bukkit mock、ブラウザ、E2E、フル統合スイート、
in-game コマンドは未実施である。
