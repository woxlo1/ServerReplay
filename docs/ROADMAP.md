# ロードマップ

| フェーズ | 内容 | 状態 |
|---|---|---|
| Phase 0 — Project Foundation | Gradle / Kotlin / Paper、メインクラス、モジュール、設定、ログ、Prefix、CI、ドキュメント、テスト環境 | **実装済み** |
| Phase 1 — Recording Foundation | 記録エンジン、イベント取得、スナップショット、バッファ、ストレージ、バイナリ形式、圧縮 | 初期スライス実装済み（全体は継続中） |
| Phase 2 — Basic Replay | プレイヤー / エンティティ / ブロック再生、タイムライン、再生制御、セッション | サーバー不要コアと Bukkit 接続を実装済み（タイムライン / 再生カーソル / スナップショット索引 / 再生セッション / 状態投影 / パス検証 / 再生駆動 / service / コマンド / 隔離ワールド）。Paper 1.21.8 + Multiverse-Core 5.8.2 スモークでブロック配置 / 破壊の実適用と元ワールド非改変を確認。スナップショット由来の参加者姿勢とエンティティ姿勢の適用はサーバー不要テスト済みで Paper スモーク未実施。参加者足元 8×8 の初期地形もサーバー不要テスト済みで Paper スモーク未実施（取得範囲は `recording.terrain-enabled` / `recording.terrain-radius` で設定可能）。opt-in のチャット記録・再生もサーバー不要テスト済みで Paper スモーク未実施。コンテナ初期内容、看板 4 行、コンテナ操作後の最新内容もサーバー不要テスト済みで Paper スモーク未実施。プレイヤーの連続移動は `PLAYER_MOVE` 記録と時刻補間のサーバー不要コアに加え、opt-in の `PlayerMoveEvent` 間引きリスナーと設定も追加済み（状態投影の姿勢へ反映）。エンティティの連続移動も `ENTITY_MOVE` 記録・補間コアに加え、opt-in の Paper `EntityMoveEvent` 間引きリスナーと設定も追加済み（スナップショットに存在する UUID の姿勢へ反映）。実サーバー発火 / 実ワールド適用 / AI / 完全な NBT / 完全なインベントリ履歴 / 全ワールド再構築は未実装または未検証 |
| Phase 3 — Debugger | イベントタイムライン、Inspector、Event Trace、Breakpoint、タイムトラベルデバッグ | サーバー不要コア追加済み（Event Trace / Breakpoint / Inspector）。コマンド、UI、タイムトラベル操作、実サーバー接続は未実装 |
| Phase 4 — World Reconstruction | ワールド状態、ブロック・エンティティ再構築、隔離環境 | 未実装 |
| Phase 5 — Analytics | プレイヤー / コンバット / エンティティ統計、ヒートマップ、高度検索 | サーバー不要コアと `/sr stats` / `/sr search` 接続を追加済み（参加者・ブロック統計、ヒートマップ、上限付き検索）。コンバットは現行 recorder がイベントを発行しないため記録なしを明示。UI、コンバット実記録、高度な索引は未実装 |
| Phase 6 — Advanced Replay | カメラスタジオ、シネマティック再生、比較、エクスポート / インポート | カメラ／シネマティック／エクスポートのサーバー不要コアと `/sr export` を追加済み（スナップショット姿勢由来の経路、決定論的 `.camera.txt` 書き出し）。UI、実カメラ、レンダリング、動画・画像出力、比較、インポートは未実装 |
| Phase 7 — Developer API | 公開 API、拡張機構、外部連携、API ドキュメント | 公開契約・不変値・カスタムイベント記録コアと `ApiModule` 接続を追加済み（サーバー不要テストのみ）。他プラグインからの実呼び出しは未検証、ライフサイクル API／拡張領域は未実装 |
| Phase 8 — Advanced Infrastructure | マルチサーバー、高度ストレージ、記録最適化、大規模記録 | 初期スライス実装済み（非認証の SHA-256 整合性マニフェスト、サーバー ID 検証／サーバー別記録レイアウト、上限付き記録一覧と `/sr list` 接続、コアのサーバー別一覧、コマンドのサーバー ID 引数と 20 件／ページのページング、イベント単位のチャンク分割・検証・再結合コア、Zstandard 圧縮コンテナコア、SQLite インデックスの再構築・検索コア、共有ディレクトリ経由の固定一覧作成・検証・上書きしない取り込みコア。サーバー不要テストのみ。自動圧縮／自動再構築、記録フロー／コマンド／UI 接続、圧縮済みファイルのインデックス化、ネットワーク転送／認証／暗号化／自動同期、大規模記録の最適化は未実装） |

