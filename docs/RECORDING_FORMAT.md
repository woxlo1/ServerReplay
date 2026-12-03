# 記録形式

## 現在実装されている形式（v1・未圧縮）

Phase 1 のストレージスライスで、独自バイナリ形式 v1 の読み書きを実装しました。
ファイル拡張子は `.srr` です。`RecordingFileWriter` がヘッダー・レコード・フッターを書き出し、
`RecordingFileReader` がこれらを検証して読み戻します。

| 領域 | 内容 |
|---|---|
| ヘッダー | magic `SRREC`（5 バイト）、version（int）、sessionId（長さ + UTF-8）、createdAtNanos（long） |
| レコード | sequence（long）、timestampNanos（long）、type（長さ + UTF-8）、world（長さ + UTF-8、`-1` は null）、fieldCount（int）、fields（key/value の長さ + UTF-8） |
| フッター | recordCount（long）、checksum（CRC32。フッター自身を除く全バイト） |

文字列は「長さ（int）+ UTF-8 バイト列」で表現します。
`world` の長さが `-1` の場合は null を表します。
`fields` は書き込んだ順序で読み戻します。

チェックサムは偶然の破損を検出するためのものであり、改ざん耐性は持ちません。
読み込み時は識別子、バージョン、チェックサム、レコード数、文字列長を検証し、
不正な場合は `RecordingFormatException` を投げます。読み込みサイズの上限は 64 MiB です。

このスライスでは、ライターとリーダーおよびその単体テストのみを追加しました。
その後のスライスで、バッファからディスクへの書き出しを追加しています。
詳細は [ストレージ統合](STORAGE_INTEGRATION.md) を参照してください。

### `SNAPSHOT` のエンティティ拡張（v1 互換）

`RecordingFormat.VERSION` は `1` のまま、`SNAPSHOT` イベントの `fields` に
次のキーを追加できるようにしました。

| キー | 内容 |
|---|---|
| `entity_count` | エンティティ数（0..128） |
| `entities[i].uuid` | エンティティ UUID の文字列表現 |
| `entities[i].type` | `EntityType.name` と一致する大文字の種別名 |
| `entities[i].x` / `y` / `z` | 有限の座標 |
| `entities[i].yaw` / `pitch` | 有限の視点（pitch は -90..90） |

エンティティが 0 体のスナップショットでは `entity_count` も含めこれらのキーを
書き出しません。`RecordingSnapshot.fromFields` はキーが無い旧 v1 レコードを
`entities = emptyList()` として読み込みます。件数、重複 UUID、種別、数値が不正な
場合は `IllegalArgumentException` で拒否します。NBT と AI は記録しません。
連続的な移動は `ENTITY_MOVE` として別途追加しました。
詳細は [エンティティ姿勢再生設計](PHASE2_ENTITY_PLAYBACK_DESIGN.md) を参照してください。

### `SNAPSHOT` の初期地形拡張（v1 互換）

`RecordingFormat.VERSION` は `1` のまま、`SNAPSHOT` イベントの `fields` に
参加者足元の局所パッチ（既定 8×8、最大 64 ブロック）を追加できるようにしました。
取得範囲は `recording.terrain-enabled`（既定 true）と `recording.terrain-radius`（既定 4、1〜4）で設定します。

| キー | 内容 |
|---|---|
| `terrain_count` | 地形ブロック数（0..64） |
| `terrain[i].x` / `y` / `z` | 整数座標（x / z は ±30,000,000、y は -64..319） |
| `terrain[i].type` | `Material.name` と一致する大文字のブロック種別名 |

地形が 0 ブロックのスナップショットでは `terrain_count` も含めこれらのキーを
書き出しません。`RecordingSnapshot.fromFields` はキーが無い旧 v1 レコードを
`terrain = emptyList()` として読み込みます。件数、重複座標、種別、座標、数値が不正な
場合は `IllegalArgumentException` で拒否します。NBT、ブロックエンティティ、照明、
バイオーム、全チャンクの地形は記録しません。詳細は
[初期地形再生設計](PHASE2_INITIAL_TERRAIN_DESIGN.md) と
[初期地形設定・取得境界設計](PHASE2_INITIAL_TERRAIN_CONFIG_DESIGN.md) を参照してください。

