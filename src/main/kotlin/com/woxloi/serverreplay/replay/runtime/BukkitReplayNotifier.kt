package com.woxloi.serverreplay.replay.runtime

import org.bukkit.plugin.java.JavaPlugin

/** 開始後の結果を、オンラインなら発行プレイヤーへ、それ以外はコンソールへ届ける。 */
class BukkitReplayNotifier(private val plugin: JavaPlugin) : ReplayNotifier {

    override fun notify(initiator: ReplayInitiator, message: String) {
        val player = initiator.playerId?.let { plugin.server.getPlayer(it) }
        if (player != null) {
            player.sendMessage(message)
        } else {
            plugin.logger.info(message)
        }
    }
}
