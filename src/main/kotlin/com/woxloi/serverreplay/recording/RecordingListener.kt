package com.woxloi.serverreplay.recording

import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent

/**
 * Bukkit のイベントを受け取り、[EventRecorder] を通じて記録するリスナー。
 *
 * ライブな Bukkit オブジェクトはここで文字列と整数へ変換し、
 * バッファや将来の保存処理へは渡さない。ハンドラは main スレッドで動作する。
 */
class RecordingListener(private val recorder: EventRecorder) : Listener {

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