### `PLAYER_CHAT` イベント（v1 互換・opt-in）

`recording.chat-enabled: true` のときだけ、次のイベントを記録する。
`RecordingFormat.VERSION` は `1` のままである。

| 項目 | 内容 |
|---|---|
| `type` | `PLAYER_CHAT` |
| `world` | 発言時のワールド名 |
| `fields.player` | 発言者名（1..64 文字、制御文字なし） |
| `fields.message` | 本文（1..256 文字、制御文字なし） |

旧レコードに `PLAYER_CHAT` が無くても読み込みは変わらない。再生側は対象ワールドの
チャットだけを 1 フレーム最大 32 件まで表示し、欠落・余分なフィールド、空文字、
制御文字、上限超過は拒否する。詳細は
[チャット記録・再生設計](PHASE2_CHAT_PLAYBACK_DESIGN.md) を参照してください。

### `PLAYER_MOVE` イベント（v1 互換）

`EventRecorder.playerMove` が 1 時点のプレイヤー姿勢を平坦なフィールドとして記録する。
`RecordingFormat.VERSION` は `1` のままである。`RecordingListener` が opt-in の
`PlayerMoveEvent` を間引きして値へ変換してから渡し、Bukkit オブジェクトはコアへ渡さない。
`recording.movement-enabled`（既定 false）と `recording.movement-interval-ticks`
（既定 5、1〜20）で有効性と間隔を設定する。

| 項目 | 内容 |
|---|---|
| `type` | `PLAYER_MOVE` |
| `world` | 移動時のワールド名。null 可 |
| `fields.player` | プレイヤー名（1..64 文字、制御文字なし） |
| `fields.uuid` | `UUID.toString()` と一致する小文字の正規 UUID |
| `fields.x` / `y` / `z` | 有限の座標。x / z は ±30,000,000、y は -64..319 |
| `fields.yaw` | 有限値を -180.0 以上 180.0 未満へ正規化した値 |
| `fields.pitch` | 有限値。-90..90 |

記録境界で UUID、有限値、座標と回転の範囲を検証し、不正値はセッションへ渡さない。
旧レコードに `PLAYER_MOVE` が無くても読み込みは変わらない。再生側は不正サンプルだけを
索引から除外し、直前と直後のサンプルで座標・pitch を線形補間し、yaw を最短角補間する。
詳細は [プレイヤー連続移動設計](PHASE2_PLAYER_MOVEMENT_DESIGN.md) を参照してください。

### `ENTITY_MOVE` イベント（v1 互換・opt-in）

`EventRecorder.entityMove` が 1 時点のエンティティ姿勢を平坦なフィールドとして記録する。
`RecordingFormat.VERSION` は `1` のままである。`RecordingListener` が opt-in の
Paper `EntityMoveEvent` を間引きして値へ変換してから渡し、Bukkit オブジェクトはコアへ渡さない。
`LivingEntity` のみが対象で、プレイヤーは `PlayerMoveEvent` 側で記録するため重複しない。
`recording.entity-movement-enabled`（既定 false）と
`recording.entity-movement-interval-ticks`（既定 10、1〜20）で有効性と間隔を設定する。

| 項目 | 内容 |
|---|---|
| `type` | `ENTITY_MOVE` |
| `world` | 移動時のワールド名。null 可 |
| `fields.uuid` | `UUID.toString()` と一致する小文字の正規 UUID |
| `fields.type` | `EntityType.name` と一致する大文字英数字・アンダースコア（最大 64 文字） |
| `fields.x` / `y` / `z` | 有限の座標。x / z は ±30,000,000、y は -64..319 |
| `fields.yaw` | 有限値を -180.0 以上 180.0 未満へ正規化した値 |
| `fields.pitch` | 有限値。-90..90 |

