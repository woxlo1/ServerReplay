# コントリビューションガイド

## リポジトリの扱い

ServerReplay は非公開リポジトリです。次の行為は禁止します。

- リポジトリの可視性を public に変更する
- 公開ミラーを作成する
- ソースコードやビルド成果物を公開リポジトリへ投稿する
- 認証情報、トークン、秘密情報をリポジトリに含める

GitHub Actions は既存の非公開リポジトリ内で動作させ、不要な書き込み権限を付与しないでください。

## ブランチ戦略

| ブランチ | 目的 |
|---|---|
| `main` | 安定版リリース |
| `develop` | 開発統合 |
| `feature/*` | 新機能 |
| `fix/*` | バグ修正 |
| `refactor/*` | リファクタリング |
| `release/*` | リリース準備 |
| `hotfix/*` | 緊急修正 |

`main` へ直接コミットせず、機能は `develop` への Pull Request で統合します。
リリース準備が整った段階で、`develop` から `main` へ PR を作成します。

## コミットメッセージ

英語の Conventional Commits 形式を使用します。

```text
<type>(<scope>): <description>
```

例:

```text
feat(recording): add event buffer
fix(storage): reject corrupted recording files
docs(api): describe planned developer API
```

## 言語ルール

- ソースコード内のコメント、KDoc、プレイヤー向けメッセージ、コマンドヘルプ、GUI 表示テキスト、コンソールメッセージ、エラー・ログメッセージ、README、CHANGELOG、各種ドキュメント、設定ファイルの説明コメント、GitHub テンプレート: **日本語**
- クラス名、メソッド名、変数名、パッケージ名、ファイル名、API 名、コマンド名、ブランチ名、コミットメッセージ、ラベル名、Conventional Commits の type / scope: **英語**

技術用語は英語表記のままでよいですが、説明は日本語で記述します。

## 変更の流れ

1. 対象ディレクトリの既存作業を確認し、上書きしない。
2. ブランチを作成する。
3. 変更を実装し、日本語のコメントとメッセージを追加する。
4. ビルドとテストを実行する。
5. Pull Request で変更内容、理由、関連 Issue、検証結果、副作用、未実装項目を日本語で記載する。
6. レビュー後、`develop` へ統合する。

## 検証コマンド

```powershell
.\gradlew.bat build
.\gradlew.bat test
```

実行したコマンドと結果を正確に記録し、未実行の検証を「成功」と報告しないでください。
