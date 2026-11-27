# Phase 1 設計: Recording Foundation

## 目的

Phase 1 では、サーバー内で発生した出来事を安全に記録するための基盤を構築します。
最初の実装スライスでは、Bukkit / Paper に依存しないメモリ上のデータモデルとバッファを先に確立します。

## 今回のスライスで実装するもの

| コンポーネント | 責務 |
|---|---|
| `RecordingEvent` | 記録対象 1 件を表す不変データ。連番、時刻、種別、ワールド、追加情報を持つ |
| `RecordingBuffer` | 上限付き FIFO バッファ。容量超過時にイベントを破棄し、件数を記録する |
| `RecordingSession` | 連番と時刻を付与してバッファへ渡す。開始・停止状態を持つ |
| `RecordingManager` | セッションの生成・取得・停止を管理する |

## データモデル

`RecordingEvent` はライブな Bukkit オブジェクトを保持しません。
位置、エンティティ、アイテムなどは、イベント取得時に文字列または数値へ変換して格納します。

```text
RecordingEvent
  sequence      : Long    // セッション内で単調増加する連番
  timestampNanos: Long    // 記録時刻（単調時計）
  type          : String  // 例: PLAYER_MOVE, BLOCK_BREAK
  world         : String? // ワールド名。該当しない場合は null
  fields        : Map<String, String> // 追加情報
```

連番は、ドロップによる欠損を検出できるようにするため、バッファへ格納できなかった場合も消費します。

## バッファ方針

- 容量は `1` 以上。上限を超えた `offer` は `false` を返し、破棄件数を加算する。
- `drain(max)` は FIFO 順に最大 `max` 件を取り出す。
- 追加と取り出しはロックで守り、main スレッドからの記録と別スレッドからの取り出しを安全にする。
- 破棄件数を明示的に公開し、不完全な記録を完全な記録として扱わない。

## スレッドモデル

```text
main スレッド: イベント取得 → 不変データへ変換 → RecordingSession.record
非同期側     : RecordingBuffer.drain → （将来）圧縮 → （将来）ストレージ保存
```

Bukkit API の参照は main スレッドで行い、非同期側へは不変データだけを渡します。

## 初期スライスで実装しなかったもの

- Bukkit のイベントリスナーと実際のイベント取得 → 後続スライスで実装済み
- `config.yml` の記録設定とプラグインへの配線 → 後続スライスで実装済み
- 独自バイナリ形式 v1 の読み書き → 後続スライスで実装済み（ディスク書き出しの配線は未実装）
- Zstandard 圧縮 → 後続スライスでコンテナコア実装済み（記録フロー接続は未実装）、SQLite メタデータ → 後続スライスで再構築・検索コア追加済み（自動再構築・接続は未実装）
- 再生・デバッグ・解析機能 → 未実装

実装していない機能を「利用可能」と記載しません。

## 検証方針

- バッファの容量、FIFO 順序、破棄件数、drain 上限
- セッションの連番、注入した時計、開始・停止状態、容量超過時の挙動
- マネージャーのセッション管理と重複 ID 拒否
- すべてサーバーなしで実行できる単体テスト

## イベント取得スライス

初期スライスの後、次のコンポーネントを追加しました。

| コンポーネント | 責務 |
|---|---|
| `EventRecorder` | Bukkit 非依存の変換層。参加・退出・ブロック破壊・ブロック設置と opt-in のチャット本文を不変データへ変換する |
| `RecordingListener` | Bukkit のイベントを受け取り `EventRecorder` へ渡す。`MONITOR` 優先度、ブロック操作とチャットはキャンセル済みを無視 |
| `RecordingModule` | `recording.enabled` が true のときだけセッションとリスナーを開始し、停止時に登録を解除する |

チャット本文は `recording.chat-enabled: true` のときだけ記録します。既定は無効です。
非同期チャットイベントからは不変な文字列だけを取り出し、main スレッドで記録します。
プレイヤー移動は高頻度のため対象外です。

## スナップショットスライス（実装済み）

定期的にワールドの状態とプレイヤーの姿勢を取得し、記録セッションへ渡す。
Bukkit のライブオブジェクトは取得側で変換し、バッファや将来の保存処理へは渡さない。