記録境界で UUID、種別、有限値、座標と回転の範囲を検証し、不正値はセッションへ渡さない。
旧レコードに `ENTITY_MOVE` が無くても読み込みは変わらない。再生側は不正サンプルだけを
索引から除外し、直前と直後のサンプルで座標・pitch を線形補間し、yaw を最短角補間する。
生成・削除イベントを扱わないため、スナップショットに存在しない UUID は追加しない。
詳細は [エンティティ姿勢再生設計](PHASE2_ENTITY_PLAYBACK_DESIGN.md) を参照してください。

### `SNAPSHOT` のコンテナ要約（v1 互換）

初期地形パッチ内のコンテナだけを、NBT ではなく公開 API のスロット番号、
`Material.name`、個数として記録する。最大 8 コンテナ、1 コンテナ最大 54 スロット、
スナップショット全体で最大 128 アイテム。

| キー | 値 |
|---|---|
| `container_count` | コンテナ数（0..8） |
| `containers[i].x` / `y` / `z` | 整数座標 |
| `containers[i].type` | 大文字のブロック種別名 |
| `containers[i].item_count` | アイテム数（0..54） |
| `containers[i].items[j].slot` | 0..53、重複不可 |
| `containers[i].items[j].material` | 大文字のアイテム種別名 |
| `containers[i].items[j].amount` | 1..64 |
| `containers[i].items[j].meta.name` | 任意。表示名（最大 128 文字、制御文字不可） |
| `containers[i].items[j].meta.lore_count` | 任意。0..32 |
| `containers[i].items[j].meta.lore[k]` | 任意。Lore 1 行（0..128 文字、制御文字不可） |
| `containers[i].items[j].meta.custom_model_data` | 任意。signed 32-bit int |
| `containers[i].items[j].meta.damage` | 任意。0..32767 |
| `containers[i].items[j].meta.repair_cost` | 任意。0..65535 |
| `containers[i].items[j].meta.unbreakable` | 任意。`true` / `false` |
| `containers[i].items[j].meta.item_flag_count` | 任意。0..16 |
| `containers[i].items[j].meta.item_flags[k]` | 任意。大文字 ItemFlag 名、重複不可、名前昇順 |
| `containers[i].items[j].meta.enchant_count` | 任意。0..16 |
| `containers[i].items[j].meta.enchants[k].key` | 任意。`namespace:key`（小文字英数字/`._-/`） |
| `containers[i].items[j].meta.enchants[k].level` | 任意。1..255 |
| `containers[i].items[j].meta.stored_enchant_count` | 任意。0..16 |
| `containers[i].items[j].meta.stored_enchants[k].key` | 任意。`namespace:key`（小文字英数字/`._-/`） |
| `containers[i].items[j].meta.stored_enchants[k].level` | 任意。1..255 |
| `containers[i].items[j].meta.hide_tooltip` | 任意。`true` / `false` |
| `containers[i].items[j].meta.enchantment_glint_override` | 任意。`true` / `false`（未設定はキー省略） |
| `containers[i].items[j].meta.fire_resistant` | 任意。`true` / `false` |
| `containers[i].items[j].meta.max_stack_size` | 任意。1..99 |
| `containers[i].items[j].meta.rarity` | 任意。大文字 enum 名（`A-Z0-9_`、1..32 文字） |
| `containers[i].items[j].meta.tooltip_style` | 任意。`namespace:key`（小文字英数字/`._-/`、1..128 文字） |
| `containers[i].items[j].meta.item_model` | 任意。`namespace:key`（小文字英数字/`._-/`、1..128 文字） |
| `containers[i].items[j].meta.max_damage` | 任意。1..32767 |
| `containers[i].items[j].meta.glider` | 任意。`true` / `false` |
| `containers[i].items[j].meta.enchantable` | 任意。1..32767 |

旧レコードにこれらのキーが無い場合は `containers = emptyList()` として読み込む。
アイテムの meta キーが無い場合はメタデータなしとして読み込む。未知の `meta.*` キー、
欠落・余分な count/配列キー、不正値は拒否する。
再生側は同じ座標にブロック変更イベントがあるコンテナを適用から外し、
種別・スロット・個数・総数を検証してから専用ワールドへ適用する。
詳細は[コンテナ記録・再生設計](PHASE2_CONTAINER_PLAYBACK_DESIGN.md)を参照してください。