## 現在の焦点

Phase 2 のサーバー不要コアと Bukkit 側の接続（再生 service、スケジューラ境界、モジュール、`/sr replay`）を実装し、fake scheduler によるサーバー不要テストで検証しました。Paper 1.21.8 build 60 + Multiverse-Core 5.8.2 では、権限付きコマンド、停止時のタスク解除、不正パス拒否、隔離ワールドの作成 / 削除を確認済みです。さらに、記録済みブロックの配置 / 破壊が隔離ワールドへ実際に適用され、元ワールドが不変であることを Paper スモークで確認しました。詳細は [ブロック再生スモークエビデンス](PHASE2_BLOCK_PLAYBACK_EVIDENCE.md) を参照してください。スナップショット由来の参加者姿勢を専用ワールドへ適用する第一段は [プレイヤー姿勢再生設計](PHASE2_PLAYER_PLAYBACK_DESIGN.md) に定義し、サーバー不要テストで検証しましたが、Paper スモークは未実施です。スナップショット由来のエンティティ姿勢を専用ワールドへ生成・更新する第一段は [エンティティ姿勢再生設計](PHASE2_ENTITY_PLAYBACK_DESIGN.md) に定義し、サーバー不要テストで検証しましたが、Paper スモークは未実施です。参加者足元 8×8 の初期地形を記録してイベント変更より先に適用する第一段も [初期地形再生設計](PHASE2_INITIAL_TERRAIN_DESIGN.md) に定義し、サーバー不要テストで検証しましたが、Paper スモークは未実施です。チャット本文を opt-in で記録し、対象ワールドの発言だけをリプレイ専用ワールドへ表示する第一段は [チャット記録・再生設計](PHASE2_CHAT_PLAYBACK_DESIGN.md) に定義し、サーバー不要テストで検証しましたが、Paper スモークは未実施です。初期地形パッチ内のコンテナをスロット・種別・個数だけ記録し、同じ座標のブロック変更を外して専用ワールドへ適用する第一段は [コンテナ記録・再生設計](PHASE2_CONTAINER_PLAYBACK_DESIGN.md) に定義し、サーバー不要テストで検証しましたが、Paper スモークは未実施です。初期地形の床面上にある看板 4 行を記録し、同じ座標のブロック変更を外して公開 Bukkit API で専用ワールドへ適用する第一段は [看板テキスト記録・再生設計](PHASE2_SIGN_PLAYBACK_DESIGN.md) に定義し、サーバー不要テストで検証しましたが、Paper スモークは未実施です。コンテナの click / drag / close 後の内容を `CONTAINER_CHANGE` として記録し、座標ごとの最新内容を同じ座標のブロック変更から外して専用ワールドへ全スロット置換で適用する第一段は [コンテナ操作イベント設計](PHASE2_CONTAINER_EVENT_DESIGN.md) に定義し、サーバー不要テストで検証しましたが、Paper スモークは未実施です。完全な NBT の第一段として、コンテナアイテムの限定 ItemMeta（表示名 / Lore / customModelData / damage / repairCost / unbreakable / itemFlags / enchants / storedEnchants / hideTooltip / enchantmentGlintOverride / fireResistant / maxStackSize / rarity / tooltipStyle / itemModel / maxDamage / glider / enchantable）を公開 Bukkit/Paper API 範囲で記録・投影・再生検証する初期スライスを [NBT スコープ設計（第一段）](PHASE2_NBT_SCOPE_DESIGN.md) に沿って実装し、サーバー不要テスト（対象テスト + 全体 521 件、0 failures / 0 errors / 0 skipped）で検証しました。未知の `meta.*` キーや不正値は fail-closed で拒否します。実 Paper / Bukkit mock での meta 取得・適用、E2E、フル統合スイート、in-game コマンド、実サーバー CI は未検証です。任意 NBT、Adventure Component のリッチ表現、`PersistentDataContainer` / Book / Potion / Bundle 等の複合メタデータ、未知 enchant の将来互換は未実装です。ブロック 2 座標のスモークとサーバー不要テストをもって一般提供やサポートティアは主張しません。

