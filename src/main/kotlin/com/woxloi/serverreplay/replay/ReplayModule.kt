package com.woxloi.serverreplay.replay

import com.woxloi.serverreplay.core.ConfigManager
import com.woxloi.serverreplay.core.ConsoleMessages
import com.woxloi.serverreplay.core.ModuleInitializationException
import com.woxloi.serverreplay.core.PluginLogger
import com.woxloi.serverreplay.core.ServerReplayModule

/**
 * リプレイ service をモジュールライフサイクルへ接続する。
 *
 * `replay.enabled` が false の場合は service を停止状態に保ち、タスクを登録しない。
 */
class ReplayModule(
    private val service: ReplayService,
    private val configManager: ConfigManager,
    private val logger: PluginLogger,
) : ServerReplayModule {

    override val name = "replay"

    override fun initialize() {
        val config = configManager.current()
            ?: throw ModuleInitializationException("リプレイ設定が読み込まれていません。")

        if (!config.replayEnabled) {
            service.shutdown()
            logger.info(ConsoleMessages.replayDisabled())
            return
        }

        logger.info(
            ConsoleMessages.replayConfigured(
                enabled = true,
                intervalTicks = config.replayTickIntervalTicks,
                maxFileSizeMib = config.replayMaxFileSizeMib,
            )
        )
    }

    override fun shutdown() {
        service.shutdown()
    }
}