### `CONTAINER_CHANGE` イベント（v1 互換）

コンテナのクリック、ドラッグ、閉じる操作の後に、確定した内容を全スロットで記録する。
`RecordingFormat.VERSION` は `1` のままである。

| 項目 | 内容 |
|---|---|
| `type` | `CONTAINER_CHANGE` |
| `world` | 操作時のワールド名 |
| `fields.player` | 操作者名（1..64 文字、制御文字なし） |
| `fields.block_type` | 大文字のブロック種別名 |
| `fields.x` / `y` / `z` | 整数座標 |
| `fields.item_count` | アイテム数（0..54） |
| `fields.items[i].slot` | 0..53、1 イベント内で重複不可 |
| `fields.items[i].material` | 大文字のアイテム種別名 |
| `fields.items[i].amount` | 1..64 |
| `fields.items[i].meta.*` | 任意。SNAPSHOT コンテナアイテムと同じ meta キー（`meta.name`, `meta.lore_count`, `meta.lore[k]`, `meta.custom_model_data`, `meta.damage`, `meta.repair_cost`, `meta.unbreakable`, `meta.item_flag_count`, `meta.item_flags[k]`, `meta.enchant_count`, `meta.enchants[k].key`, `meta.enchants[k].level`, `meta.stored_enchant_count`, `meta.stored_enchants[k].key`, `meta.stored_enchants[k].level`, `meta.hide_tooltip`, `meta.enchantment_glint_override`, `meta.fire_resistant`, `meta.max_stack_size`, `meta.rarity`, `meta.tooltip_style`, `meta.item_model`, `meta.max_damage`, `meta.glider`, `meta.enchantable`） |

旧レコードに `CONTAINER_CHANGE` が無くても読み込みは変わらない。アイテム meta キーが無い場合はメタデータなしとして読み込む。未知の `meta.*` キーや不正値は拒否する。再生側は座標ごとの
最新内容だけを保持し、同じ座標のブロック変更がある場合は適用から外す。1 フレームあたりの
上限は 8 座標・128 アイテムで、欠落・余分なフィールドや不正値は拒否する。
詳細は[コンテナ操作イベント設計](PHASE2_CONTAINER_EVENT_DESIGN.md)を参照してください。

### `SNAPSHOT` の看板テキスト（v1 互換）

初期地形パッチの x/z のうち、床面の上（`y + 1`）にある看板だけを、
NBT ではなく公開 API の `Sign.getLine` から得られる 4 行として記録する。
最大 8 看板、1 看板最大 4 行、1 行最大 128 文字、全体で最大 32 行。

| キー | 値 |
|---|---|
| `sign_count` | 看板数（0..8） |
| `signs[i].x` / `y` / `z` | 整数座標。地形と同じ範囲 |
| `signs[i].type` | 大文字のブロック種別名 |
| `signs[i].line_count` | 行数（0..4） |
| `signs[i].lines[j]` | 最大 128 文字、制御文字不可、空行可 |

旧レコードにこれらのキーが無い場合は `signs = emptyList()` として読み込む。
再生側は同じ座標にブロック変更イベントがある看板を適用から外し、
座標・種別・行を検証してから専用ワールドへ適用する。
詳細は[看板テキスト記録・再生設計](PHASE2_SIGN_PLAYBACK_DESIGN.md)を参照してください。

### 記録ファイルの SHA-256 マニフェスト（サーバー不要コア）

`com.woxloi.serverreplay.recording.integrity` に、記録ファイルの完全一致検証だけを行う
`RecordingIntegrity.write` / `RecordingIntegrity.verify` を追加しました。
マニフェストは記録ファイルと同じディレクトリへ `<fileName>.sha256` として保存します。

| 行 | 内容 |
|---|---|
| 1 | `version=1` |
| 2 | `file=<fileName>` |
| 3 | `size=<decimal>` |
| 4 | `sha256=<64 桁の小文字 16 進>` |