```text
RecordingSnapshot
  timestampNanos : Long
  world          : String
  timeTicks      : Long
  raining        : Boolean
  thundering     : Boolean
  players        : List<PlayerSnapshot>

PlayerSnapshot
  uuid, name     : String
  x, y, z        : Double
  yaw, pitch     : Float
```

`RecordingEvent` へは `SNAPSHOT` 種別として変換する。プレイヤーごとの値は
`players[0].uuid` のように平坦化し、件数は `player_count` として保持する。
これにより既存のバッファと連番をそのまま利用できる。

取得間隔は `recording.snapshot-interval-ticks` で指定し、既定は 100 tick（5 秒）。
取得自体は main スレッドのスケジューラで行い、非同期側へは不変データだけを渡す。

## ストレージ基盤スライス（実装済み）

独自バイナリ形式 v1 の読み書きを追加しました。詳細は [記録形式](RECORDING_FORMAT.md) を参照してください。

| コンポーネント | 責務 |
|---|---|
| `RecordingFormat` | magic `SRREC`、version `1`、拡張子 `.srr` の固定値 |
| `FormatCodec` | 長さ付き UTF-8 文字列と null 許容文字列の読み書き |
| `RecordingFileWriter` | ヘッダー・レコード・フッターを順次書き出し、CRC32 を計算する |
| `RecordingFileReader` | 識別子・バージョン・チェックサム・レコード数を検証して読み戻す |
| `RecordingFormatException` | 形式不正・破損・未対応バージョンを表す日本語の例外 |

`FormatCodec` は内部実装です。ライターとリーダーはサーバーなしでテストできます。

その後のスライスで、バッファから `.srr` への書き出しを追加しました。
有効な場合は 10 秒ごとに非同期でフラッシュし、停止時に残りを書き出してファイルを完成させます。
詳細は [ストレージ統合](STORAGE_INTEGRATION.md) を参照してください。

## 実装状況

2026-11-24 時点で、初期スライス、記録設定、イベント取得、スナップショット取得、
バイナリ形式 v1 の読み書き基盤、バッファからファイルへの書き出しを実装しました。
デフォルトは記録無効・バッファ容量 8192・スナップショット間隔 100 tick・ファイル保存無効です。
有効な場合は参加・退出・ブロック操作に加え、5 秒ごとにワールド時刻・天候・プレイヤー姿勢を
`SNAPSHOT` イベントとして記録します。ファイル保存を有効にすると、それらを
`plugins/ServerReplay/records/server.srr` へ書き出します。

`.\gradlew.bat clean build --console=plain --no-daemon` が成功し、全 64 件のテストが `PASSED` です。
成果物は `build/libs/ServerReplay-0.1.0-SNAPSHOT.jar`（1,845,904 バイト、Kotlin runtime 同梱）です。

Paper 1.21.8 build 60 でのスモークを実行し、プラグインの有効化、`server.srr` への保存、
`RecordingFileReader` による読み戻し、正常停止を確認しました。
別のスモークではコンソールコマンド（`help` / `status` / `reload` / 不正サブコマンド）と、
約 39 秒間の稼働中に蓄積した 18 件の `SNAPSHOT` イベントも確認しました。
さらに一時ボットによるスモークで、`PLAYER_JOIN` / `BLOCK_BREAK` / `PLAYER_QUIT` が
実サーバー上で記録され、土ブロックの `block_type=DIRT` と座標 `7, 73, 2` まで
読み戻せることを確認しました。
別のスモークでは、非 op プレイヤーに `help` / `status` / `reload` を実行させ、
`help` のみ許可され、`status` と `reload` が権限エラーで拒否されることを確認しました。
詳細は [Paper スモーク検証](PAPER_SMOKE.md) を参照してください。

未検証: 他のサーバーバージョン・実装。
server-free テストではフェイクの取得元と一時ディレクトリを使用しています。
未実装: 圧縮の記録フロー接続、SQLite インデックスの自動再構築・接続、再生、解析。チャンク分割、簡易改ざん検証、SQLite の再構築・検索コアは後続スライスで追加済み。
