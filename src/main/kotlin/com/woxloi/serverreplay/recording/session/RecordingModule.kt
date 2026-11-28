package com.woxloi.serverreplay.recording.session

import com.woxloi.serverreplay.recording.snapshot.BukkitSnapshotSource
import com.woxloi.serverreplay.recording.snapshot.SnapshotRecorder
import com.woxloi.serverreplay.recording.snapshot.SnapshotTask
import com.woxloi.serverreplay.recording.snapshot.TerrainPatchSettings
import com.woxloi.serverreplay.core.config.ConfigManager
import com.woxloi.serverreplay.core.message.ConsoleMessages
import com.woxloi.serverreplay.core.module.ModuleInitializationException
import com.woxloi.serverreplay.core.module.PluginLogger
import com.woxloi.serverreplay.core.module.ServerReplayModule
import com.woxloi.serverreplay.recording.storage.RecordingFlusher
import com.woxloi.serverreplay.recording.storage.RecordingStorage
import java.io.File
import org.bukkit.event.HandlerList
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.scheduler.BukkitTask

/**
 * 設定に応じて記録セッション、イベントリスナー、ファイル保存を開始・停止するモジュール。
 *
 * `recording.enabled` が false の場合は何も登録しない。
 * `recording.storage-enabled` が true の場合のみ、バッファを非同期でディスクへ書き出す。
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
    private var storage: RecordingStorage? = null
    private var flusher: RecordingFlusher? = null
    private var storageTask: BukkitTask? = null
    private var savedEvents = 0L
    private val storageLock = Any()

    override fun initialize() {
        val config = configManager.current()
            ?: throw ModuleInitializationException("記録設定が読み込まれていません。")

        if (!config.recordingEnabled) {
            logger.info(ConsoleMessages.recordingDisabled())
            return
        }

        val newManager = RecordingManager(config.recordingBufferCapacity)
        val session = newManager.start(SESSION_ID)
        val newListener = RecordingListener(
            EventRecorder(session),
            plugin,
            config.chatRecordingEnabled,
            config.movementRecordingEnabled,
            config.movementIntervalTicks,
            config.entityMovementEnabled,
            config.entityMovementIntervalTicks,
        )
        plugin.server.pluginManager.registerEvents(newListener, plugin)

        val terrainSettings = TerrainPatchSettings(
            enabled = config.terrainRecordingEnabled,
            radius = config.terrainRadius,
        )
        val snapshotTask = SnapshotTask(
            BukkitSnapshotSource(plugin.server, terrainSettings),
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
        logger.info(ConsoleMessages.chatRecordingConfigured(config.chatRecordingEnabled))
        logger.info(
            ConsoleMessages.movementRecordingConfigured(
                config.movementRecordingEnabled,
                config.movementIntervalTicks,
            ),
        )
        logger.info(
            ConsoleMessages.terrainRecordingConfigured(
                config.terrainRecordingEnabled,
                config.terrainRadius,
            ),
        )
        logger.info(
            ConsoleMessages.entityMovementRecordingConfigured(
                config.entityMovementEnabled,
                config.entityMovementIntervalTicks,
            ),
        )

        if (config.storageEnabled) {
            startStorage(session)
        } else {
            logger.info(ConsoleMessages.recordingStorageDisabled())
        }
    }

    /** 現在の記録セッション。記録が無効、または停止済みなら null。 */
    internal fun activeSession(): RecordingSession? = manager?.get(SESSION_ID)

    internal fun isRecordingActive(): Boolean =
        activeSession()?.state == RecordingState.RECORDING

    override fun shutdown() {
        val activeManager = manager ?: return

        task?.cancel()
        listener?.let { HandlerList.unregisterAll(it) }
        storageTask?.cancel()
        flushStorage(close = true)
        activeManager.ids().forEach { id -> activeManager.stop(id) }

        task = null
        listener = null
        manager = null
        storage = null
        flusher = null
        storageTask = null
        logger.info(ConsoleMessages.snapshotCaptureStopped())
        logger.info(ConsoleMessages.recordingStopped())
    }

    private fun startStorage(session: RecordingSession) {
        val directory = File(plugin.dataFolder, RECORD_DIRECTORY)
        val newStorage = RecordingStorage(directory, SESSION_ID)
        newStorage.start(System.nanoTime())
        storage = newStorage
        flusher = RecordingFlusher(session.buffer(), newStorage)
        savedEvents = 0L

        storageTask = plugin.server.scheduler.runTaskTimerAsynchronously(
            plugin,
            Runnable { flushStorage(close = false) },
            STORAGE_FLUSH_INTERVAL_TICKS,
            STORAGE_FLUSH_INTERVAL_TICKS,
        )
        logger.info(ConsoleMessages.recordingStorageStarted(newStorage.completedFile().toString()))
    }

    /** バッファを排水し、停止時にはファイルを完成させる。ログは日本語で出す。 */
    private fun flushStorage(close: Boolean) {
        val activeFlusher = flusher ?: return
        val activeStorage = storage ?: return

        synchronized(storageLock) {
            try {
                val written = activeFlusher.flush()
                savedEvents += written
                if (written > 0 && !close) {
                    logger.debug(ConsoleMessages.recordingStorageFlushed(activeStorage.completedFile().toString(), written))
                }
                if (close) {
                    activeStorage.close()
                    logger.info(ConsoleMessages.recordingStorageSaved(activeStorage.completedFile().toString(), savedEvents))
                }
            } catch (e: Exception) {
                val reason = e.message ?: e::class.java.simpleName
                logger.warning(ConsoleMessages.recordingStorageFailed(reason))
            }
        }
    }

    private companion object {
        const val SESSION_ID = "server"
        const val RECORD_DIRECTORY = "records"

        /** 10 秒ごとにバッファをフラッシュする。 */
        const val STORAGE_FLUSH_INTERVAL_TICKS = 200L
    }
}
