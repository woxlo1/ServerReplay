# Phase 2 ブロック再生 Paper スモークエビデンス

## 目的

Phase 2 のブロック再生第一段について、サーバー不要テストではなく実際の Paper サーバー上で
記録済みのブロック配置 / 破壊がリプレイ専用ワールドへ適用され、元ワールドが変更されないことを確認する。
ここでの成果はスモークエビデンスであり、一般提供、サポートティア、E2E、
プレイヤー / エンティティ再生の主張ではない。

## 検証対象

| 項目 | 内容 |
|---|---|
| 対象コミット | `1a04f42`（ブロック再生の実装とサーバー不要テストがマージ済み） |
| プラグイン JAR | `ServerReplay-0.1.0-SNAPSHOT.jar`、SHA-256 `f352bdb0f53a1a4ae9b07e633d3f6f53f8843ff5402b1014225cc65406bce782` |
| Paper | `1.21.8-60-main@29c8822`、Java 21（Temurin 21.0.11+10）、`paper.jar` SHA-256 `8de7c52c3b02403503d16fac58003f1efef7dd7a0256786843927fa92ee57f1e` |
| Multiverse-Core | `5.8.2`、`multiverse-core-5.8.2.jar` SHA-256 `792252b6bbcf17c94ab8385e595281c830d7a40c946aea1832d8a010702bb630` |
| リプレイファイル | `block.srr`、SHA-256 `280986c882d5110916090edb7b3f86ab9335303e33542e91fd6ac91edc31e951` |
| 設定 | `replay.enabled: true`、`replay.world.enabled: true`、offline mode |
| 参加者 | 一時 Paper クライアント `SmokeBot` 1 名 |
| 実行環境 | Windows 11、ローカル一時ディレクトリ（スクリプトとログはリポジトリへ含めない） |

`block.srr` は一時的な `MakeBlockSrr.java` で生成した。`SNAPSHOT` の後に
`BLOCK_PLACE STONE (1,60,1)`、`BLOCK_PLACE STONE (2,60,2)`、
`BLOCK_BREAK (2,60,2)`、`PLAYER_QUIT` の計 5 イベントを含む。
生成後に `VerifySrr` で `session=block`、`events=5` を確認した。

## 実行したコマンド

一時ディレクトリで次を実行した。

```powershell
& '<一時ディレクトリ>\run-replay-block-smoke.ps1'
& '<一時ディレクトリ>\verify-original-after-smoke.ps1'
```

1 つ目の脚本は Paper を起動し、`SmokeBot` を接続させ、`/sr replay start block.srr`、
`/sr replay seek 4000`、座標確認コマンド、`stop` を順に送る。
確認対象のチャンクは `forceload add -1 -1 1 1` で明示的にロードした。
2 つ目の脚本は停止後の元ワールドを再起動して座標を確認する。
両脚本は一時ファイルであり、製品コードと配布物には含まない。

## 観測結果

最終実行の `logs/latest.log`（`replay-block-latest.log` へ保存）から確認した行:

| 時刻 | ログ | 確認内容 |
|---|---|---|
| 18:05:42 | `リプレイ専用ワールドを作成しました: replay_block_world` | 専用ワールドの作成 |
| 18:05:43 | `Marked 4 chunks in minecraft:replay_block_world ... to be force loaded` | 確認対象チャンクのロード |
| 18:05:44 | `REPLAY_BREAK_BASELINE_SOLID` | 破壊対象座標が再生前に非 air であること |
| 18:05:44 | `リプレイのブロック変更を適用しました: replay_block_world（変更: 2 件）` | 累積 2 件の適用 |
| 18:05:45 | `リプレイを 4000ms へ移動しました。` | 破壊イベント時刻を過ぎた位置へ移動 |
| 18:05:51 | `REPLAY_PLACE_STONE_OK` | 専用ワールド `(1,60,1)` が `minecraft:stone` |
| 18:05:51 | `REPLAY_BREAK_AIR_OK` | 専用ワールド `(2,60,2)` が `minecraft:air` |
| 18:05:51 | `ORIGINAL_WORLD_UNCHANGED_MID` | 元ワールド `(7,73,2)` が `minecraft:dirt` のまま |
| 18:05:58 | `リプレイ専用ワールドを削除しました: replay_block_world` | `stop` 時の削除 |

`SERVER_EXITED code=0`、`WORLD_FOLDER_AFTER=False`、
`WORLDS_YML_CONTAINS_REPLAY=False` も確認した。

再起動後の `verify-original-console.log` から確認した行:

| 時刻 | ログ | 確認内容 |
|---|---|---|
| 18:06:34 | `ORIGINAL_DIRT_AFTER_RESTART` | 元ワールドの `(7,73,2)` が dirt のまま再読み込みされる |
| 18:06:36 | `ORIGINAL_BREAK_COORD_SOLID_AFTER_RESTART` | 元ワールドの `(2,60,2)` が air ではなく実ブロックのまま |

これにより、記録された配置と破壊が専用ワールド内で実際に起き、
同じ変更が元ワールドへ書き込まれていないことを確認した。

## 補足と警告

- ワールド生成時に `Can't keep up! Is the server overloaded? Running 3778ms or 75 ticks behind`
  が 1 回出た。スモークは続行して成功したが、性能を保証するものではない。
- 元ワールドへ基準ブロックを置く `setblock 7 73 2 minecraft:dirt replace` は
  `Could not set the block` を出したが、直後の `BASELINE_DIRT` と再起動後確認で
  対象ブロックは dirt であった。この警告は再生処理の失敗ではない。
- `BukkitReplayPlaybackTarget` は累積変更を毎 tick 適用するため、同じ書き込みが
  繰り返され、適用ログも多数出力された。今回のスモークでは失敗に至っていないが、
  ログ量と書き込み回数は今後の改善課題である。
- 確認コマンドのチャンクが未ロードだと `if block` が無応答になるため、スモーク脚本で
  `forceload` を使った。これは検証用コマンドの操作であり、製品コードの挙動ではない。
- スモークは Windows 上の単一 Paper インスタンス、単一プレイヤー、2 座標だけを対象とする。

## 主張しないこと

- プレイヤー移動、エンティティ、チャット、コンテナ、ブロック NBT の再生。
- スナップショット時点の初期地形の完全再現。
- 全プレイヤーの自動参加、観戦カメラ、マルチサーバー同期。
- E2E、フル統合スイート、Bukkit モックテスト、CI 上での実サーバー実行。
- サポートティア、互換性保証、一般提供。

このエビデンスは `docs/PHASE2_BLOCK_PLAYBACK_DESIGN.md` の第一段に対するものであり、
それ以外の Phase 2 機能が利用可能であることを意味しない。