- 末尾改行を含む 4 行固定です。4096 バイトを超えるマニフェスト、厳密 UTF-8 で復号できないバイト、
  固定形式以外のファイル名、正数以外のサイズ、不正なダイジェストは拒否します。
- ダイジェストとサイズは `DigestInputStream` でストリーミング計算し、
  マニフェストは一時ファイルから atomic move で公開します。
- `ReplayPaths` で固定形式のファイル名だけを記録ディレクトリ配下へ解決し、
  検証時は実パスが記録ディレクトリ配下にあることも確認します。
- 結果は内部例外の本文を保持せず、`ManifestWriteResult` と `IntegrityVerification` の
  理由コード（`Verified` / `RecordingMissing` / `ManifestMissing` / `InvalidManifest` /
  `FileNameMismatch` / `SizeMismatch` / `DigestMismatch` / `IoError` など）で返します。
- これは**認証付き改ざん検証ではありません**。保存時の破損や部分的な書き換えの検出が目的で、
  署名や共有秘密による真正性確認は行いません。
- 記録フロー、コマンド、設定、UI への接続は未実装です。呼び出し側が明示的に
  `write` / `verify` を呼ぶ必要があります。

### 記録のチャンク分割・検証・再結合（サーバー不要コア）

`com.woxloi.serverreplay.recording.chunk` に、形式 v1 の記録をイベント数で分割する
`RecordingChunker.split`、一覧と実ファイルを照合する `RecordingChunker.verify`、
検証済みチャンクを形式 v1 の 1 ファイルへ戻す `RecordingChunker.join` を追加しました。

- 既定の上限は 1 チャンク 4096 イベント、呼び出し側で 1..16,384 を指定できます。1 セッション最大 256 チャンク、1 ファイル最大 64 MiB です。
- 各チャンクは元ファイル名から `<base>.chunk-0001.srr` のような固定形式で導出し、元セッション ID と作成時刻を持つ形式 v1 として書き出します。元ファイルは変更しません。
- 一覧は `<base>.chunks.txt` に `version` / `source` / `session` / `created` / `events` / `chunks` と、各チャンクの連番・ファイル名・連番範囲・件数・サイズ・SHA-256 を固定順で記録します。
- 一覧は 32 KiB 上限・厳密 UTF-8・固定行順で解析し、ファイル名、連番、サイズ、ダイジェストを検証します。内部例外や絶対パスは理由コードへ含めません。
- 一時ファイルから atomic move で公開し、失敗時は書き出したチャンクを削除します。
- `RecordingChunker.join(directory, manifestFileName, targetFileName)` は `verify` を通過した一覧だけを入力にします。出力名を省略すると一覧の `source` を使い、固定形式でない名前、入力チャンクと同じ名前、既存ファイルは拒否します。
- 各チャンクを形式 v1 として読み直し、セッション ID、作成時刻、イベント数、連番範囲、チャンク内の単調増加とチャンク間の順序を照合します。形式エラーやメタデータ不一致はファイル名だけを含む理由コードで返します。
- 再結合は 100 万イベントと 64 MiB を上限とし、一時ファイルから既存ファイルを置き換えない atomic move で公開します。失敗時は一時ファイルを削除し、内部例外や絶対パスを保持しません。

### 記録ファイルの Zstandard 圧縮コンテナ（サーバー不要コア）

`com.woxloi.serverreplay.recording.compression` に、形式 v1 の `.srr` を
`.srr.zst` へ圧縮する `RecordingCompressor.compress` と、検証付きで戻す
`RecordingCompressor.decompress` を追加しました。

| 領域 | 内容 |
|---|---|
| 識別子 | `SRZSTD01`（8 バイト、US-ASCII） |
| バージョン | `1`（int） |
| 展開後サイズ | long（1..64 MiB） |
| SHA-256 | 展開後ファイル全体の 32 バイトダイジェスト |
| データ | Zstandard フレーム（checksum 有効、圧縮レベル既定 3、1..19 指定可） |

