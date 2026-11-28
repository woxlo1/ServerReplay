# ストレージ統合

## 目的

`RecordingBuffer` に溜まった不変イベントを、バイナリ形式 v1 の `.srr` ファイルへ書き出す。
第 1 段ではサーバー非依存のファイル管理とバッファの排水を実装し、第 2 段でプラグインのライフサイクルへ接続する。

## 設定

- `recording.storage-enabled`（既定 `false`）
- `recording.enabled` が `true` のときだけ保存処理を開始する。
- 有効な場合のみ、プラグインのデータフォルダー配下 `records/` へファイルを作成する。
- 定期フラッシュ間隔は 200 tick（10 秒）で、設定項目としては公開していない。
- 保存先パスは設定で受け取らず、プラグインが管理するディレクトリと固定名だけを使用する。
- セッション ID は英数字・`-`・`_` のみを許可し、パス区切りや `..` を含む値は拒否する。

## 書き出し手順

1. 一時ファイル `.<sessionId>.srr.tmp` を開き、ヘッダーを書き込む。
2. `RecordingFlusher` がバッファから最大 `batchSize` 件ずつ取り出し、ライターへ渡す。
3. 定期的にストリームをフラッシュする。
4. 停止時には残りをすべて取り出し、フッターを書き出してストリームを閉じる。
5. 一時ファイルを `records/<sessionId>.srr` へ atomic move する。
6. 例外が発生した場合は一時ファイルを削除し、不完全なファイルを完成ファイルとして公開しない。

`java.nio.file.AtomicMoveNotSupportedException` の場合は `REPLACE_EXISTING` 付きの通常 move へフォールバックする。

## 失敗時の扱い

- ファイル I/O の失敗は日本語のログへ記録し、サーバーを停止させない。
- バッファの破棄件数は従来どおり `RecordingBuffer.droppedEvents()` で確認できる。
- 書き出しに失敗したイベントは再キューせず、不完全な記録として扱う。

## 実装済みのコンポーネント

| コンポーネント | 責務 |
|---|---|
| `RecordingStorage` | 一時ファイルの作成、順次書き込み、完成ファイルへの atomic move、失敗時の一時ファイル削除 |
| `RecordingFlusher` | バッファをバッチ単位で排水し、ストリームをフラッシュする |
| `RecordingModule` | 有効時に非同期スケジューラで定期フラッシュし、停止時に残りを書き出してファイルを完成させる |
| `ConsoleMessages` | 保存開始・一時フラッシュ・保存完了・失敗の日本語ログ |

`RecordingSession.buffer()` は保存処理へバッファ参照を渡すためのアクセサです。
バッファ自体はスレッドセーフで、排水とイベント追加は同時に呼べます。

## 検証結果（2026-11-24）

`.\gradlew.bat clean build --console=plain --no-daemon` が `BUILD SUCCESSFUL` で、
64 件のテストがすべて `PASSED`（失敗 0）です。成果物は 1,845,904 バイトです。
サーバーなしのテストでは一時ディレクトリへ実際に `.srr` を書き出し、
`RecordingFileReader` でイベントを読み戻して一致を確認しました。

Paper 1.21.8 build 60 のスモークで、`RecordingModule` の初期化・停止、スケジューラ、
`plugins/ServerReplay/records/server.srr` への保存を確認しました。
約 39 秒間のスモークでは 18 件の `SNAPSHOT` イベントを保存し、停止時に正しく完成しました。
一時ボットによるスモークでは 44 件のイベント（`PLAYER_JOIN` 1 件、`BLOCK_BREAK` 1 件、
`PLAYER_QUIT` 1 件を含む）を保存し、`RecordingFileReader` で読み戻しました。
詳細は [Paper スモーク検証](PAPER_SMOKE.md) を参照してください。

未検証: 他のサーバーバージョン・実装。

## サーバー別記録レイアウト（Phase 8 第二段）

`com.woxloi.serverreplay.integration` に、マルチサーバー記録の基盤としてサーバー ID 検証とパス解決を追加しました。

