# SQLite 依存選定

## 決定

記録ファイルのメタデータとイベント本文を検索するインデックスには
`org.xerial:sqlite-jdbc:3.54.1.0` を `implementation` 依存として採用する。
成果物へ JDBC クラスと主要 OS のネイティブライブラリを同梱し、
`verifyJarContents` が代表ファイルの存在を検証する。

## 公式エビデンス

| 確認事項 | 情報源 | 確認内容 | アクセス日 |
|---|---|---|---|
| Maven Central の最新版 | `https://repo1.maven.org/maven2/org/xerial/sqlite-jdbc/maven-metadata.xml` | `<latest>` と `<release>` が `3.54.1.0`、`lastUpdated` が `20261029060314` | 2026-11-27 |
| 単一 JAR へのネイティブ同梱 | `https://raw.githubusercontent.com/xerial/sqlite-jdbc/master/README.adoc` | “native libraries for major OSs, including Windows, macOS, Linux etc., are assembled into a single JAR file” | 2026-11-27 |
| クラス名とライブラリ種別 | 同上 | `sqlitejdbc.dll` / `sqlitejdbc.dylib` / `sqlitejdbc.so` を格納し、`org.sqlite.JDBC` ドライバを読み込むと記載 | 2026-11-27 |
| 既定 JAR の内容 | 同上 | “Default jar: Classes + all native libraries (except Android)” | 2026-11-27 |
| 公開アドバイザリ | `https://github.com/xerial/sqlite-jdbc/security/advisories/GHSA-6phf-6h5g-97j2` | 影響バージョン `3.6.14.1-3.41.2.1`、修正版 `3.41.2.2`、2023-05-23 公開、High、CVE-2023-32697（JDBC URL が攻撃者制御される場合の RCE） | 2026-11-27 |

## 採用理由

- Maven Central で確認できた最新リリースであり、ローカルの依存解決でも
  `org.xerial:sqlite-jdbc:3.54.1.0` が解決できた。
- GHSA-6phf-6h5g-97j2 の影響範囲は `3.6.14.1-3.41.2.1` であり、採用版は範囲外である。
  この確認は当該アドバイザリのみを対象とし、全脆弱性の不存在を主張しない。
- 公式 README により、既定 JAR に主要 OS のネイティブライブラリが同梱されることを確認した。
- ローカルの成果物 inspection で `org/sqlite/JDBC.class`、
  `org/sqlite/native/Linux/x86_64/libsqlitejdbc.so`、
  `org/sqlite/native/Windows/x86_64/sqlitejdbc.dll` を確認した。
  `verifyJarContents` が同じファイルを継続的に検証する。

## セキュリティ上の扱い

- JDBC URL は `<記録ディレクトリ>/recordings.db` という固定名から組み立て、
  ユーザー入力やリモート設定を URL へ渡さない。
- SQL はパラメータ付き `PreparedStatement` を使い、検索語は連結しない。
- `LIKE` のワイルドカード `\`、`%`、`_` はエスケープして文字として扱う。
- 再構築は一時データベースへ書き、`PRAGMA quick_check` 後に atomic move で公開する。
  失敗した一時ファイルは削除する。
- 既存インデックスのスキーマバージョンが不一致なら検索を拒否する。

## 未検証の範囲

- 実サーバー、Bukkit mock、他プラグインとの同時ロードは未検証。
- ローカルの Windows サーバー不要テストでは JDBC 接続と検索が成功したが、
  Linux / macOS / FreeBSD の実プロセスでネイティブライブラリがロードされることは未検証。
- 成果物サイズへの影響、リロード時のネイティブライブラリ挙動、Android は未検証。
- インデックスの自動再構築、記録フロー／`/sr` コマンド／UI への接続は未実装。
- 圧縮済み `.srr.zst` のインデックス化は未実装。現状は未圧縮の形式 v1 `.srr` のみを読む。