- ヘッダーは 52 バイト固定です。圧縮時に展開後サイズとダイジェストを書き込みます。
- 展開時はヘッダー、展開後サイズ、SHA-256、Zstandard データ、展開結果が形式 v1 の記録ファイルであることを検証します。
- 入出力は `<base>.srr` / `<base>.srr.zst` の固定形式だけを許し、シンボリックリンクとディレクトリ外の解決を拒否します。
- 既存ファイルは上書きせず、一時ファイルから atomic move で公開します。失敗時は一時ファイルを削除します。
- 結果は内部例外や絶対パスを保持せず、理由コードとファイル名だけを返します。
- 依存は `com.github.luben:zstd-jni:1.6.0-1` です。選定根拠と未検証範囲は
  [Zstandard 依存選定](research/ZSTD_DEPENDENCY.md) を参照してください。

### SQLite 記録インデックス（サーバー不要コア）

`com.woxloi.serverreplay.recording.index` に、保存済みの形式 v1 `.srr` から
固定名 `recordings.db` の SQLite インデックスを作り直す `RecordingIndex.rebuild` と、
イベント本文を上限付きで検索する `RecordingIndex.search` を追加しました。

| 項目 | 内容 |
|---|---|
| 対象ファイル | 未圧縮の形式 v1 `.srr` だけ。固定形式のファイル名と実パスを検証し、シンボリックリンクを拒否 |
| インデックス | サーバー未指定は `<recordsDirectory>/recordings.db`、指定時は `<recordsRoot>/<serverId>/recordings.db` |
| 再構築 | 一時データベースへ記録メタデータと検索テキストを書き、`PRAGMA quick_check` 後に atomic move で公開 |
| 検索 | 種別・ワールド・イベント項目の先頭 256 文字を対象に、大文字小文字を区別しない部分一致 |
| 結果順 | `file_name`、`sequence`、`row_id` の昇順。既定 20 件、最大 100 件、上限超過時は切り詰めを明示 |
| 上限 | 1 再構築あたり 1024 ファイル、100 万イベント、100 万検索テキスト行。検索語は 128 文字まで |

