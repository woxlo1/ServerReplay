package com.woxloi.serverreplay.replay.runtime

import java.util.UUID

/** リプレイ開始の発行者。Bukkit 型を持たず、プレイヤー ID だけを保持する。 */
data class ReplayInitiator(val playerId: UUID?) {

    /** プレイヤーが発行した開始か。 */
    val isPlayer: Boolean get() = playerId != null

    companion object {
        /** コンソールなど、移動対象のプレイヤーがいない発行者。 */
        val CONSOLE: ReplayInitiator = ReplayInitiator(null)
    }
}

/** 読み込み完了後の結果を発行者へ届ける境界。Bukkit 側の送信処理は adapter が実装する。 */
fun interface ReplayNotifier {
    fun notify(initiator: ReplayInitiator, message: String)

    companion object {
        /** サーバー不要テストや、通知先を持たない呼び出しで使う既定実装。 */
        val NO_OP: ReplayNotifier = ReplayNotifier { _, _ -> }
    }
}
