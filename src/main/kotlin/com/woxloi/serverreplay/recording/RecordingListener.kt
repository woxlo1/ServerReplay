@file:Suppress("DEPRECATION")

package com.woxloi.serverreplay.recording

import com.woxloi.serverreplay.core.ConsoleMessages
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.player.AsyncPlayerChatEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.plugin.java.JavaPlugin

/**
 * Bukkit のイベントを受け取り、[EventRecorder] を通じて記録するリスナー。
 *
 * ライブな Bukkit オブジェクトはここで文字列と整数へ変換し、
 * バッファや将来の保存処理へは渡さない。ブロックと参加・退出は main スレッドで動作する。
 * チャットは非同期イベントのため、値だけを main スレッドへ渡してから記録する。
 */
class RecordingListener(
    private val recorder: EventRecorder,
    private val plugin: JavaPlugin,
    private val chatRecordingEnabled: Boolean,
) : Listener {

    @EventHandler(priority = EventPriority.MONITOR)
    fun onPlayerJoin(event: PlayerJoinEvent) {
        val player = event.player
        recorder.playerJoin(player.name, player.world.name)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onPlayerQuit(event: PlayerQuitEvent) {
        val player = event.player
        recorder.playerQuit(player.name, player.world.name)
    }

    @Suppress("DEPRECATION")
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onPlayerChat(event: AsyncPlayerChatEvent) {
        if (!chatRecordingEnabled) return

        // 非同期ハンドラでは Bukkit オブジェクトを保持せず、不変な文字列だけを移送する。
        val playerName = event.player.name
        val worldName = event.player.world.name
        val message = event.message
        try {
            plugin.server.scheduler.runTask(plugin, Runnable {
                try {
                    recorder.playerChat(playerName, worldName, message)
                } catch (e: IllegalArgumentException) {
                    plugin.logger.warning(
                        ConsoleMessages.chatRecordingRejected(
                            e.message ?: ConsoleMessages.chatRecordingRejectedReason(),
                        ),
                    )
                }
            })
        } catch (e: RuntimeException) {
            plugin.logger.warning(
                ConsoleMessages.chatRecordingRejected(
                    e.message ?: ConsoleMessages.chatRecordingRejectedReason(),
                ),
            )
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onBlockBreak(event: BlockBreakEvent) {
        val block = event.block
        recorder.blockBreak(
            event.player.name,
            block.world.name,
            block.blockData.material.name,
            block.x,
            block.y,
            block.z,
        )
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onBlockPlace(event: BlockPlaceEvent) {
        val block = event.block
        recorder.blockPlace(
            event.player.name,
            block.world.name,
            block.blockData.material.name,
            block.x,
            block.y,
            block.z,
        )
    }
}
