package com.woxloi.serverreplay.recording

import com.woxloi.serverreplay.core.ConfigManager
import com.woxloi.serverreplay.core.ConsoleMessages
import com.woxloi.serverreplay.core.ModuleInitializationException
import com.woxloi.serverreplay.core.PluginLogger
import com.woxloi.serverreplay.core.ServerReplayModule
import org.bukkit.event.HandlerList
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.scheduler.BukkitTask

/**
 * 設定に応じて記録セッションとイベントリスナーを開始・停止するモジュール。
 *
 * `recording.enabled` が false の場合は何も登録しない。
 * 記録データはメモリ上のバッファに留まり、ディスクには保存しない。
 */
class RecordingModule(
    private val plugin: JavaPlugin,
    private val configManager: ConfigManager,
    private val logger: PluginLogger,
) : ServerReplayModule {

    override val name = "recording"

    private var manager: RecordingManager? = null
    private var listener: RecordingListener? = null
    private var task: BukkitTask? = null

    override fun initialize() {
        val config = configManager.current()
            ?: throw ModuleInitializationException("記録設定が読み込まれていません。")

        if (!config.recordingEnabled) {
            logger.info(ConsoleMessages.recordingDisabled())
            return
        }

        val newManager = RecordingManager(config.recordingBufferCapacity)
        val session = newManager.start(SESSION_ID)
        val newListener = RecordingListener(EventRecorder(session))
        plugin.server.pluginManager.registerEvents(newListener, plugin)

        val snapshotTask = SnapshotTask(
            BukkitSnapshotSource(plugin.server),
            SnapshotRecorder(session),
        )
        val taskHandle = snapshotTask.runTaskTimer(
            plugin,
            config.snapshotIntervalTicks.toLong(),
            config.snapshotIntervalTicks.toLong(),
        )

        manager = newManager
        listener = newListener
        task = taskHandle
        logger.info(ConsoleMessages.recordingStarted(config.recordingBufferCapacity))
        logger.info(ConsoleMessages.snapshotCaptureStarted(config.snapshotIntervalTicks))
    }

    override fun shutdown() {
        val activeManager = manager ?: return

        task?.cancel()
        listener?.let { HandlerList.unregisterAll(it) }
        activeManager.ids().forEach { id -> activeManager.stop(id) }
        task = null
        listener = null
        manager = null
        logger.info(ConsoleMessages.snapshotCaptureStopped())
        logger.info(ConsoleMessages.recordingStopped())
    }

    private companion object {
        const val SESSION_ID = "server"
    }
}
