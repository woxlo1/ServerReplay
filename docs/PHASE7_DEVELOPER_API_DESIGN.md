# Phase 7 Developer API 設計（公開契約とプラグイン接続）

## 目的

外部プラグインが ServerReplay の内部ソースを変更せずに、記録へ独自の情報を渡せるようにする。
第一段で公開契約・不変値・記録セッションへの変換を追加し、第二段で `ServerReplay` の
ライフサイクルへ接続した。検証はサーバー不要テストとビルドのみである。

ライフサイクル通知 API、カスタム Entity データ、専用トラック、Inspector、Breakpoint、
解析、メタデータ、インポート／エクスポートの公開 API は今回の対象外である。

## 基本方針

- 公開パッケージは `com.woxloi.serverreplay.api` だけとする。
- Bukkit 型、内部の `RecordingSession` / `RecordingEvent` / `EventRecorder` は公開しない。
- 公開するのはインターフェースと不変値だけとし、実装クラスと接続モジュールは `internal` に置く。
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

## プラグイン接続

`ApiModule` は `ServerReplayModule` の内部実装として、記録モジュールの状態を公開 API へ接続する。

- `ServerReplay.onEnable` は `RecordingModule` を変数として保持し、`ConfigurationModule` →
  `RecordingModule` → `ReplayModule` → `ApiModule` → `CommandModule` の順で登録する。
- `ApiModule.initialize()` は `DefaultServerReplayApi` を一度だけインストールする。
  二重インストールの場合は `ModuleInitializationException` とし、既存実装を壊さない。
  失敗メッセージは `ConsoleMessages.apiInstallFailed()` の日本語固定文であり、内部例外本文は渡さない。
- `ApiModule.shutdown()` は自分がインストールした同一インスタンスだけを解除する。
  `ModuleManager` は逆順で停止するため、`RecordingModule` より先に API が閉じる。
- `RecordingModule.activeSession()` と `isRecordingActive()` は記録セッションの有無と状態を
  公開 API 側へ渡す内部境界である。Bukkit 型やセッション実体は API 契約へ露出しない。
- 記録が無効、セッションが無い、または記録停止との競合が起きた場合は `UNAVAILABLE` を返す。
  容量超過は `DROPPED`、受け入れは連番付きの `ACCEPTED` を返す。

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

- ライフサイクルイベント、カスタム Entity データ、専用トラック、Inspector、Breakpoint、
  カスタム解析、カスタムメタデータ、インポート／エクスポート。
- Paper 実サーバー、Bukkit mock、他プラグインからの実際の呼び出し、E2E、フル統合スイート。
- API 成果物の Maven 公開と安定版リリース。

## 検証

サーバー不要テストとビルドのみを実行した。実行時刻は 2026-11-26。
Windows の非 ASCII パス問題を避けるため、Gradle は
`C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii` の junction 経由で実行した。
接続段階の初回テストは `MessagesTest` の期待文言との不一致で失敗したため、
`ConsoleMessages.apiInstallFailed()` を `Developer API の公開に失敗しました。` に修正して再実行した。

- `& 'C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii\gradlew.bat' test --rerun-tasks --console=plain --no-daemon`
  → `BUILD SUCCESSFUL in 1m 2s`、`TEST_EXIT=0`、`TESTS=374 FAILURES=0 ERRORS=0 SKIPPED=0 XML_FILES=61`。
- `& 'C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii\gradlew.bat' build --console=plain --no-daemon`
  → `BUILD SUCCESSFUL in 7s`（`verifyJarContents` と `check` を含む）。
- `git diff --check` → exit 0。

追加したサーバー不要テストは接続段階の 6 件（`ApiModule` 5、`MessagesTest` 1）で、
コア段階の 17 件と合わせて合計 23 件、全 374 件が成功した。
Paper 実サーバー、Bukkit mock、他プラグインからの呼び出し、ブラウザ、E2E、
フル統合スイート、in-game コマンドは未実施である。`ApiModule` の接続はサーバー不要テストで
検証しており、実サーバー上で API が利用可能であることや一般提供は主張しない。
