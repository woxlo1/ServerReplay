# Developer API

## 目的

外部プラグインが ServerReplay の内部ソースを変更せずに、記録へ情報を提供できるようにします。

## 現状（コアとプラグイン接続）

Phase 7 として、`com.woxloi.serverreplay.api` に公開契約と不変値を追加し、
`ServerReplay` のライフサイクルへ `ApiModule` を接続しました。
API バージョンは `ApiVersion.CURRENT = 1.0.0` です。

```kotlin
import com.woxloi.serverreplay.api.CustomEvent
import com.woxloi.serverreplay.api.CustomEventStatus
import com.woxloi.serverreplay.api.ServerReplayApiProvider

val api = ServerReplayApiProvider.get()
val event = CustomEvent.of(
    pluginId = "example.plugin",
    type = "TREASURE_FOUND",
    world = "world",
    fields = mapOf("score" to "10"),
)
when (api.recordCustomEvent(event).status) {
    CustomEventStatus.ACCEPTED -> { /* 記録された */ }
    CustomEventStatus.DROPPED -> { /* 容量超過で破棄された */ }
    CustomEventStatus.UNAVAILABLE -> { /* 記録が停止中、またはセッションが無い */ }
    CustomEventStatus.REJECTED -> { /* 入力が不正 */ }
}
```

プラグイン有効時に `ApiModule` が API を一度だけインストールし、無効化時に解除します。
二重インストールは失敗として扱い、既存の実装を壊しません。記録中にセッションがあれば
`ACCEPTED` または `DROPPED` を返し、それ以外は `UNAVAILABLE` を返します。
ただし検証はサーバー不要テストとビルドのみであり、実サーバーや他プラグインからの
実際の呼び出しは未検証です。

| 公開要素 | 内容 |
|---|---|
| `ServerReplayApi` | `version` / `isRecording` / `recordCustomEvent` |
| `CustomEvent` | 検証済みの入力値。生成時にマップをコピー |
| `CustomEventAck` / `CustomEventStatus` / `CustomEventRejection` | 例外本文を含まない結果コード |
| `ServerReplayApiProvider` | 外部プラグイン向けの取得口 |
| `UnavailableServerReplayApi` | 未インストール時とプラグイン停止後の fail-closed 実装 |
| `ApiModule` | `ServerReplay` の初期化・停止に合わせてインストール／解除する内部モジュール |

入力制限と内部形式への変換は [Phase 7 Developer API 設計](PHASE7_DEVELOPER_API_DESIGN.md) を参照してください。

## 今後の API 領域

| 領域 | 内容 | 状態 |
|---|---|---|
| カスタムイベント記録 | 外部プラグイン固有のイベントをタイムラインへ追加 | コアとプラグイン接続済み（サーバー不要テストのみ） |
| カスタム Entity データ | エンティティに付加的な状態を記録 | 未実装 |
| カスタムタイムライントラック | 専用のトラックを追加 | 未実装 |
| カスタム Inspector | 独自の状態表示を追加 | 未実装 |
| カスタム Breakpoint | 条件付きブックマークを追加 | 未実装 |
| カスタム解析 | 記録データから独自統計を生成 | 未実装 |
| カスタムメタデータ | 記録に任意のメタデータを付与 | 未実装 |
| ライフサイクルイベント | 記録開始・停止・保存の通知 | 未実装 |
| インポート / エクスポート | 記録の入出力 | 未実装 |

## 設計方針

- 実装クラスを直接公開せず、インターフェースと不変の値オブジェクトを公開する。
- バージョンを明示し、互換性を壊す変更はメジャーバージョンで行う。
- 外部プラグインがサーバーのメインスレッドを長時間占有しない設計にする。
- API の利用例は、実装と同時に日本語でドキュメント化する。
- 二重インストールを拒否し、未インストール時は利用不可を返す（fail closed）。
- インストールと解除は本体だけが行い、解除は同一インスタンスだけに効かせる。
