# Phase 3 デバッガーコア設計（第一段）

## 目的

Phase 3「debugger」の第一段として、Bukkit やサーバー状態に依存しない
`com.woxloi.serverreplay.debugger` パッケージを追加する。記録済みファイルから導いた
タイムラインを、任意の時刻で検査できる不変なイベントトレース・ブレークポイント・
Inspector として扱うことを目的とする。コマンドアダプタ、UI、実サーバー接続は含まない。

## 基本方針

- 公開済みの `ReplayTimeline` / `ReplaySession` / `ReplayStateProjector` だけを利用する。
- 経過時刻は `ReplayTimeline.relativeNanos(event)` から導く。`RecordingEvent.timestampNanos`
  は絶対時刻なので、デバッガーの参照時刻と混同しない。
- `ReplayFrame.events` はそのフレームで**新たに発生した**イベントだけであり、過去の
  イベントを保持しない。過去の検査には完全なトレースを使う。
- 検査は `ReplaySession.stateAt(elapsedNanos)` を呼ぶ。このメソッドはカーソルを変更しない
  ため、再生位置を壊さずに任意の時点を参照できる。
- ライブな Bukkit オブジェクト、NMS、サーバー内部、パケットは扱わない。
- 利用者向け文字列は導入しない。内部の検証例外は日本語で、ログや表示へ渡す前に呼び出し側が
  既存の日本語メッセージカタログへ変換する。
- `RecordingFormat.VERSION` は変更せず、記録形式にも新しいフィールドを追加しない。

## 構成

| クラス | 役割 |
|---|---|
| `DebuggerLimits` | 文字列・トレース・照会・ブレークポイントの上限と検証 |
| `ReplayTraceEntry` | 連番、経過時刻、種別、ワールド、追加情報を持つ不変な 1 イベント |
| `ReplayEventTrace` | タイムライン全体を経過時刻付きで保持し、時刻検索と範囲照会を提供 |
| `ReplayBreakpoint` | 種別／ワールド／連番の一致条件。1 つ以上の条件を必須とする |
| `ReplayInspection` | 指定時刻、現在イベント、スナップショット時刻、投影状態、一致ブレークポイント |
| `ReplayInspector` | セッションを変更せずに `ReplayInspection` を生成 |

`ReplayTraceEntry` と `ReplayInspection` は、渡されたコレクションを防御的にコピーするため
通常の `class` として実装する（Kotlin の `data class` はプライマリコンストラクタ引数を
プロパティに制限する）。`fields` と `matchedBreakpoints` は外部から変更できない。

## トレース

`ReplayEventTrace.from(timeline)` は `timeline.events` を連番順に変換する。
先頭イベントの経過時刻は常に 0 である。イベントが同一時刻なら連番の昇順を要求し、
逆順のトレースは生成時に拒否する。外部から一覧を渡す場合もコピーして保持する。

- `lastAtOrBefore(elapsedNanos)`：指定時刻以前で最後のイベント。先頭より前は `null`。
- `between(fromNanos, toNanos)`：両端を含む範囲照会。開始時刻が終了時刻を超える場合と
  結果が上限を超える場合は拒否する。

## ブレークポイントと検査

`ReplayBreakpoint` は `type` / `world` / `sequence` のうち 1 つ以上を指定する。
複数指定時は**すべて*が一致した場合だけ検出する。空文字、128 文字超、制御文字、
負の連番は拒否する。

`ReplayInspector.inspect(session, elapsedNanos, breakpoints, trace)` は次を返す。

- `currentEntry`：`trace.lastAtOrBefore(elapsedNanos)` の結果。
- `matchedBreakpoints`：`currentEntry` に一致したブレークポイントのみ。
- `state`：`session.stateAt(elapsedNanos)`。スナップショットが無い時刻は `null`。
- `snapshotTimestampNanos`：`state.snapshotTimestampNanos`。

`trace` を渡すと再計算を避けられる。省略時はセッションから生成する。
検査後も `session.currentIndex()` と `session.elapsedNanos()` は変化しない。

## 上限

| 項目 | 上限 |
|---|---|
| 文字列（種別・ワールド名・条件値） | 128 文字 |
| 1 トレースのイベント数 | 10,000 |
| 1 範囲照会の結果数 | 256 |
| 1 検査のブレークポイント数 | 32 |

いずれも超過時は `IllegalArgumentException` で拒否する。トレースの生成時に全件を検証し、
照会時に部分的な切り捨ては行わない。

## 対象外

- `/sr debug` などのコマンド、権限、タブ補完、プレイヤー向け表示、Web UI。
- タイムトラベル操作、`ReplayService` との接続、実サーバー上の再生制御。
- ブレークポイントの永続化、条件式の評価、フィールド値の比較、イベントの変更。
- Paper 実サーバー、Bukkit mock、ブラウザ、E2E、フル統合スイート、in-game コマンドによる検証。
- 一般提供、サポートティア、バージョン互換性の主張。

## 検証

サーバー不要テストのみを実行した。実行時刻は 2026-11-26。
Windows の非 ASCII パス問題を避けるため、Gradle は
`C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii` の junction 経由で実行した。

- `& 'C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii\gradlew.bat' compileKotlin compileTestKotlin --console=plain --no-daemon`
  → 初回は `data class` の非プロパティ引数で 2 件のコンパイルエラー。
  通常 `class` へ変更後の再実行は `BUILD SUCCESSFUL in 24s`。
- `& 'C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii\gradlew.bat' test --rerun-tasks --console=plain --no-daemon`
  → 初回は 2 件失敗（空白の種別が許可されていたことと、先頭スナップショットの経過時刻 0
  を「スナップショット前」と誤って期待したテスト）。修正後の再実行は
  `BUILD SUCCESSFUL in 1m 11s`、`TESTS=273 FAILURES=0 ERRORS=0 SKIPPED=0 XML_FILES=43`。
- `& 'C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii\gradlew.bat' build --console=plain --no-daemon`
  → `BUILD SUCCESSFUL in 10s`（`verifyJarContents` と `check` を含む）。

追加したサーバー不要テストは 18 件（トレース 7、ブレークポイント 5、Inspector 6）である。
`ReplayTimeline.relativeNanos` が先頭イベントを 0 とすること、およびスナップショットが
経過時刻 0 に存在し得ることは既存の再生コアの契約に合わせてテストを修正した。
実サーバー、Bukkit mock、ブラウザ、E2E、フル統合スイート、in-game コマンドは未実施である。