Phase 3 の第一段として、タイムライン全体を経過時刻付きで照会する Event Trace、条件一致の Breakpoint、カーソルを動かさずに任意時刻を検査する Inspector を [デバッガーコア設計](PHASE3_DEBUGGER_CORE_DESIGN.md) に定義し、18 件のサーバー不要テストで検証しました。`/sr debug` から保存済みファイルを明示指定して任意時刻を検査する第一段もサーバー不要テストで検証しました。UI、タイムトラベル操作、実サーバー接続は未実装です。ブロック 2 座標のスモークとサーバー不要テストをもって一般提供やサポートティアは主張しません。

Phase 6 の第一段として、スナップショット姿勢から決定論的なカメラ経路を構築し、シネマティック文書を検証済みの `.camera.txt` へ書き出すコアを [カメラ／シネマティック／エクスポート設計](PHASE6_CAMERA_EXPORT_DESIGN.md) に定義し、16 件のサーバー不要テストで検証しました。続いて `/sr export <file> [focus] [interval-millis]` を接続し、追加 15 件のサーバー不要テストで検証しました。UI、実カメラ、レンダリング、動画・画像出力、比較、インポートは未実装です。サーバー不要テストをもって一般提供やサポートティアは主張しません。

Phase 5 の第一段として、記録済みイベントから参加者統計、ブロック統計、ヒートマップ、上限付き検索を導くコアを [解析／コンバット／ヒートマップ／検索設計](PHASE5_ANALYTICS_SEARCH_DESIGN.md) に定義し、14 件のサーバー不要テストで検証しました。続いて `/sr stats <file> [cell-size]` と `/sr search <file> <text> [limit]` を接続し、追加 21 件のサーバー不要テストで検証しました。コンバットは将来の記録契約だけを定義し、現行 recorder がイベントを発行しないため `Unavailable` を返します。当時は UI、コンバット実記録、SQLite インデックス、大規模最適化が未実装でした（SQLite インデックスのコアは Phase 8 第十段で追加済み）。サーバー不要テストをもって一般提供やサポートティアは主張しません。

Phase 7 の第一段として、Bukkit 型を含まない公開契約、検証済み不変値、カスタムイベントを既存記録セッションへ渡すコアを [Developer API 設計](PHASE7_DEVELOPER_API_DESIGN.md) に定義し、17 件のサーバー不要テストで検証しました。続いて `ApiModule` を `ServerReplay` のライフサイクルへ接続し、追加 6 件のサーバー不要テスト（合計 374 件）で検証しました。他プラグインからの実呼び出しは未検証です。ライフサイクル通知 API、カスタム Entity データ、専用トラック、Inspector、Breakpoint、カスタム解析、メタデータ、インポート／エクスポートも未実装です。サーバー不要テストをもって一般提供やサポートティアは主張しません。

