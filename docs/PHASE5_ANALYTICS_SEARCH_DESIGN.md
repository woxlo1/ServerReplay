# Phase 5 解析／コンバット／ヒートマップ／検索設計（コアと `/sr stats` / `/sr search` 接続）

## 目的

Phase 5 のサーバー不要コアとして、保存済みリプレイのタイムラインだけを根拠に、参加者統計、
ブロック統計、ヒートマップ、検索を実行できるようにする。加えて、保存済み `.srr` を明示指定する
`/sr stats` と `/sr search` を接続する。コンバットは将来の記録契約だけを定義し、
現行 recorder が発行しないため、実記録があると主張しない。

UI、実サーバー、SQLite インデックス（本設計の対象外。後続スライスで再構築・検索コアを追加済み）、
圧縮、チャンク分割、改ざん検証、E2E、一般提供は含まない。

## 基本方針

- 根拠は `ReplaySession.timeline.events` と `ReplayTimeline.relativeNanos` だけである。
- 既存の `EventRecorder` が実際に発行する `PLAYER_JOIN` / `PLAYER_QUIT` / `PLAYER_CHAT` /
  `BLOCK_BREAK` / `BLOCK_PLACE` / `CONTAINER_CHANGE` だけを認識済みイベントとして集計する。
- 未知の種別は `typeCounts` には含めるが、認識済みイベント数と各種統計には含めない。
- フィールド欠落、不正文字列、不正座標は `invalidEventFields` として数え、例外を投げない。
- 解析・検索は `ReplayCursor` を変更しない。
- `.srr` 形式と `RecordingFormat.VERSION` は変更しない。
- NMS、サーバー内部、パケットには触れない。Bukkit 依存も追加しない。

## 構成

| パッケージ | クラス | 役割 |
|---|---|---|
| `analytics` | `AnalyticsLimits` | 文字列、座標、セルサイズ、結果件数の上限と検証 |
| `analytics` | `ReplayParticipantStats` | 参加者ごとの参加・退出・チャット・ブロック・コンテナ回数 |
| `analytics` | `ReplayBlockStats` | ブロック種別ごとの破壊・設置回数 |
| `analytics` | `ReplayHeatmapCell` | ワールドと丸め座標をキーにした破壊・設置回数 |
| `analytics` | `ReplayAnalyticsReport` | 集計結果と上限超過数を保持する不変データ |
| `analytics` | `ReplayAnalyticsAnalyzer` | タイムラインから解析結果を導く |
| `combat` | `ReplayCombatEventContract` | 将来のコンバット種別とフィールド名の契約 |
| `combat` | `ReplayCombatSummary` / `ReplayCombatResult` | 将来契約の統計と「記録なし」結果 |
| `combat` | `ReplayCombatAnalyzer` | 将来契約だけを解釈する解析器 |
| `search` | `SearchLimits` / `ReplaySearchQuery` | 検索条件の上限と検証 |
| `search` | `ReplaySearchHit` / `ReplaySearchResult` | 経過時刻付きの検索結果 |
| `search` | `ReplaySearchEngine` | タイムラインを走査する検索器 |
| `command` | `AnalyticsSessionSource` / `AnalyticsSessionResult` / `ReplayFileAnalyticsSessionSource` | 解析・検索対象の読み込み境界。正規化済みパスだけを開き、失敗を分類 |
| `command` | `StatsSubcommand` / `SearchSubcommand` | `serverreplay.status` 権限、引数検証、解析・検索、日本語表示 |

## 解析契約

`ReplayAnalyticsAnalyzer.analyze(session)` は次を返す。

- `sourceEventCount`：タイムラインの全イベント数。
- `recognizedEventCount`：既知の 6 種別の件数。フィールド不正でも既知種別なら含まれる。
- `typeCounts`：全種別の件数。キーの昇順で保持する。
- `participants`：操作回数の多い順、同点は名前順。既定上限は 256 件。
- `blocks`：破壊＋設置の多い順、同点は種別順。既定上限は 256 件。
- `heatmap`：破壊＋設置の多い順、同点はワールド・セル座標順。既定上限は 1024 件。
- `invalidEventFields`：既知種別のうち、必要フィールドが不正だった件数。
- `participantOverflow` / `blockTypeOverflow` / `heatmapCellOverflow`：上限で除外した種類数。

参加者は `player` フィールドをキーにする。チャットは opt-in の記録なので、記録が無ければ
チャット統計も 0 になる。コンテナ操作は非空スロットの商品情報ではなく、操作回数だけを数える。

## ヒートマップ

`cellSize` は 1〜256 で、既定は 16。座標は `Math.floorDiv` で負方向にも正しく丸める。
`x = -16` は `cellX = -1`、`x = -1` も `cellX = -1` である。
破壊と設置を別カウンタで保持し、並び順には合計を使う。
ワールド名が無いイベントや座標が範囲外のイベントはヒートマップへ入れず、
`invalidEventFields` に数える。

## コンバットの扱い

`ReplayCombatEventContract` は `COMBAT_DAMAGE` / `COMBAT_DEATH` と、
`attacker` / `victim` / `amount` を定義する。これは将来の拡張契約であり、
`EventRecorder` は現在これらのイベントを発行しない。

