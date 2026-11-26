# Phase 2 チャット記録・再生設計（第一段）

## 目的

チャット／コンテナ／ブロック NBT の第一段として、プレイヤーのチャット本文を opt-in で
記録し、リプレイ専用ワールドへいるプレイヤーへフレームごとに表示する契約を定義する。
ここではコンテナ内容、ブロック NBT、チャンネル、整形コード、ログへの書き出しは扱わない。

## 基本方針

- チャット本文はプライバシーに関わるため `recording.chat-enabled: true` のときだけ記録する。
  既定値は `false` で、設定が無い場合も必ず `false` として扱う。
- `AsyncPlayerChatEvent` は非同期で届くため、ハンドラでは不変な文字列だけを取り出し、
  Bukkit スケジューラ経由で main スレッドへ戻してから `EventRecorder` を呼ぶ。
- 公開 Bukkit API だけを使い、NMS、サーバー内部、パケット、チャンネル API には触れない。
- 書き込み先は記録済みの `SNAPSHOT` が示すワールド名と一致するチャットだけに限定し、
  表示先は `ReplayWorldId` が指すリプレイ専用ワールドだけとする。
- 発言者名、ワールド名、本文は空白・制御文字・上限長を検証する。不正値は 1 件でも
  記録時点で拒否し、再生時にもプランナーと adapter の二重検証で拒否する。
- 再生はフレームに含まれる `PLAYER_CHAT` イベントだけを対象とし、累積表示はしない。
  `seek` では過去のチャットを再表示しない。
- adapter は送信前に全件を検証し、送信中の失敗は取り消せないため、その時点で再生を
  失敗として専用ワールドを清掃する。

## 記録形式との互換性

`RecordingFormat.VERSION` は `1` のまま変更しない。チャットは既存の `RecordingEvent` に
次の種別とフィールドを追加するだけであり、旧 `.srr` の読み込みには影響しない。

| 項目 | 値 |
|---|---|
| `type` | `PLAYER_CHAT` |
| `world` | 発言時のワールド名 |
| `fields.player` | 発言者名（1..64 文字、制御文字なし） |
| `fields.message` | 本文（1..256 文字、制御文字なし） |

余分なフィールド、欠落フィールド、空文字、制御文字、上限超過は再生側で拒否する。
記録側では `EventRecorder.playerChat` が同じ基準で例外を投げ、リスナーは日本語の
コンソール警告を出してイベントを破棄する。

## 再生計画

`ReplayChatPlaybackPlanner.plan(events, world)` は server-free で次を行う。

- `PLAYER_CHAT` で `event.world` が投影状態のワールドと一致するイベントだけを対象にする。
- 対象イベントは連番順に `ReplayChatMessage` へ変換する。
- 1 フレームの上限は 32 件で、超過すると全体を失敗とする。
- 1 件でも不正なら `Failure` を返し、service は 1 件も target へ渡さず再生を失敗とする。

`ReplayPlaybackTarget.applyChat` は既定で no-op であり、既存 adapter の動作を変えない。
`BukkitReplayPlaybackTarget.applyChat` は `Messages.replayChatLine` で日本語の表示行を作り、
`World.getPlayers()` と `Player.sendMessage(String)` だけを使って専用ワールド内の
プレイヤーへ送る。送信済みメッセージを取り消す手段はないため、部分的送信 failures は
クリーンアップ対象として扱う。

## 対象外

- チャット整形、Minimessage / カラーコードの解釈、チャンネル、返信、クリックイベント。
- コンテナ内容、ブロック NBT、ブロックエンティティ、アイテムの表示。
- 発言者ごとの権限、ミュート、ログファイルへのチャット書き出し。
- 連続的なプレイヤー／エンティティ移動、AI、全ワールド再構築。
- Paper 実サーバー、Bukkit mock、ブラウザ、E2E、フル統合スイート、in-game コマンドによる検証。
- 一般提供、サポートティア、バージョン互換性の主張。

## 検証

Paper スモークは別段階とし、ここではサーバー不要テストのみを実行した。

- `& 'C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii\gradlew.bat' test --rerun-tasks --console=plain --no-daemon`
  → `BUILD SUCCESSFUL in 25s`、`TESTS=216 FAILURES=0 ERRORS=0 SKIPPED=0 XML_FILES=37`。
- 追加したサーバー不要テストは 10 件（設定 1、記録 2、再生プランナー 5、service 2）。
- `& 'C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii\gradlew.bat' build --console=plain --no-daemon`
  → `BUILD SUCCESSFUL in 6s`（`verifyJarContents` と `check` を含む）。
- `git diff --check` → 差分警告なし。

実行時刻は 2026-11-26。Windows の非 ASCII パス問題を避けるため、Gradle は
`C:\Users\satos\AppData\Local\Temp\opencode\sr-ascii` の junction 経由で実行した。
実サーバー、Bukkit mock、ブラウザ、E2E、フル統合スイート、in-game コマンドは未実施である。