Phase 8 の第一段として、記録ファイルの SHA-256 マニフェスト書き出しと完全一致検証を `recording.integrity` に追加し、12 件のサーバー不要テスト（合計 386 件）で検証しました。マニフェストは 4 行固定・4096 バイト上限・厳密 UTF-8・固定ファイル名・atomic move を採用し、破損や部分的な書き換えの検出だけを目的とします。当時は認証付き改ざん検証、マルチサーバー、SQLite／チャンク分割、大規模記録、記録フローやコマンドへの接続が未実装でした（SQLite とチャンク分割のコアは後続スライスで追加済み）。サーバー不要テストをもって一般提供やサポートティアは主張しません。

Phase 8 の第二段として、サーバー ID の固定形式検証と、記録ルート配下へサーバー別ディレクトリを解決する `integration` コアを追加し、10 件のサーバー不要テスト（合計 396 件）で検証しました。ID は英数字・`-`・`_` の 1〜64 文字だけを受け付け、ファイル名は既存の固定形式だけを許可します。解決時は実パスが記録ルート配下にあることを確認し、ディレクトリの作成や Bukkit 側への接続は行いません。マルチサーバー間の同期、記録フローへの接続、大規模記録の最適化は未実装です。サーバー不要テストをもって一般提供やサポートティアは主張しません。

Phase 8 の第三段として、保存済み `.srr` を固定形式だけ・上限 1024 件・ファイル名昇順で一覧する `recording.catalog` を追加し、9 件のサーバー不要テスト（合計 405 件）で検証しました。結果はファイル名、サイズ、マニフェストの有無だけを保持し、絶対パスや内部例外を返しません。再帰探索、ダイジェスト検証、ページング、コマンド／UI 接続は未実装です。サーバー不要テストをもって一般提供やサポートティアは主張しません。

Phase 8 の第四段として、`RecordingCatalogSource` 経由で `recording.catalog` を `/sr list` へ接続し、7 件のコマンドテスト（合計 412 件）で検証しました。`serverreplay.status` 権限、引数拒否、空一覧、通常表示、上限超過時の省略件数、ディレクトリ欠落、読み取り失敗、一覧境界不在を確認しています。画面表示は 20 件までで、ページング、サーバー別絞り込み、ダイジェスト検証、UI 接続、実サーバー検証は未実装です。サーバー不要テストをもって一般提供やサポートティアは主張しません。

Phase 8 の第五段として、`ServerRecordingLayout.resolveDirectory` を追加し、`RecordingCatalog.list` が省略可能なサーバー ID で `recordsRoot/<serverId>` だけを一覧できるようにしました。サーバー ID の固定形式検証、実パス確認、通常ファイルのディレクトリ化拒否をファイルパス解決と共有しています。8 件の追加テスト（合計 420 件）で検証しました。コマンドのサーバー ID 引数、ページング、UI、実サーバー検証は未実装です。サーバー不要テストをもって一般提供やサポートティアは主張しません。

Phase 8 の第六段として、`RecordingCatalogSource.list(serverId)` にサーバー ID を渡し、`/sr list [server-id] [page]` へ 20 件／ページ・最大 52 ページのページングを接続しました。単一の数値引数はページ番号として扱い、数値のサーバー ID はページの明示を要求します。不正な ID・ページ・引数数、範囲外ページ、コアの失敗理由を日本語で分類し、内部例外や絶対パスを返しません。15 件の追加テスト（合計 428 件）で検証しました。ダイジェスト検証、UI、実サーバー検証は未実装です。サーバー不要テストをもって一般提供やサポートティアは主張しません。

Phase 8 の第七段として、`recording.chunk` に形式 v1 の記録をイベント数で分割し、各チャンクを `.chunk-0001.srr` 形式で書き出すコアを追加しました。固定順の `<base>.chunks.txt` に連番・サイズ・SHA-256 を記録し、`verify` が厳密 UTF-8・固定行順で一覧を解析して実ファイルと照合します。11 件の追加テスト（合計 439 件）で検証しました。続いて第八段として、`RecordingChunker.join` を追加しました。検証済みチャンクだけを入力にし、セッション情報、件数、連番範囲、単調増加、上限、出力名の衝突と既存ファイルを拒否してから一時ファイルへ書き出し、上書きしない atomic move で公開します。7 件の追加テスト（合計 446 件）で検証しました。記録フロー／再生への接続、実サーバー検証は未実装です。サーバー不要テストをもって一般提供やサポートティアは主張しません。