`ReplayCombatAnalyzer.analyze(session)` は契約種別が 1 件も無ければ
`ReplayCombatResult.Unavailable` を返す。将来の記録に契約種別が存在する場合に限り、
記録済み文字列フィールドからダメージ、キル、死亡を集計する。
不正な `amount` や欠落した参加者は `invalidFields` に数える。
この解析器は現在の `.srr` にコンバット記録が存在するとは主張しない。

## 検索契約

`ReplaySearchQuery` は次の条件を組み合わせられる。

- `text`：種別、ワールド名、フィールド値に対する大文字小文字を区別しない部分一致。
- `type`：イベント種別の完全一致（大文字小文字を区別しない）。
- `player`：`player` フィールドの完全一致（大文字小文字を区別しない）。
- `world`：イベントのワールド名の完全一致（大文字小文字を区別しない）。
- `fromNanos` / `toNanos`：タイムライン開始からの経過時刻（両端を含む）。
- `limit`：既定 32、最大 128。

`ReplaySearchEngine` は時刻範囲内のイベントだけを走査し、時刻・連番の昇順で結果を返す。
上限を超える一致があっても走査を続け、`truncated = true` で除外を明示する。
検索は再生カーソルを動かさない。

## 上限

| 項目 | 上限 |
|---|---|
| 参加者統計 | 256 件 |
| ブロック種別統計 | 256 件 |
| ヒートマップセル | 1024 件 |
| 文字列（解析対象） | 64 文字、空不可、制御文字不可 |
| 検索文字列 | 128 文字、空不可、制御文字不可 |
| 検索条件の名前 | 64 文字 |
| 検索結果 | 既定 32 件、最大 128 件 |
| ヒートマップセルサイズ | 1〜256、既定 16 |
| コマンドの表示件数 | 参加者／ブロック／ヒートマップ／検索の各セクション 5 件 |

上限超過は黙って捨てず、それぞれの overflow、`truncated`、または省略件数で明示する。

## コマンド接続

`/sr stats <file> [cell-size]` と `/sr search <file> <text> [limit]` を追加した。
どちらも `serverreplay.status` 権限を要求し、既存の `ReplayService` と再生カーソルを変更しない。

`stats` は引数 1〜2 個だけを受け付け、`cell-size` は 1〜256（省略時 16）である。
`search` は引数 2〜3 個だけを受け付け、検索文字列は 1〜128 文字で、制御文字と
`§` を拒否する。`limit` は 1〜128（省略時 32）である。

入力は `AnalyticsSessionSource` 経由で `ReplayPaths.resolve` と `ReplayFileLoader` だけを使う。
パス拒否と読み込み失敗を別の結果型で分類し、内部例外の本文は利用者へ渡さない。
表示は各セクション最大 5 件で、残りは追加件数または省略件数として日本語で返す。
コンバット契約が記録に無い場合は「コンバット記録: なし」を返し、実記録を主張しない。

| クラス | 役割 |
|---|---|
| `AnalyticsSessionSource` / `AnalyticsSessionResult` | 解析・検索対象の読み込み境界 |
| `ReplayFileAnalyticsSessionSource` | `ReplayPaths` と `ReplayFileLoader` を使う実装 |
| `StatsSubcommand` | 権限・引数・解析結果とコンバット状況の日本語表示 |
| `SearchSubcommand` | 権限・引数・検索結果と省略件数の日本語表示 |

## 対象外

- 解析／検索の UI、ダッシュボード、グラフ描画。
- コンバットイベントの実記録、ダメージ源のサーバー取得、NMS、パケット。
- エンティティ AI / NBT、完全なインベントリ履歴、全ワールド再構築。
- SQLite インデックスの記録フロー接続と自動化（再構築・検索コアは後続スライスで追加済み）、Zstandard 圧縮の記録フロー接続、チャンク分割の記録フロー接続、認証付き改ざん検証、大規模最適化。
- Paper 実サーバー、Bukkit mock、ブラウザ、E2E、フル統合スイート、in-game コマンドの検証。
- 一般提供、サポートティア、バージョン互換性の主張。

## 検証

サーバー不要テストのみを実行した。実行時刻は 2026-11-26。
Windows の非 ASCII パス問題を避けるため、Gradle は
`C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii` の junction 経由で実行した。

- `& 'C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii\gradlew.bat' compileKotlin --console=plain --no-daemon`
  → `BUILD SUCCESSFUL in 19s`。
- `& 'C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii\gradlew.bat' compileKotlin compileTestKotlin --console=plain --no-daemon`
  → `BUILD SUCCESSFUL in 22s`。
- `& 'C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii\gradlew.bat' test --rerun-tasks --console=plain --no-daemon`
  → 検索時刻の期待値誤りで 1 件失敗したため修正し、最終再実行は
  `BUILD SUCCESSFUL in 43s`、`TESTS=351 FAILURES=0 ERRORS=0 SKIPPED=0 XML_FILES=57`。
- `& 'C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii\gradlew.bat' build --console=plain --no-daemon`
  → `BUILD SUCCESSFUL in 11s`（`verifyJarContents` と `check` を含む）。
- `git diff --check` → exit 0（差分警告なし）。

サーバー不要テストはコア 14 件とコマンド接続 21 件を追加し、合計 351 件が成功した。
コマンド接続 21 件の内訳は、`StatsSubcommand` 7、`SearchSubcommand` 8、
`ReplayFileAnalyticsSessionSource` 3、`ServerReplayCommand` 2、`Messages` 1 である。
実サーバー、Bukkit mock、ブラウザ、E2E、フル統合スイート、in-game コマンドは未実施である。
