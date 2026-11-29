# Phase 2 初期地形設定・取得境界設計（第二段）

## 目的

第一段で追加した参加者足元の初期地形は、取得範囲が固定の 8×8 で設定側から制御できなかった。
ここでは、第一段の記録形式と既定の挙動を保ったまま、取得の有無と半径を型付き設定で控制し、
Bukkit に依存しない座標計算境界を追加する第二段を定義する。完全なワールド再構築や
地形の時間変化は扱わない。

## 基本方針

- `recording.terrain-enabled` の既定値は `true` とし、第一段の 「常に 8×8 を取得する」 挙動を維持する。
- `recording.terrain-radius` は 1 以上 4 以下とし、半径 4 が第一段と同じ 8×8（最大 64 ブロック）になる。
- 半径を 4 より大きくしないことで、`SNAPSHOT` の `terrain_count` は 0..64 のまま、
  `RecordingFormat.VERSION = 1` とフィールド契約を変更しない。
- 起点は第一段と同じく、最初のワールドにいる UUID 最小の参加者の位置。いなければスポーン地点を使う。
- 初期地形を無効にした場合、その座標一覧から導くコンテナ要約と看板行も記録しない。
- 取得対象の座標計算はサーバー不要の `TerrainPatchSettings` が担当し、Bukkit のワールドへ触れない。
- 個別のブロック取得失敗は従来どおりスキップし、スナップショット全体は失敗させない。
- 記録元ワールドへの書き込み、NMS、サーバー内部へのアクセスは行わない。

## 設定契約

| キー | 既定値 | 内容 |
|---|---|---|
| `recording.terrain-enabled` | `true` | 初期地形パッチを記録するか |
| `recording.terrain-radius` | `4` | パッチ半径。1 以上 4 以下。取得範囲は `2 * radius` 平方 |

`ConfigParser` が真偽値と整数範囲を検証し、不正なら日本語の理由で読み込みを失敗させる。
`ConfigManager.valuesFrom` が両方のキーを `FileConfiguration` から渡し、
`RecordingModule` が `TerrainPatchSettings` を組み立てて `BukkitSnapshotSource` へ渡す。
起動時には日本語の構成ログを出す。

## サーバー不要の取得座標境界

`TerrainPatchSettings.coordinates(originX, originY, originZ)` は次を満たす。

- 無効化された設定、または非有限の起点座標では空一覧を返す。
- 起点を `floor` で整数化し、床面は `floor(originY) - 1` の Y 一定とする。
- X / Z は `-radius until radius` のオフセットを順に適用し、X → Z の決定的な順序で返す。
- `TerrainBlockSnapshot.isValidCoordinate` を通らない座標は返さない。
- 半径の上限が 4 のため、返る件数は最大 64 件で、記録形式の上限を超えない。
- 不正な半径でインスタンスを作れないようにし、日本語の理由を保持する。

## Bukkit 接続

`BukkitSnapshotSource` は設定された座標だけを `World.getBlockAt` へ渡し、
公開 API から得た `Material.name` と整数座標だけを `TerrainBlockSnapshot` へ変換する。
NBT、ブロックエンティティ、照明、バイオーム、高さマップには触れない。
地形が空ならコンテナ要約と看板行の候補座標も空になるため、パッチ由来の追加データは記録されない。

再生側の契約は第一段から変更しない。`ReplayProjectedState.initialTerrain` と
`ReplayBlockPlaybackPlanner` は、半径の異なるスナップショットも同じ v1 フィールドから読み込み、
初期地形を先に置いて同じ座標のイベント変更で上書きする。

## 検証結果

- `./gradlew.bat test --rerun-tasks --tests 'com.woxloi.serverreplay.core.config.ConfigParserTest' --tests 'com.woxloi.serverreplay.core.ConfigManagerValuesTest' --tests 'com.woxloi.serverreplay.recording.snapshot.TerrainPatchSettingsTest' --console=plain --no-daemon`
  - `BUILD SUCCESSFUL`、21 tests / 0 failed
- `./gradlew.bat clean build --console=plain --no-daemon`
  - `BUILD SUCCESSFUL`、`verifyJarContents` 成功
  - XML 74 ファイル / 501 tests / 0 failures / 0 errors / 0 skipped
- `git diff --check`: exit 0

設定テストは既定値、範囲内の指定値、型不正、範囲外（0 / 5）を確認する。
座標テストは既定の 8×8、半径 1 の 2×2、不正半径、無効設定、非有限起点、座標境界と
Y 範囲外の除外を確認する。

## このスライスで扱わないこと

- 半径 5 以上の取得、全チャンク／全ワールドの再構築、地形の時間変化。
- ブロック NBT、ブロックエンティティ、照明、バイオーム、高さマップ、構造物。
- 実 Paper / Bukkit mock 上での取得、専用ワールドへの実適用、E2E、フル統合スイート、in-game コマンド。
- 一般提供、サポートティア、バージョン互換性の主張。