Phase 8 の第九段として、`recording.compression` に形式 v1 の `.srr` を `.srr.zst` へ圧縮するコアと、52 バイト固定ヘッダー（識別子 `SRZSTD01`、バージョン 1、展開後サイズ、SHA-256）付きの Zstandard フレームを検証して展開するコアを追加しました。圧縮レベルは既定 3、1..19 を指定でき、展開時にサイズ、ダイジェスト、Zstandard データ、形式 v1 を検証します。固定形式のファイル名だけを許し、既存ファイルを上書きしない atomic move で公開します。9 件の追加テスト（合計 455 件）で検証しました。依存は `com.github.luben:zstd-jni:1.6.0-1` で、公式確認内容は [Zstandard 依存選定](research/ZSTD_DEPENDENCY.md) に記録しています。記録フロー／再生への接続、自動圧縮、実サーバー、複数 OS でのネイティブライブラリ動作は未検証です。サーバー不要テストをもって一般提供やサポートティアは主張しません。

Phase 8 の第十段として、`recording.index` に未圧縮の形式 v1 `.srr` から固定名 `recordings.db` の SQLite インデックスを作り直すコアと、イベント本文を上限付きで検索するコアを追加しました。サーバー未指定は `<recordsDirectory>/recordings.db`、指定時は `<recordsRoot>/<serverId>/recordings.db` を対象とし、再構築は 1024 ファイル、100 万イベント、100 万検索テキスト行を上限に一時データベースへ書き込み、`PRAGMA quick_check` 後に atomic move で公開します。検索はパラメータ付き `PreparedStatement` と `LIKE` エスケープを使い、既定 20 件・最大 100 件をファイル名・連番・行番号の昇順で返します。10 件の追加テスト（合計 465 件）で検証しました。依存は `org.xerial:sqlite-jdbc:3.54.1.0` で、公式確認内容は [SQLite 依存選定](research/SQLITE_DEPENDENCY.md) に記録しています。自動再構築、記録フロー／`/sr` コマンド／UI 接続、圧縮済み `.srr.zst` のインデックス化、実サーバー、他 OS のネイティブライブラリ動作は未実装・未検証です。サーバー不要テストをもって一般提供やサポートティアは主張しません。

Phase 8 の第十一段として、`recording.share` に共有ディレクトリ経由の記録受け渡しコアを追加しました。固定名 `shared-recordings.txt` に `version` / `server` / `generated` / `count` と `<fileName> <size> <sha256>` を書き出し、厳密 UTF-8・固定行順で読み戻してファイル名、サイズ、ダイジェスト、重複を検証します。上限は 1024 エントリ、1 ファイル 64 MiB、1 回の取り込み 256 MiB です。取り込みは全エントリを検証・ステージしてから上書きしない atomic move で公開し、途中で失敗すれば公開済みファイルと一時ファイルを best-effort で取り消します。10 件の追加テスト（当時合計 475 件）で検証しました。ネットワーク転送、認証、暗号化、自動同期、記録フロー／コマンド／UI 接続、実サーバーは未実装・未検証です。サーバー不要テストをもって一般提供やサポートティアは主張しません。

