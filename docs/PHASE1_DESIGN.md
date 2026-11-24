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
- 独自バイナリ形式、Zstandard 圧縮、SQLite メタデータ → 未実装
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
| `EventRecorder` | Bukkit 非依存の変換層。参加・退出・ブロック破壊・ブロック設置を不変データへ変換する |
| `RecordingListener` | Bukkit のイベントを受け取り `EventRecorder` へ渡す。`MONITOR` 優先度、ブロック操作はキャンセル済みを無視 |
| `RecordingModule` | `recording.enabled` が true のときだけセッションとリスナーを開始し、停止時に登録を解除する |

チャット本文はプライバシー保護のため、プレイヤー移動は高頻度のため対象外です。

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

## 実装状況

2026-11-23 時点で、初期スライス、記録設定、イベント取得、スナップショット取得を実装しました。
デフォルトは記録無効・バッファ容量 8192・スナップショット間隔 100 tick です。
有効な場合は参加・退出・ブロック操作に加え、5 秒ごとにワールド時刻・天候・プレイヤー姿勢を
`SNAPSHOT` イベントとしてメモリ上に記録します。

`.\gradlew.bat clean build --console=plain --no-daemon` が成功し、全 44 件のテストが `PASSED` です。

未検証: Paper サーバーへのインストール、実サーバー上のイベント発生、`BukkitSnapshotSource` の実動作、
スケジューラの実行。server-free テストではフェイクの取得元を使用しています。
未実装: ファイル形式、圧縮、ストレージ、永続化、再生、解析。記録データはまだディスクへ保存されません。
