package com.woxloi.serverreplay

import com.woxloi.serverreplay.api.ApiModule
import com.woxloi.serverreplay.command.CommandModule
import com.woxloi.serverreplay.command.debug.ReplayFileDebugSessionSource
import com.woxloi.serverreplay.command.export.ReplayFileCameraSessionSource
import com.woxloi.serverreplay.command.export.ReplayFileCinematicExportTarget
import com.woxloi.serverreplay.command.list.DirectoryRecordingCatalogSource
import com.woxloi.serverreplay.command.stats.ReplayFileAnalyticsSessionSource
import com.woxloi.serverreplay.core.config.ConfigManager
import com.woxloi.serverreplay.core.config.ConfigurationModule
import com.woxloi.serverreplay.core.message.ConsoleMessages
import com.woxloi.serverreplay.core.module.ModuleManager
import com.woxloi.serverreplay.core.module.PluginLogger
import com.woxloi.serverreplay.recording.session.RecordingModule
import com.woxloi.serverreplay.replay.runtime.BukkitReplayNotifier
import com.woxloi.serverreplay.replay.runtime.BukkitReplayPlaybackTarget
import com.woxloi.serverreplay.replay.runtime.BukkitReplayScheduler
import com.woxloi.serverreplay.replay.runtime.MultiverseReplayWorldGateway
import com.woxloi.serverreplay.replay.runtime.ReplayModule
import com.woxloi.serverreplay.replay.runtime.ReplayService
import java.io.File
import java.util.concurrent.TimeUnit
import org.bukkit.plugin.java.JavaPlugin

/**
 * ServerReplay のエントリーポイント。
 *
 * ライフサイクル・モジュール・設定・コマンドに加え、設定で有効な場合は
 * 記録セッションとリプレイ service を接続する。専用ワールドが有効な場合は
 * 記録されたブロック変更だけをその専用ワールドへ適用する。
 * 元ワールド、プレイヤー、エンティティは変更しない。
 */
class ServerReplay : JavaPlugin() {

    private var modules: ModuleManager? = null

    override fun onEnable() {
        val logger = PluginLogger(logger)
        val configManager = ConfigManager(this)
        val manager = ModuleManager(logger)
        modules = manager

        var lastLoggedNanos = -1L
        val recordsDirectory = File(dataFolder, RECORD_DIRECTORY)
        val recordsPath = recordsDirectory.toPath()
        val replayService = ReplayService(
            scheduler = BukkitReplayScheduler(this),
            configProvider = { configManager.current() },
            recordsDirectory = recordsDirectory,
            clock = { System.nanoTime() },
            logger = logger,
            worldGateway = MultiverseReplayWorldGateway(this, server.pluginManager),
            notifier = BukkitReplayNotifier(this),
            playbackTarget = BukkitReplayPlaybackTarget(this),
            sink = { frame, state ->
                // 毎 tick ではなく、1 秒以上進んだときだけデバッグログを出す。
                if (lastLoggedNanos < 0L || frame.elapsedNanos - lastLoggedNanos >= ONE_SECOND_NANOS) {
                    lastLoggedNanos = frame.elapsedNanos
                    logger.debug(
                        ConsoleMessages.replayFrame(
                            TimeUnit.NANOSECONDS.toMillis(frame.elapsedNanos),
                            state?.playerNames?.size ?: 0,
                            state?.blockChanges?.size ?: 0,
                        )
                    )
                }
            },
        )

        val recordingModule = RecordingModule(this, configManager, logger)
        manager.register(ConfigurationModule(configManager, logger))
        manager.register(recordingModule)
        manager.register(ReplayModule(replayService, configManager::current, logger))
        manager.register(
            ApiModule(recordingModule::activeSession, recordingModule::isRecordingActive),
        )
        manager.register(
            CommandModule(
                this,
                configManager,
                manager,
                replayService,
                logger,
                ReplayFileDebugSessionSource(recordsPath),
                ReplayFileCameraSessionSource(recordsPath),
                ReplayFileCinematicExportTarget(recordsPath),
                ReplayFileAnalyticsSessionSource(recordsPath),
                DirectoryRecordingCatalogSource(recordsPath),
            ),
        )

        logger.info(ConsoleMessages.enabling())
        if (!manager.initializeAll()) {
            // 部分的な初期化のまま動作させず、fail closed でプラグインを停止する。
            server.pluginManager.disablePlugin(this)
            return
        }
        logger.info(ConsoleMessages.enabled())
    }

    override fun onDisable() {
        modules?.shutdownAll()
        logger.info(ConsoleMessages.disabled())
    }

    private companion object {
        const val RECORD_DIRECTORY = "records"
        const val ONE_SECOND_NANOS = 1_000_000_000L
    }
}
