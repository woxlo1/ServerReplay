# リプレイ専用ワールド隔離設計（Multiverse-Core）

## 目的

リプレイを開始したときに、既存ワールドを変更せず専用ワールドへ参加者を移動し、
リプレイ終了時にそのワールドを削除する契約を定義する。ワールド作成・削除は
Multiverse-Core の公開 API を任意依存（`softdepend`）として使う。

この文書は設計記録である。Multiverse-Core adapter、リプレイ service のライフサイクル境界、
Bukkit 側への注入はサーバー不要テストとコンパイルで確認済みである。Paper 1.21.8 と
Multiverse-Core 5.8.2 を使ったスモークでも、専用ワールドの作成、参加者の移動、
元位置への復帰、`stop` 後の削除、元ワールド非改変、サーバー正常終了を確認した。
ブロック／エンティティの実再生、E2E、サポートティアは主張しない。

## 依存先の確認 evidence

| 項目 | 内容 | 確認日 |
|---|---|---|
| 公式 API 使用例 | `WorldManager.createWorld(CreateWorldOptions)` と `deleteWorld(DeleteWorldOptions)` | 2026-11-25 |
| 公式開発者 starter | `MultiverseCoreApi.get()` とプラグイン依存の取得方法 | 2026-11-25 |
| Javadoc | multiverse-core 5.8.2 の `WorldManager` / `CreateWorldOptions` / `DeleteWorldOptions` / `MultiverseCoreApi` | 2026-11-25 |
| リリース | `Multiverse/Multiverse-Core` の latest release は `5.8.2`、published `2026-10-26` | 2026-11-25 |
| JAR | `multiverse-core-5.8.2.jar`、SHA-256 `792252b6bbcf17c94ab8385e595281c830d7a40c946aea1832d8a010702bb630` | 2026-11-25 |

参照先:

- https://mvplugins.org/core/developers/api-usage/
- https://mvplugins.org/core/developers/developer-api-starter/
- https://multiverse.github.io/Multiverse-Core/javadoc/latest/org/mvplugins/multiverse/core/world/WorldManager.html
- https://multiverse.github.io/Multiverse-Core/javadoc/latest/org/mvplugins/multiverse/core/world/options/CreateWorldOptions.html
- https://multiverse.github.io/Multiverse-Core/javadoc/latest/org/mvplugins/multiverse/core/world/options/DeleteWorldOptions.html
- https://multiverse.github.io/Multiverse-Core/javadoc/latest/org/mvplugins/multiverse/core/MultiverseCoreApi.html
- https://api.github.com/repos/Multiverse/Multiverse-Core/releases/latest

依存は `compileOnly` とし、実行時に Paper へ Multiverse-Core が読み込まれていない場合は
専用ワールド機能を失敗閉じにする。プラグイン記述子には `softdepend: [Multiverse-Core]` を
追加し、Multiverse-Core を必須依存にしない。

## ワールド名の契約

- 入力は既存の `.srr` ファイル名検証を通過した `[A-Za-z0-9_-]+\.srr` のみ。
- 拡張子を除いた識別子を小文字化し、`replay_<id>_world` という名前を生成する。
  例: `mcid.srr` → `replay_mcid_world`。
- 識別子は `[a-z0-9_-]{1,32}` でなければ拒否する。長すぎる名前は黙って切り詰めず、
  衝突を避けるため失敗閉じとする。
- 同名の Multiverse world またはワールドフォルダーが既に存在する場合は作成を試みず、
  失敗として扱う。前回の削除失敗を黙って上書きしない。
- ワールド名は設定で変更できない。利用者入力を生のワールド名やパスとして使わない。

## ライフサイクル契約

1. `/sr replay start [file]` は既存どおりファイル名とサイズを検証し、非同期で読み込む。
2. 読み込み成功後に、設定で有効かつ Multiverse-Core が利用可能な場合だけ専用ワールドを作成する。
   読み込み失敗時はワールドを作成しない。
3. 作成に成功したら、コマンド発行者がプレイヤーなら元の位置を保存して専用ワールドの
   スポーンへ安全にテレポートする。コンソール発行時はテレポートしないが、
   ワールドは作成する。
4. ワールド作成またはテレポートに失敗したら、作成済みリソースを掃除し、
   再生セッションを開始せず失敗として扱う。
5. `stop`、設定再読み込み、プラグイン無効化、読み込み世代の破棄、再生の自然終了、
   再生中の致命的エラーでは、参加者を元の位置へ戻し、専用ワールドを削除してから
   状態を初期化する。
6. 削除に失敗した場合は成功メッセージを返さず、ワールド名をコンソールへ日本語で記録し、
   service を `FAILED` にする。自動で別名を作り直さない。
7. `pause` / `resume` / `seek` は専用ワールドを維持する。
8. 1 回のセッションで作成したワールドは再利用しない。削除後に同名で再作成できる。

## サーバー不要境界

`ReplayService` は Bukkit 型と Multiverse-Core 型を直接持たない。次の port を注入する。

```kotlin
interface ReplayWorldGateway {
    fun isAvailable(): Boolean
    fun create(id: ReplayWorldId): ReplayWorldResult
    fun enter(id: ReplayWorldId, participants: List<UUID>): ReplayWorldResult
    fun exit(id: ReplayWorldId): ReplayWorldResult
    fun delete(id: ReplayWorldId): ReplayWorldResult
}
```

