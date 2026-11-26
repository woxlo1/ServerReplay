# Phase 7 Developer API 設計（第一段：公開契約とカスタムイベント）

## 目的

外部プラグインが ServerReplay の内部ソースを変更せずに、記録へ独自の情報を渡せる第一段を追加する。
今回はサーバー不要の契約・不変値・記録セッションへの変換までを対象とし、`ServerReplay` への
インストール（Bukkit ライフサイクル接続）は後続の接続段階で行う。

ライフサイクル通知、カスタム Entity データ、専用トラック、Inspector、Breakpoint、解析、
メタデータ、インポート／エクスポートの公開 API は今回の対象外である。

## 基本方針

- 公開パッケージは `com.woxloi.serverreplay.api` だけとする。
- Bukkit 型、内部の `RecordingSession` / `RecordingEvent` / `EventRecorder` は公開しない。
- 公開するのはインターフェースと不変値だけとし、実装クラスは `internal` に置く。
- 外部プラグインは `ServerReplayApiProvider.get()` だけを呼ぶ。インストールと解除は本体だけが行う。
- 二重インストールは拒否し、解除は同一インスタンスだけに効かせる。未インストール時は
  `UnavailableServerReplayApi` を返し、例外ではなく `UNAVAILABLE` を返す。
- 例外本文、内部パス、Bukkit オブジェクトは結果へ含めない。
- API バージョンは `ApiVersion.CURRENT = 1.0.0` とし、破壊的変更はメジャー更新とする。

## 公開境界

| 種別 | 名前 | 役割 |
|---|---|---|
| インターフェース | `ServerReplayApi` | `version` / `isRecording` / `recordCustomEvent` |
| インターフェース | `CustomEventSink` | カスタムイベントを受け取る内部向け境界 |
| 値 | `CustomEvent` | 検証済みの入力。`of` で生成し、マップをコピーして保持 |
| 値 | `CustomEventAck` | `ACCEPTED` / `DROPPED` / `UNAVAILABLE` / `REJECTED` と理由・連番 |
| 列挙 | `CustomEventStatus` / `CustomEventRejection` | 公開結果コード |
| オブジェクト | `ServerReplayApiProvider` | 外部プラグイン向けの取得口 |
| 既定実装 | `UnavailableServerReplayApi` | 未インストール時の fail-closed 実装 |

内部実装は `DefaultServerReplayApi` と `SessionCustomEventSink` に置く。
`SessionCustomEventSink` は内部形式の種別を `CUSTOM:<pluginId>:<type>` として組み立て、
追加情報は呼び出し側からコピーした値をそのまま渡す。組み込みイベント種別との衝突を避けるため、
名前空間は接頭辞とプラグイン ID で分ける。連番と容量超過の扱いは既存の
`RecordingSession.record` に委譲する。

## 入力制限

| 項目 | 制限 |
|---|---|
| プラグイン ID / イベント種別 / 追加情報キー | 1〜64 文字の ASCII トークン（`A-Z a-z 0-9 . _ -`） |
| ワールド名 | 省略可。1〜64 文字で、制御文字と `§` を拒否 |
| 追加情報の値 | 0〜256 文字で、制御文字と `§` を拒否 |
| 追加情報の件数 | 最大 16 件 |

不正な入力は `CustomEvent.of` の時点で `IllegalArgumentException` となる。
記録停止との競合やセッション不在は `UNAVAILABLE`、容量超過は `DROPPED` として返す。
例外本文を呼び出し側へ渡さない。

## 対象外

- `ServerReplay` への API インストールと解除（後続の接続段階）。
- ライフサイクルイベント、カスタム Entity データ、専用トラック、Inspector、Breakpoint、
  カスタム解析、カスタムメタデータ、インポート／エクスポート。
- Paper 実サーバー、他プラグインからの実際の呼び出し、E2E、フル統合スイート。
- API 成果物の Maven 公開と安定版リリース。

## 検証

サーバー不要テストのみを実行した。実行時刻は 2026-11-26。
Windows の非 ASCII パス問題を避けるため、Gradle は
`C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii` の junction 経由で実行した。

- `& 'C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii\gradlew.bat' compileKotlin compileTestKotlin --console=plain --no-daemon`
  → 初回はテストのキャスト不足で失敗。修正後の `test --rerun-tasks` に含まれるコンパイルは成功。
- `& 'C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii\gradlew.bat' test --rerun-tasks --console=plain --no-daemon`
  → `BUILD SUCCESSFUL in 1m 23s`、`TESTS=368 FAILURES=0 ERRORS=0 SKIPPED=0 XML_FILES=60`。
- `& 'C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii\gradlew.bat' build --console=plain --no-daemon`
  → `BUILD SUCCESSFUL in 9s`（`verifyJarContents` と `check` を含む）。
- `git diff --check` → exit 0。

追加したサーバー不要テストは 17 件（`CustomEvent` 7、`CustomEventAck` 3、
`ServerReplayApi` 7）で、合計 368 件が成功した。
Paper 実サーバー、Bukkit mock、他プラグインからの呼び出し、ブラウザ、E2E、
フル統合スイートは未実施である。API が利用可能と主張するのはコア契約のみで、
プラグイン接続と一般提供は未実装である。
