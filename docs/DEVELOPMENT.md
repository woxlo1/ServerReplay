# 開発環境

## 必要なもの

| 項目 | バージョン | 備考 |
|---|---|---|
| JDK | 21 | Gradle ツールチェーンで指定 |
| Kotlin | 2.1.20 | Gradle プラグインが自動取得 |
| Gradle | 8.10.2 | Wrapper が自動取得 |
| Paper API | 1.21.8-R0.1-SNAPSHOT | Paper リポジトリから取得 |
| Git | 2.45 以降 | 任意 |

`JAVA_HOME` を JDK 21 に設定してください。PATH の `java` が別バージョンでも、Gradle ツールチェーンにより Java 21 でコンパイルされます。

## 初期セットアップ

```powershell
# リポジトリは非公開。URL は既存の remote 設定を確認してから使用する。
git clone https://github.com/woxlo1/ServerReplay.git
cd ServerReplay
```

## ビルドと検証

```powershell
.\gradlew.bat build
.\gradlew.bat test
```

Linux / macOS:

```bash
./gradlew build
./gradlew test
```

`build` にはコンパイル、テスト、`processResources` による `plugin.yml` のプレースホルダー置換が含まれます。
成果物は `build/libs/ServerReplay-0.1.0-SNAPSHOT.jar` です。

JAR 内の `plugin.yml` を確認する例:

```powershell
jar xf build\libs\ServerReplay-0.1.0-SNAPSHOT.jar plugin.yml
Get-Content plugin.yml
```

## 設定ファイル

`src/main/resources/config.yml` がデフォルト設定です。初回起動時に `plugins/ServerReplay/config.yml` へ保存されます。
設定項目は `general.debug` と `recording.enabled` / `recording.buffer-capacity` /
`recording.snapshot-interval-ticks` / `recording.storage-enabled` です。
型が不正な場合はプラグインの初期化を失敗させます。

## テスト

テストは JUnit 5 と kotlin-test を使用します。サーバーを起動せずに実行できる単体テストと、実コンポーネントを接続するサーバー不要の統合テストです。

```powershell
.\gradlew.bat test
```

テスト結果は `build/test-results/test/` の XML で確認できます。

## コーディング規約

- インデントはスペース 4 つ（Kotlin / Groovy）、YAML はスペース 2 つ。
- 文字コードは UTF-8、改行は LF。
- コメントと KDoc は日本語で、処理の目的や設計意図を記述する。
- 識別子は英語。技術用語の英語表記は維持してよい。
- ユーザー向け文字列は `Messages`（プレイヤー向け）または `ConsoleMessages`（コンソール向け）に集約する。
- Prefix は `ServerReplayPrefix` に集約し、直接文字列を埋め込まない。

## ブランチとコミット

- `main` への直接コミットは禁止。`develop` への PR を使用する。
- コミットメッセージは英語の Conventional Commits 形式。
- PR には変更内容、理由、関連 Issue、検証結果、副作用、未実装項目を日本語で記載する。
- 未実行のテストを「成功」と記載しない。

## 検証結果（2026-11-24）

この Windows 環境では、日本語を含む絶対パスで Gradle のテスト Worker がテストクラスを読み込めないため、
`$env:TEMP\opencode\sr-ascii` に ASCII ジャンクションを作成し、そこから Gradle を実行しました。

| コマンド | 結果 |
|---|---|
| `.\gradlew.bat clean build --console=plain --no-daemon` | 当時 `BUILD SUCCESSFUL`、64 件のテストがすべて `PASSED`、警告なし |
| JAR 内 `plugin.yml` の確認 | `version: 0.1.0-SNAPSHOT`、`main: com.woxloi.serverreplay.ServerReplay`、`api-version: '1.21.8'` を確認 |
| JAR 内 `config.yml` の確認 | `general.debug: false`、`recording` セクション、日本語コメントを確認 |
| 成果物サイズ | `build/libs/ServerReplay-0.1.0-SNAPSHOT.jar` = 1,845,904 バイト（Kotlin runtime 同梱） |
| JAR 内容確認 | `verifyJarContents` が `kotlin/jvm/internal/Intrinsics.class` の存在を確認 |

## 全パイプライン統合検証（2026-11-28）

同じ ASCII ジャンクションから、OneDrive 配下の古い `build` ディレクトリを削除した後に次を実行しました。

| コマンド | 結果 |
|---|---|
| `.\gradlew.bat clean test --tests 'com.woxloi.serverreplay.integration.*' --console=plain --no-daemon` | `BUILD SUCCESSFUL`。`FullPipelineIntegrationTest` 4 件すべて `PASSED` |
| `.\gradlew.bat clean build --console=plain --no-daemon` | `BUILD SUCCESSFUL`、`verifyJarContents` 成功 |
| XML 集計 | `XML_FILES=71 TESTS=479 FAILURES=0 ERRORS=0 SKIPPED=0` |
| `git diff --check` | exit 0、出力なし |

これはサーバー不要コンポーネントの接続検証です。実 Paper、Bukkit mock、他プラグイン実呼び出し、
ブラウザ、E2E、フル統合スイート、in-game コマンド、実サーバー CI、サポートティアは検証していません。
詳細は [全パイプライン統合検証設計](FULL_PIPELINE_INTEGRATION_DESIGN.md) を参照してください。

記録ファイル形式 v1 のライター・リーダーは `com.woxloi.serverreplay.recording.format` にあります。
読み込みは 64 MiB を上限とし、破損・不正形式・未対応バージョンは日本語の
`RecordingFormatException` として扱います。
一時ファイルから完成ファイルへの公開とバッファの排水は `com.woxloi.serverreplay.recording.storage` にあります。
`recording.storage-enabled: true` の場合のみ、10 秒ごとの非同期フラッシュと停止時の完成処理を行います。

GitHub Actions の `build` / `test` は PR #1〜#9 で green を確認しました。
Paper サーバー上でのプラグイン有効化、ファイル保存、コンソールコマンド、長時間稼働、
一時ボットによる参加・ブロック破壊・退出の記録、非 op プレイヤーの権限拒否は
スモーク検証済みです。
詳細は [Paper スモーク検証](PAPER_SMOKE.md) を参照してください。

## 参考

- [Paper Project Setup](https://docs.papermc.io/paper/dev/project-setup/)
- [Paper plugin.yml](https://docs.papermc.io/paper/dev/plugin-yml/)
- [Gradle Toolchains](https://docs.gradle.org/current/userguide/toolchains.html)
