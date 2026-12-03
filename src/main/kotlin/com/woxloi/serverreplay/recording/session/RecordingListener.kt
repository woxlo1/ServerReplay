@file:Suppress("DEPRECATION")

package com.woxloi.serverreplay.recording.session

import com.woxloi.serverreplay.recording.movement.PlayerMoveThrottle
import com.woxloi.serverreplay.recording.snapshot.BukkitContainerItemMetaCapture
import com.woxloi.serverreplay.recording.snapshot.ContainerItemSnapshot
import com.woxloi.serverreplay.recording.snapshot.ContainerSnapshot
import com.woxloi.serverreplay.core.message.ConsoleMessages
import io.papermc.paper.event.entity.EntityMoveEvent
import org.bukkit.block.Container
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryCloseEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.event.player.AsyncPlayerChatEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.inventory.Inventory
import org.bukkit.plugin.java.JavaPlugin

/** 単調時計から導く間引き単位。Bukkit のサーバー tick とは同期しない。 */
private const val NANOS_PER_MOVEMENT_TICK = 50_000_000L

/**
 * Bukkit のイベントを受け取り、[EventRecorder] を通じて記録するリスナー。
 *
 * ライブな Bukkit オブジェクトはここで文字列と整数へ変換し、
 * バッファや将来の保存処理へは渡さない。ブロック、コンテナ、参加・退出は main スレッドで動作する。
 * チャットは非同期イベントのため、値だけを main スレッドへ渡してから記録する。
 * コンテナはクリック／ドラッグの既定操作後に内容を読むため、次の tick へ移送する。
 * プレイヤー移動とエンティティ移動は有効時だけ単調時計で間引きし、位置と回転を数値へ変換してから記録する。
 * エンティティ移動は Paper の `EntityMoveEvent` にのみ接続し、プレイヤーは重複を避けるため対象外とする。
 */
class RecordingListener(
    private val recorder: EventRecorder,
    private val plugin: JavaPlugin,
    private val chatRecordingEnabled: Boolean,
    private val movementRecordingEnabled: Boolean,
    private val movementIntervalTicks: Int,
    private val entityMovementEnabled: Boolean,
    private val entityMovementIntervalTicks: Int,
) : Listener {

    private val movementThrottle = PlayerMoveThrottle(movementIntervalTicks)
    private val entityMoveThrottle = PlayerMoveThrottle(entityMovementIntervalTicks)

    @EventHandler(priority = EventPriority.MONITOR)
    fun onPlayerJoin(event: PlayerJoinEvent) {
        val player = event.player
        recorder.playerJoin(player.name, player.world.name)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onPlayerQuit(event: PlayerQuitEvent) {
        val player = event.player
        recorder.playerQuit(player.name, player.world.name)
        movementThrottle.forget(player.uniqueId.toString())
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
    fun onPlayerMove(event: PlayerMoveEvent) {
        if (!movementRecordingEnabled) return

        val player = event.player
        try {
            // ライブな Bukkit オブジェクトはここで文字列・数値へ変換し、記録側へ渡さない。
            val uuid = player.uniqueId.toString()
            val tick = Math.floorDiv(System.nanoTime(), NANOS_PER_MOVEMENT_TICK)
            if (!movementThrottle.shouldRecord(uuid, tick)) return

            val location = player.location
            val worldName = player.world.name
            recorder.playerMove(
                player.name,
                worldName,
                uuid,
                location.x,
                location.y,
                location.z,
                location.yaw,
                location.pitch,
            )
        } catch (e: IllegalArgumentException) {
            logMovementRejection(e)
        } catch (e: RuntimeException) {
            logMovementRejection(e)
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onEntityMove(event: EntityMoveEvent) {
        if (!entityMovementEnabled) return
        if (event.entity is Player) return

        val entity = event.entity
        try {
            // ライブな Bukkit オブジェクトはここで文字列・数値へ変換し、記録側へ渡さない。
            val uuid = entity.uniqueId.toString()
            val tick = Math.floorDiv(System.nanoTime(), NANOS_PER_MOVEMENT_TICK)
            if (!entityMoveThrottle.shouldRecord(uuid, tick)) return

            val location = event.to
            recorder.entityMove(
                entity.world.name,
                uuid,
                entity.type.name,
                location.x,
                location.y,
                location.z,
                location.yaw,
                location.pitch,
            )
        } catch (e: IllegalArgumentException) {
            logEntityMovementRejection(e)
        } catch (e: RuntimeException) {
            logEntityMovementRejection(e)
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

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onInventoryClick(event: InventoryClickEvent) {
        // InventoryClickEvent は既定操作の前に発火するため、次の tick で確定後の内容を読む。
        scheduleContainerCapture(event.view.topInventory, event.whoClicked.name)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onInventoryDrag(event: InventoryDragEvent) {
        scheduleContainerCapture(event.view.topInventory, event.whoClicked.name)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onInventoryClose(event: InventoryCloseEvent) {
        captureContainer(event.view.topInventory, event.player.name)
    }

    private fun scheduleContainerCapture(inventory: Inventory, playerName: String) {
        try {
            plugin.server.scheduler.runTask(plugin, Runnable {
                captureContainer(inventory, playerName)
            })
        } catch (e: RuntimeException) {
            logContainerRejection(e)
        }
    }

    private fun captureContainer(inventory: Inventory, playerName: String) {
        try {
            val holder = inventory.holder as? Container ?: return
            val block = holder.block
            recorder.containerChange(
                playerName,
                block.world.name,
                block.type.name,
                block.x,
                block.y,
                block.z,
                containerItems(inventory),
            )
        } catch (e: IllegalArgumentException) {
            logContainerRejection(e)
        } catch (e: RuntimeException) {
            logContainerRejection(e)
        } catch (e: LinkageError) {
            logContainerRejection(e)
        }
    }

    private fun containerItems(inventory: Inventory): List<ContainerItemSnapshot> {
        val items = ArrayList<ContainerItemSnapshot>()
        val slots = minOf(inventory.size, ContainerSnapshot.MAX_ITEMS_PER_CONTAINER)
        for (slot in 0 until slots) {
            val stack = inventory.getItem(slot) ?: continue
            val material = stack.type ?: continue
            if (!material.isItem) continue
            val amount = stack.amount
            if (amount !in 1..ContainerItemSnapshot.MAX_AMOUNT) continue
            val meta = BukkitContainerItemMetaCapture.capture(stack)
            items += ContainerItemSnapshot(slot, material.name, amount, meta)
        }
        return items
    }

    private fun logContainerRejection(error: Throwable) {
        plugin.logger.warning(
            ConsoleMessages.containerRecordingRejected(
                error.message ?: ConsoleMessages.containerRecordingRejectedReason(),
            ),
        )
    }

    private fun logMovementRejection(error: Throwable) {
        plugin.logger.warning(
            ConsoleMessages.movementRecordingRejected(
                error.message ?: ConsoleMessages.movementRecordingRejectedReason(),
            ),
        )
    }

    private fun logEntityMovementRejection(error: Throwable) {
        plugin.logger.warning(
            ConsoleMessages.entityMovementRecordingRejected(
                error.message ?: ConsoleMessages.entityMovementRecordingRejectedReason(),
            ),
        )
    }
}