- `ReplayWorldId` はワールド名生成と検証だけを行う値オブジェクトとする。
- `ReplayWorldResult` は成功／失敗と日本語の理由だけを保持し、例外を service へ漏らさない。
- テストでは fake gateway を注入し、作成・参加・退出・削除の呼び出し順序と
  失敗時の掃除をサーバー不要で検証する。
- Bukkit / Multiverse adapter は `MultiverseCoreApi.isLoaded()`、`get()`、
  `getWorldManager()`、`createWorld()`、`deleteWorld()` と安全テレポートを使う。
  Javadoc の `Attempt` は成功／失敗を明示的に確認する。

## 設定契約

- `replay.world.enabled`（既定 `false`）：false なら専用ワールドを作成せず、
  既存の status/log 動作を維持する。
- true で Multiverse-Core が利用できない場合は `start` を失敗させ、理由を日本語で返す。
- 有効なリプレイ設定で `replay.world.enabled: true` の場合だけ adapter を使う。
- 既定値は変更既存ワールドを守る側（`false`）とする。

## メッセージ契約

- プレイヤー向け: 作成開始、作成失敗、テレポート失敗、削除失敗を日本語で返す。
- コンソール向け: 完了・失敗の理由とワールド名を日本語で記録する。
- プレイヤーへ内部例外、絶対パス、Multiverse-Core の内部実装名は表示しない。
- 成功・失敗の文言は既存の `Messages` / `ConsoleMessages` カタログへ集約する。

## 検証方針

- `ReplayWorldId` の単体テストで、有効名、大文字の小文字化、`..` / 区切り文字 /
  長すぎる名前の拒否を確認する。
- fake gateway による service テストで、読み込み成功後の作成、作成失敗時の
  セッション開始抑止、停止・終了・再読み込み・停止時削除、削除失敗時の
  `FAILED` 遷移を確認する。
- コンパイルは `compileOnly` 依存で通し、Multiverse-Core の JAR を成果物へ同梱しない。
- Paper スモークでは Multiverse-Core を導入し、専用ワールド生成、参加者の移動、
  `stop` 後の削除、元ワールド非改変、サーバー正常終了を確認した（下記参照）。
- Bukkit モック、実ブロック再生、実エンティティ再生、E2E、サポートティアは主張しない。

## Paper スモーク結果（2026-11-25）

前提:

- Paper `1.21.8-60-main@29c8822`、Java 21、`plugins/multiverse-core-5.8.2.jar`
  （SHA-256 `792252b6bbcf17c94ab8385e595281c830d7a40c946aea1832d8a010702bb630`）。
- `ServerReplay-0.1.0-SNAPSHOT.jar` はマージ済み `d167625` のソースから再ビルドして配置。
- スモーク用 `config.yml` は `replay.enabled: true`、`replay.world.enabled: true`。
- コマンド発行者は Paper へ接続した一時ボット `SmokeBot`。サーバーは offline mode。
- 実行スクリプトは一時ディレクトリの `run-replay-world-smoke.ps1` で、リポジトリには
  含まない。`logs/latest.log`、プレイヤー受信用 `replay-world-components.log`、
  `plugins/Multiverse-Core/worlds.yml`、ワールドフォルダーを検証した。

観測結果:

| 検証項目 | 結果 |
|---|---|
| Multiverse-Core の読み込み | `Bukkit plugins (2): Multiverse-Core (5.8.2), ServerReplay (0.1.0-SNAPSHOT)` |
| 設定の反映 | 起動ログに `リプレイ専用ワールド: 有効` |
| 開始前の位置 | `[7.5d, 73.0d, 2.5d]` / `minecraft:overworld` |
| 開始後のワールドフォルダー | `replay_server_world` が存在 |
| 開始後の位置 | `[2.0d, 67.0d, 0.0d]` / `minecraft:replay_server_world` |
| 開始後のプレイヤー通知 | `リプレイを開始しました: server.srr / ワールド replay_server_world` |
| `stop` 後のワールドフォルダー | 存在しない |
| `stop` 後の位置 | `[7.5d, 73.0d, 2.5d]` / `minecraft:overworld` |
| Multiverse の登録 | `worlds.yml` に `replay` の記述なし |
| 元ワールドのブロック | `BASELINE_DIRT`、`ORIGINAL_WORLD_UNCHANGED_MID`、`ORIGINAL_WORLD_UNCHANGED_AFTER` |
| サーバー終了 | `SERVER_EXITED code=0` |

補足:

- 初回スモークでは `replay.world.enabled: true` が `ConfigManager` から `ConfigParser` へ
  渡っておらず、専用ワールドが作成されなかった。設定キーの受け渡しを修正した
  `d167625` で再実行し、上記の結果を得た。
- ワールド生成時に `Can't keep up!` の警告が 1 回出た。今回のスモークは続行して成功したが、
  パフォーマンス特性を保証するものではない。
- これはスモークエビデンスであり、サポートティア、実ブロック／エンティティ再生、
  E2E、全プレイヤー参加を示すものではない。

## この設計で扱わないこと

- スナップショットからのブロック / エンティティ再構築。
- 他プレイヤーの自動参加、観戦カメラ、権限の再付与。
- Multiverse-Core 以外のワールドマネージャー。
- 既存ワールドのバックアップ、移行、暗号化、マルチサーバー同期。