- `ServerId.parse(raw)` は英数字・`-`・`_` の 1〜64 文字だけを `ServerIdResult.Valid` として受け付け、それ以外を `Invalid` とします。
- `ServerRecordingLayout.resolveDirectory(recordsRoot, serverId)` は `recordsRoot/<serverId>` を返します。`resolve(recordsRoot, serverId, fileName)` はこの結果を共有し、ファイル名の固定形式確認と `ReplayPaths` による最終解決を行います。
- 記録ルートが存在する場合は実パスへ正規化し、サーバー ID と同名の通常ファイルはディレクトリとして扱いません。解決先がルート外になる場合は `OutsideRoot` を返します。
- このコアはパスを解決するだけで、ディレクトリの作成、Bukkit 側の接続、既存の記録フローの変更は行いません。現行の保存先は引き続き `records/<sessionId>.srr` です。
- 当時はサーバー間の同期、共有ストレージ、書き出し済みファイルの検索への接続が未実装でした（後続スライスで共有ディレクトリ経由の固定一覧受け渡しコアと SQLite 検索コアを追加済み）。上限付き一覧コアのサーバー絞り込みは `/sr list` の引数へ接続済みです。

## 保存済み記録の一覧（Phase 8 第三段）

`com.woxloi.serverreplay.recording.catalog` に、保存済み記録の読み取り専用一覧を追加しました。

- `RecordingCatalog.list(recordsDirectory, serverId = null)` は固定形式の `.srr` だけを対象に、ファイル名の昇順で最大 1024 件を返します。`serverId` を指定すると `recordsDirectory/<serverId>` だけを一覧します。
- 返す `RecordingEntry` は `fileName` / `sizeBytes` / `manifestPresent` だけです。絶対パス、内部例外、マニフェスト本文は保持しません。
- シンボリックリンクを辿らず、サブディレクトリを再帰探索しません。各候補は `ReplayPaths` で記録ディレクトリ配下へ解決します。
- 上限を超えた場合、辞書順の先頭部分と `truncated = true` を返します。サーバー指定時は `InvalidServerId` / `PathRejected` も理由コードとして返します。
- マニフェストの有無だけを確認し、ダイジェスト検証は行いません。検証が必要な場合は `RecordingIntegrity.verify` を個別に呼び出します。
- `command.list` の `DirectoryRecordingCatalogSource` が `recording.catalog` を `/sr list` へ接続しています。`serverreplay.status` 権限で利用できます。
- `/sr list [server-id] [page]` は省略可能なサーバー ID で一覧を絞り、20 件／ページ・最大 52 ページで表示します。単一の数値引数はページ番号として扱い、数値のサーバー ID はページを明示します。不正な ID／ページ／引数数は内部例外や絶対パスを含まずに日本語で拒否します。
- UI、マニフェストのダイジェスト検証、実サーバー検証は未実装です。

## 記録のチャンク分割と再結合（Phase 8 第七段・第八段）

`com.woxloi.serverreplay.recording.chunk` に、形式 v1 の記録をイベント数で分割するコアと、検証済みチャンクを形式 v1 へ戻すコアを追加しました。

- `RecordingChunker.split` は既定 4096 イベントごと（1..16,384 指定可、最大 256 チャンク）に `.chunk-0001.srr` 形式のファイルへ書き出します。各ファイルは同じセッション ID と作成時刻を持つ形式 v1 です。
- `<base>.chunks.txt` に元ファイル名、セッション情報、各チャンクの連番・連番範囲・件数・サイズ・SHA-256 を固定順で書き出します。一覧とチャンクは一時ファイルから atomic move で公開します。
- `RecordingChunker.verify` は厳密 UTF-8・固定行順の一覧解析と、ファイル名、連番、サイズ、ダイジェストの照合を行います。理由コードに内部例外や絶対パスを含めません。
- `RecordingChunker.join` は検証済み一覧のチャンクだけを読み、セッション ID、作成時刻、イベント数、連番範囲、チャンク内とチャンク間の順序を照合して形式 v1 の 1 ファイルへ再結合します。
- 再結合の出力名は固定形式だけを受け付け、省略時は一覧の `source` を使います。入力チャンクと同じ名前、既存ファイル、100 万イベント超、64 MiB 超は拒否し、一時ファイルから上書きしない atomic move で公開します。
- 再結合の 7 件を含む合計 446 件のサーバー不要テストで検証しました。圧縮の記録フロー／再生への接続、UI、実サーバー検証は未実装です。

## 記録の Zstandard 圧縮（Phase 8 第九段）

