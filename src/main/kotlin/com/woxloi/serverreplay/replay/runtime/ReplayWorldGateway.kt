package com.woxloi.serverreplay.replay.runtime

import com.woxloi.serverreplay.replay.model.ReplayWorldId
import java.util.UUID

/** 専用ワールド操作の結果。失敗時には日本語の理由を保持する。 */
sealed class ReplayWorldResult {
    data object Success : ReplayWorldResult()

    data class Failure(val reason: String) : ReplayWorldResult()
}

/**
 * リプレイ専用ワールドを管理する port。
 *
 * Bukkit や Multiverse-Core の型を一切含めない。Bukkit adapter と
 * サーバー不要テストの fake が同じ契約を実装できるようにする。
 */
interface ReplayWorldGateway {
    /** 専用ワールド機能を利用できるか。利用できない場合は開始を失敗閉じする。 */
    fun isAvailable(): Boolean

    /** ワールドを作成する。既存ワールドやフォルダーがある場合は失敗する。 */
    fun create(id: ReplayWorldId): ReplayWorldResult

    /** 参加者を専用ワールドへ移動し、元の位置を記録する。 */
    fun enter(id: ReplayWorldId, participants: List<UUID>): ReplayWorldResult

    /** 記録した参加者を元の位置へ戻す。 */
    fun exit(id: ReplayWorldId): ReplayWorldResult

    /** 専用ワールドを削除する。 */
    fun delete(id: ReplayWorldId): ReplayWorldResult
}

/** Multiverse-Core が使えない環境や、専用ワールド無効時の既定実装。 */
object NoOpReplayWorldGateway : ReplayWorldGateway {
    private const val UNAVAILABLE = "リプレイ専用ワールドを利用できません。"

    override fun isAvailable(): Boolean = false

    override fun create(id: ReplayWorldId): ReplayWorldResult = ReplayWorldResult.Failure(UNAVAILABLE)

    override fun enter(id: ReplayWorldId, participants: List<UUID>): ReplayWorldResult =
        ReplayWorldResult.Failure(UNAVAILABLE)

    override fun exit(id: ReplayWorldId): ReplayWorldResult = ReplayWorldResult.Failure(UNAVAILABLE)

    override fun delete(id: ReplayWorldId): ReplayWorldResult = ReplayWorldResult.Failure(UNAVAILABLE)
}
