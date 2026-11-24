# Phase 2 スナップショット索引設計

## 目的

`ReplayTimeline` から `SNAPSHOT` イベントだけを抽出し、指定した再生時刻時点の
ワールド状態をサーバーなしで求められるようにする。Bukkit / Paper には依存しない。

## 対象範囲

| コンポーネント | 担当 |
|---|---|
| `ReplaySnapshotEntry` | タイムライン開始からの経過時刻、イベント連番、復元済みスナップショットの不変な組 |
| `ReplaySnapshotIndex` | エントリ列の検証と、指定時刻以前で最新のスナップショット検索 |

## データ契約

- `SNAPSHOT` イベントは `SnapshotRecorder.TYPE_SNAPSHOT` で識別する。
- `RecordingSnapshot.fromFields(event.world, event.fields)` で復元し、必須情報が
  不足した場合や値が不正な場合は連番を含む日本語の `IllegalArgumentException` を投げる。
- 経過時刻は `ReplayTimeline.relativeNanos(event)` で求める。
- エントリは経過時刻、同刻なら連番の昇順で保持する。同じ経過時刻のエントリが
  複数あれば、連番が後のものを最新として扱う。
- `snapshotAt(elapsedNanos)` は指定時刻以前で最後のエントリを返す。該当がなければ null。
- 外部から渡されたエントリ列は defensive copy し、順序と値を検証してから保持する。

## このスライスで扱わないこと

- スナップショット間の插值、イベントの再適用、ワールドやエンティティの再構築。
- 再生セッション、Bukkit スケジューラ、コマンド、設定、UI。
- スナップショットの圧縮、暗号化、マイグレーション。

## 検証方針

writer → reader → timeline → snapshot index を一時ストリームで往復させ、
サーバーなしの単体テストで次を確認する。

- `SNAPSHOT` 以外のイベントが無視されること。
- 指定時刻の直前スナップショット、先頭前、末尾後、同刻の後勝ち。
- 空タイムライン、必須情報不足、不正値、エントリ列の順序不正。
- 外部リストを変更しても索引が変わらないこと。

検証が完了するまで、プレイヤー向けの再生機能が利用可能とは記載しない。

## 検証結果（PR #13）

PR #13 はマージコミット `d0b68c` で `main` へ統合されました。ASCII junction `C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii` から次のコマンドを実行しています。

| コマンド | 結果 |
|---|---|
| `.\gradlew.bat test --console=plain --no-daemon` | `BUILD SUCCESSFUL in 26s`。94 件すべて PASSED。 |
| `.\gradlew.bat clean build --rerun-tasks --console=plain --no-daemon` | `BUILD SUCCESSFUL in 44s`。24 スイート / 94 テスト / failures 0 / errors 0 / skipped 0。 |
| `git diff --check` | 異常なし。 |

PR の必須チェックは `build` が 57 秒、`test` が 54 秒で pass しました。マージ後の `main` では Build run `45365066537`（1m20s）と Test run `45365066368`（1m5s）が success です。

この検証はサーバーなしのデータ処理に限定されます。Paper サーバー、Bukkit モック、ブラウザ、E2E、full integration suite、`/replay` コマンドは未実行です。