`com.woxloi.serverreplay.recording.compression` に、形式 v1 の `.srr` を `.srr.zst` へ圧縮するコアと、
ヘッダー・SHA-256・Zstandard フレーム・形式 v1 を検証して展開するコアを追加しました。

- ヘッダーは `SRZSTD01` + バージョン 1 + 展開後サイズ + SHA-256 の 52 バイト固定です。
- 圧縮レベルは既定 3、1..19 を指定できます。Zstandard フレームは checksum を有効にします。
- 入出力は固定形式のファイル名だけを許し、既存ファイルを上書きしません。一時ファイルから atomic move で公開します。
- 展開時はサイズ上限 64 MiB、ヘッダーの展開後サイズ、SHA-256、Zstandard データ、形式 v1 を検証します。
- 9 件の追加テスト（合計 455 件）で検証しました。サーバー不要コアのみで、記録フロー／再生へは接続していません。
- 依存選定の公式エビデンスは [Zstandard 依存選定](research/ZSTD_DEPENDENCY.md) を参照してください。

## 記録の SQLite インデックス（Phase 8 第十段）

`com.woxloi.serverreplay.recording.index` に、未圧縮の形式 v1 `.srr` から
固定名 `recordings.db` の SQLite インデックスを作り直すコアと、イベント本文を検索するコアを追加しました。

- サーバー未指定は `<recordsDirectory>/recordings.db`、指定時は `<recordsRoot>/<serverId>/recordings.db` を対象にします。
- 再構築は 1024 ファイル、100 万イベント、100 万検索テキスト行を上限とし、一時データベースへ書き込みます。
- `PRAGMA quick_check` 後に atomic move で公開し、失敗時は一時ファイルを削除します。
- 検索は種別・ワールド・イベント項目の先頭 256 文字を対象とし、既定 20 件・最大 100 件まで返します。
- SQL はパラメータ付き `PreparedStatement` を使い、`LIKE` の `\`、`%`、`_` をエスケープします。
- スキーマバージョン不一致のインデックス、内部例外、絶対パスは結果へ含めません。
- 10 件の追加テスト（合計 465 件）で検証しました。サーバー不要コアのみで、記録フロー／`/sr` コマンド／UI へは接続していません。
- 依存選定の公式エビデンスは [SQLite 依存選定](research/SQLITE_DEPENDENCY.md) を参照してください。

## 共有ディレクトリ経由の記録受け渡し（Phase 8 第十一段）

`com.woxloi.serverreplay.recording.share` に、共有ディレクトリの記録ファイルから
固定名 `shared-recordings.txt` の一覧を書き出す `SharedRecordings.writeManifest`、
一覧を検証する `readManifest`、検証済み一覧だけを取り込む `importFromSharedDirectory` を追加しました。

- 一覧は `version` / `server` / `generated` / `count` の 4 行固定ヘッダーと、`<fileName> <size> <sha256>` のエントリで構成します。
- 一覧は 64 KiB 上限・厳密 UTF-8・固定行順で解析し、ファイル名、サイズ、SHA-256、重複を検証します。
- 上限は 1024 エントリ、1 ファイル 64 MiB、1 回の取り込みで 256 MiB です。
- 取り込みは全エントリを検証してからステージし、一つでも失敗すれば公開済みファイルと一時ファイルを best-effort で取り消します。
- 公開先は `ServerRecordingLayout` と `ReplayPaths` で解決し、既存ファイルは上書きしません。
- サーバー ID を指定した場合は `recordsRoot/<serverId>` だけを対象とし、一覧の `server` と取得元 ID を照合します。
- 10 件の追加テスト（当時合計 475 件）で検証しました。ネットワーク転送、認証、暗号化、自動同期は行いません。

## この段階で実装しないもの

- 圧縮の記録フロー／再生への接続、自動圧縮、時間単位の分割、暗号化、認証付き改ざん検証、マイグレーション。
- SQLite インデックスの自動再構築、記録フロー／`/sr` コマンド／UI への接続、圧縮済み `.srr.zst` のインデックス化。
- 分割・検証の記録フロー／再生への接続、書き出し済みファイルの再生・検索。
- 共有ストレージのネットワーク転送、認証、暗号化、自動同期、記録フロー／コマンド／UI への接続（固定一覧の作成・検証・上書きしない取り込みコアは追加済み）。
- Paper サーバー上での実動作検証。