- SQL はパラメータ付き `PreparedStatement` を使い、`LIKE` の `\`、`%`、`_` をエスケープします。
- 検索は読み取り専用（`PRAGMA query_only = ON`）で開き、スキーマバージョンが不一致なら拒否します。
- 結果は内部例外や絶対パスを保持せず、理由コードとファイル名だけを返します。
- 依存は `org.xerial:sqlite-jdbc:3.54.1.0` です。公式確認内容と未検証範囲は
  [SQLite 依存選定](research/SQLITE_DEPENDENCY.md) を参照してください。

### 共有ディレクトリ経由の記録受け渡し（サーバー不要コア）

`com.woxloi.serverreplay.recording.share` に、共有ディレクトリ内の記録ファイルから
固定名 `shared-recordings.txt` の一覧を書き出す `SharedRecordings.writeManifest`、
一覧を読み戻して検証する `readManifest`、検証済み一覧のファイルだけを取り込む
`importFromSharedDirectory` を追加しました。

| 項目 | 内容 |
|---|---|
| 一覧ファイル名 | `shared-recordings.txt`（固定名） |
| ヘッダー | `version=1` / `server=<serverId>` / `generated=<nanos>` / `count=<entries>` の 4 行 |
| エントリ | `<fileName> <sizeBytes> <sha256>` を `count` 行。ファイル名昇順 |
| エンコーディング | 厳密 UTF-8、末尾改行必須 |
| 上限 | 一覧 64 KiB、1024 エントリ、1 ファイル 64 MiB、合計 256 MiB |
| 公開先 | `ServerRecordingLayout` / `ReplayPaths` で解決したサーバー別記録ディレクトリ |

- 一覧はファイル名、サイズ、SHA-256、重複を検証し、不正な形式や上限超過は理由コードだけで拒否します。
- サーバー ID を指定した場合は `<recordsRoot>/<serverId>` を対象とし、一覧の `server` と取得元 ID が一致しない場合は拒否します。
- 取り込みは全エントリを検証してから一時ファイルへステージし、全件が成功した場合だけ上書きしない atomic move で公開します。
- 途中で失敗した場合は、公開済みファイルと一時ファイルを best-effort で削除します。
- 結果は内部例外や絶対パスを保持しません。
- ネットワーク転送、認証、暗号化、自動同期は含みません。

### このスライスで実装しないもの

- 圧縮の記録フロー／再生への接続、自動圧縮、`/sr` コマンド、UI（コアのみ実装済み）
- SQLite インデックスの自動再構築、記録フロー／`/sr` コマンド／UI への接続
- 圧縮済み `.srr.zst` のインデックス化（現状は未圧縮の形式 v1 `.srr` のみを読む）
- 時間単位の分割、分割後の再生への接続
- 暗号化と認証付き改ざん検証（簡易 SHA-256 マニフェストと固定一覧の検証は追加済み）
- マニフェストの自動生成・自動検証の記録フローへの接続
- 共有ディレクトリ受け渡しのネットワーク転送、認証、暗号化、自動同期、記録フロー／コマンド／UI への接続
- 旧形式からのマイグレーション

## 設計目標（未実装部分を含む計画）

記録データは、サーバーのバージョンやプラグインの実装詳細に依存しない、独自のバージョン付きバイナリ形式で保存します。
拡張性、整合性検証、効率的な検索、将来のマイグレーションを考慮します。

| 要素 | 計画 | 現状 |
|---|---|---|
| コンテナ | 独自バイナリ形式、マジックナンバーとフォーマットバージョンを先頭に保持 | v1 実装 |
| 圧縮 | Zstandard（RFC 8878）。圧縮は非同期で実行 | 検証付きコンテナコア実装済み（レベル 1..19、既定 3）。記録フロー／非同期実行は未実装 |
| メタデータ | SQLite。検索可能なインデックスと記録の索引を保持 | コア実装済み（固定名 `recordings.db`、未圧縮 v1 `.srr` のみ。自動再構築・記録フロー／コマンド／UI 接続は未実装） |
| 保存単位 | チャンク単位。時間またはイベント数で分割 | イベント数分割と検証済みチャンクの再結合、Zstandard コンテナコアを追加（記録フロー接続は未実装） |
| 完全性 | レコードごとのチェックサムと、ファイル全体の整合性検証 | ファイル全体の CRC32 と、別ファイルの SHA-256 マニフェストによる完全一致検証（認証なし・記録フロー未接続） |
| 共有受け渡し | 共有ディレクトリ経由で記録と検証情報を渡す | 固定一覧 `shared-recordings.txt` の作成・検証・上書きしない取り込みコア（ネットワーク／認証／暗号化／自動同期なし） |
| マイグレーション | フォーマットバージョンを明示し、旧形式を読み込める変換段階を用意 | バージョン明示のみ |
| データ分離 | 生イベント、スナップショット、メタデータを分離 | 生イベントとスナップショットは同一ストリーム |

## 記録対象（計画）

プレイヤー移動・回転は `PLAYER_MOVE` の 1 時点サンプル、時刻補間、opt-in の `PlayerMoveEvent` 間引き接続まで実装済み（実サーバー発火とアニメーションは未検証／未実装）、エンティティの移動・AI 状態・生成・削除、
ブロックの設置・破壊・状態変化、インベントリ、戦闘、発射物、乗り物、チャット、音、パーティクル、
ワールド時刻、天候、経験値など。

## 安全性（計画）

- メインスレッドでファイル I/O や圧縮を行わない。
- サーバー停止時にバッファを安全にフラッシュする。
- 破損した記録ファイルがサーバーを停止させないようにする。
- 不完全な記録を完全な記録として扱わない。
- ドロップしたイベントの件数と理由を記録する。
- バッファとキューに上限を設け、満杯時の挙動を明示する。
- Bukkit のライブオブジェクトを非同期スレッドから参照しない。

## Phase 1 で実装する範囲

記録エンジン、イベント取得、スナップショット、バッファ、ストレージエンジン、バイナリ形式、圧縮、記録管理を Phase 1 で実装します。
実装時にこのドキュメントを実際の仕様へ更新します。
