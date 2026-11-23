# 参考資料

最終確認日: 2026-11-23。公式ドキュメントを優先し、古いチュートリアルには依存しません。

## Paper

| 資料 | URL | 関連する機能 |
|---|---|---|
| Paper Development Documentation | <https://docs.papermc.io/paper/dev/> | プラグイン設計、イベント、ライフサイクル、スケジューリング、設定 |
| Paper 1.21.8 API Javadoc | <https://jd.papermc.io/paper/1.21.8/> | 対象バージョンの API 存在確認 |
| Project Setup | <https://docs.papermc.io/paper/dev/project-setup/> | Gradle 依存、リポジトリ、ツールチェーン |
| plugin.yml | <https://docs.papermc.io/paper/dev/plugin-yml/> | `api-version`、コマンド、権限 |
| Plugin Configuration | <https://docs.papermc.io/paper/dev/plugin-configurations/> | config.yml の扱い |
| Scheduling | <https://docs.papermc.io/paper/dev/scheduler/> | メインスレッド制約と非同期処理 |

Paper API の座標は、1.21.8 以前の形式 `io.papermc.paper:paper-api:1.21.8-R0.1-SNAPSHOT` を使用します。
この形式は公式の Project Setup ドキュメントで確認しました。

## Kotlin / Gradle

| 資料 | URL | 関連する機能 |
|---|---|---|
| Kotlin Documentation | <https://kotlinlang.org/docs/reference/> | null 安全、コレクション、JVM 連携 |
| Kotlin and Gradle | <https://kotlinlang.org/docs/gradle-configure-project.html> | Kotlin Gradle プラグイン設定 |
| Gradle Build File Basics | <https://docs.gradle.org/current/userguide/build_file_basics.html> | Groovy DSL のビルドファイル |
| Gradle Java Toolchains | <https://docs.gradle.org/current/userguide/toolchains.html> | Java 21 ツールチェーン |

## GitHub

| 資料 | URL | 関連する機能 |
|---|---|---|
| GitHub Actions | <https://docs.github.com/en/actions> | Build / Test ワークフロー |
| Workflow Syntax | <https://docs.github.com/en/actions/reference/workflows-and-actions/workflow-syntax> | 権限、トリガー、ステップ |
| Repository Visibility | <https://docs.github.com/en/repositories/managing-your-repositorys-settings-and-features/managing-repository-settings/setting-repository-visibility> | 非公開設定の維持 |
| Conventional Commits | <https://www.conventionalcommits.org/en/v1.0.0/> | コミットメッセージ規約 |

## ストレージと圧縮（Phase 1 以降）

| 資料 | URL | 関連する機能 |
|---|---|---|
| SQLite Documentation | <https://www.sqlite.org/docs.html> | メタデータと検索インデックス |
| Zstandard | <https://github.com/facebook/zstd> | 記録データの圧縮 |
| Zstandard Compression Format | <https://github.com/facebook/zstd/blob/dev/doc/zstd_compression_format.md> | 圧縮形式の理解 |
| RFC 8878 | <https://www.rfc-editor.org/rfc/rfc8878> | Zstandard の仕様 |

## ライセンス

| 資料 | URL | 関連する機能 |
|---|---|---|
| MIT License | <https://choosealicense.com/licenses/mit/> | 標準的な MIT ライセンス文の確認 |
