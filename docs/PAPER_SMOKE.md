# Paper スモーク検証

## 2026-11-24 の検出結果

`paper-1.21.8-60.jar`（SHA-256 `8de7c52c3b02403503d16fac58003f1efef7dd7a0256786843927fa92ee57f1e`）を
一時ディレクトリで起動し、ビルド済み JAR を `plugins/` へ配置して有効化を試みました。

結果は失敗でした。

```text
java.lang.NoClassDefFoundError: kotlin/jvm/internal/Intrinsics
Caused by: java.lang.ClassNotFoundException: kotlin.jvm.internal.Intrinsics
at org.bukkit.plugin.java.PluginClassLoader.loadClass0(PluginClassLoader.java:205)
```

`jar tf` で確認すると、成果物に `kotlin/` のクラスが含まれていませんでした。
`runtimeClasspath` には `org.jetbrains.kotlin:kotlin-stdlib:2.1.20` がありましたが、
通常の `jar` タスクは依存関係を同梱しません。

このため、それまでの「ビルド成功」はサーバー上でプラグインが有効化できることを意味しませんでした。

## 修正方針

- `jar` タスクで `runtimeClasspath` を成果物へ展開する。
- 署名ファイルと依存側の `MANIFEST.MF` は除外する。
- `check` から `verifyJarContents` を実行し、`kotlin/jvm/internal/Intrinsics.class` の存在を確認する。
- 修正後に同じ Paper スモークを再実行し、保存ファイルの生成を確認する。

## 実行環境

- Paper 1.21.8 build 60（安定版）
- Java 21（Eclipse Adoptium 21.0.11）
- Windows 11
- サーバー設定: `online-mode=false`、`recording.enabled=true`、`recording.storage-enabled=true`、`snapshot-interval-ticks=20`
- サーバーデータは一時ディレクトリに置き、リポジトリへはコミットしない。
