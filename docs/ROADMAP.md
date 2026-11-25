# ロードマップ

| フェーズ | 内容 | 状態 |
|---|---|---|
| Phase 0 — Project Foundation | Gradle / Kotlin / Paper、メインクラス、モジュール、設定、ログ、Prefix、CI、ドキュメント、テスト環境 | **実装済み** |
| Phase 1 — Recording Foundation | 記録エンジン、イベント取得、スナップショット、バッファ、ストレージ、バイナリ形式、圧縮 | 初期スライス実装済み（全体は継続中） |
| Phase 2 — Basic Replay | プレイヤー / エンティティ / ブロック再生、タイムライン、再生制御、セッション | サーバー不要コアと Bukkit 接続を実装済み（タイムライン / 再生カーソル / スナップショット索引 / 再生セッション / 状態投影 / パス検証 / 再生駆動 / service / コマンド）。Paper 1.21.8 スモークで status/log 操作を確認。実再生は未実装 |
| Phase 3 — Debugger | イベントタイムライン、Inspector、Event Trace、Breakpoint、タイムトラベルデバッグ | 未実装 |
| Phase 4 — World Reconstruction | ワールド状態、ブロック・エンティティ再構築、隔離環境 | 未実装 |
| Phase 5 — Analytics | プレイヤー / コンバット / エンティティ統計、ヒートマップ、高度検索 | 未実装 |
| Phase 6 — Advanced Replay | カメラスタジオ、シネマティック再生、比較、エクスポート / インポート | 未実装 |
| Phase 7 — Developer API | 公開 API、拡張機構、外部連携、API ドキュメント | 未実装 |
| Phase 8 — Advanced Infrastructure | マルチサーバー、高度ストレージ、記録最適化、大規模記録 | 未実装 |

## 現在の焦点

Phase 2 のサーバー不要コアと Bukkit 側の接続（再生 service、スケジューラ境界、モジュール、`/sr replay`）を実装し、fake scheduler によるサーバー不要テストで検証しました。Paper 1.21.8 build 60 では `replay.enabled: true`、権限付きコマンド、停止時のタスク解除、不正パス拒否、ワールド非改変を確認済みです。次の段階はプレイヤー / エンティティ / ブロックの実再生です。status/log スモークをもって一般提供は主張しません。

フェーズをまたぐ機能を一度に実装しません。各フェーズの設計、実装、テスト、検証、ドキュメント更新を完了してから次へ進みます。
未実装機能を「利用可能」とドキュメントに記載しません。