全パイプライン統合検証の第一段として、決定論的 `.srr` fixture から `EventRecorder` → `RecordingSession` / `RecordingBuffer` → `RecordingStorage` → `ReplayFileLoader` → `ReplaySession` / `ReplayTimeline` → `ReplayStateProjector` → 実 planner → fake `ReplayPlaybackTarget` までをサーバー不要で通し、`ReplayService` の自然終了と破損ファイルの失敗閉じも確認しました。4 件の追加テストと全体ビルド（479 件、0 failures / 0 errors / 0 skipped）で検証しています。詳細は [全パイプライン統合検証設計](FULL_PIPELINE_INTEGRATION_DESIGN.md) を参照してください。実 Paper、Bukkit mock、ブラウザ、E2E、フル統合スイート、in-game コマンド、実サーバー CI、サポートティアは未検証です。

Phase 2 のプレイヤー連続移動第一段として、`PLAYER_MOVE` イベントの記録境界、時刻索引、直前／直後サンプルによる座標・pitch の線形補間と yaw の最短角補間を [プレイヤー連続移動設計](PHASE2_PLAYER_MOVEMENT_DESIGN.md) に定義し、`ReplaySession.stateAt` から補間済み姿勢を返すところまでをサーバー不要で接続しました。第二段として `recording.movement-enabled`（既定 false）と `recording.movement-interval-ticks`（既定 5、1〜20）を追加し、`PlayerMoveThrottle` の UUID 単位の間引きと `RecordingListener.onPlayerMove` の値変換接続を実装しました。不正サンプルは個別に除外し、1 プレイヤー 2048 件・全体 16,384 件の上限で古いサンプルを破棄します。8 件の新規テスト（専用実行 23 件、全体ビルド 495 件、0 failures / 0 errors / 0 skipped）で検証しています。実サーバー上での `PlayerMoveEvent` 発火、補間姿勢の実ワールド適用、E2E、フル統合スイート、サポートティアは未検証です。

Phase 2 の初期地形第二段として、`recording.terrain-enabled`（既定 true）と
`recording.terrain-radius`（既定 4、1〜4）を追加し、第一段の 8×8・最大 64 ブロックという
記録形式 v1 契約を維持したまま取得範囲を設定できるようにしました。サーバー不要の
`TerrainPatchSettings` が決定的な床面座標を計算し、範囲外座標と非有限起点を除外します。
初期地形を無効にすると、そこから導くコンテナ要約と看板行も記録しません。
6 件の新規テスト（専用実行 21 件、全体ビルド 501 件、0 failures / 0 errors / 0 skipped）で
検証しています。実 Paper / Bukkit mock での取得、専用ワールドへの実適用、E2E、
フル統合スイート、in-game コマンド、実サーバー CI、サポートティアは未検証です。
詳細は [初期地形設定・取得境界設計](PHASE2_INITIAL_TERRAIN_CONFIG_DESIGN.md) を参照してください。

Phase 2 のエンティティ連続移動第一段として、`ENTITY_MOVE` イベントの記録境界、UUID 単位の時刻索引、直前／直後サンプルによる座標・pitch の線形補間と yaw の最短角補間を [エンティティ姿勢再生設計](PHASE2_ENTITY_PLAYBACK_DESIGN.md) に定義し、`ReplaySession.stateAt` から補間済みエンティティ姿勢を返すところまでをサーバー不要で接続しました。第二段として `recording.entity-movement-enabled`（既定 false）と `recording.entity-movement-interval-ticks`（既定 10、1〜20）を追加し、Paper `EntityMoveEvent` の `MONITOR` 接続と UUID 単位の間引きを実装しました。スナップショットに存在しない UUID は追加しません。9 件の新規テスト（専用実行 49 件、全体ビルド 504 件、0 failures / 0 errors / 0 skipped）で検証しています。実サーバー上での `EntityMoveEvent` 発火、補間姿勢の実ワールド適用、Bukkit mock、ブラウザ、E2E、フル統合スイート、in-game コマンド、実サーバー CI、サポートティアは未検証です。

フェーズをまたぐ機能を一度に実装しません。各フェーズの設計、実装、テスト、検証、ドキュメント更新を完了してから次へ進みます。
未実装機能を「利用可能」とドキュメントに記載しません。
