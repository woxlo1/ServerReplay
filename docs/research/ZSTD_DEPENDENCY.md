# Zstandard 依存選定

## 決定

記録ファイルの圧縮には `com.github.luben:zstd-jni:1.6.0-1` を `implementation` 依存として採用する。
Java クラス名を変更するとネイティブリンクが失敗するため、成果物へクラス名を保持したまま同梱する。

## 公式エビデンス

| 確認事項 | 情報源 | 確認内容 | アクセス日 |
|---|---|---|---|
| Maven Central の最新版 | `https://repo1.maven.org/maven2/com/github/luben/zstd-jni/maven-metadata.xml` | `<latest>` と `<release>` が `1.6.0-1`、`lastUpdated` が `20261125014210` | 2026-11-27 |
| クラス名の制約 | `https://raw.githubusercontent.com/luben/zstd-jni/master/README.md` | “The Java classes cannot be renamed/minimized/relocated. JVM linking the native library depends on the class name that is trying to link the native part...” | 2026-11-27 |
| ネイティブライブラリの同梱 | 同上 | “the native library in the provided Jar file” と記載。-linux-amd64-、-win-amd64- などが列挙されている | 2026-11-27 |
| 公開アドバイザリ | `https://github.com/luben/zstd-jni/security/advisories/GHSA-779h-x4xj-2f4f` | 影響バージョン `<= 1.5.7-26`。2026-11-14 公開、High、CWE-415 / CWE-416。`Patched versions` は `None` と表示 | 2026-11-27 |

## 採用理由

- Maven Central で確認できた最新リリースであり、ローカルの依存解決でも `com.github.luben:zstd-jni:1.6.0-1` が解決できた。
- GHSA-779h-x4xj-2f4f の影響範囲は `<= 1.5.7-26` であり、採用版 `1.6.0-1` はその範囲に入らない。ただし advisory の `Patched versions` は `None` なので、修正済みであるとは主張しない。
- 公式 README がクラスの rename / minimize / relocate を禁止している。現在の `tasks.jar` は `configurations.runtimeClasspath` を `zipTree` で展開するため、クラス名を保持できる。
- `verifyJarContents` が `ZstdInputStream.class`、`ZstdOutputStream.class`、`linux/amd64/*.so`、`win/amd64/*.dll` の同梱を検証する。

## 未検証の範囲

- 実サーバー、Bukkit mock、他プラグインとの同時ロードは未検証。
- Linux / Windows / macOS の実プロセスでネイティブライブラリがロードされることは未検証。JAR 内のファイル存在だけを確認している。
- 成果物サイズへの影響、リロード時のネイティブライブラリ挙動、他都度のプラットフォームは未検証。
- 圧縮コアは記録フロー、再生、UI、コマンドへ接続していない。
