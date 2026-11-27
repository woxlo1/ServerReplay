package com.woxloi.serverreplay.replay.runtime

import com.woxloi.serverreplay.core.config.ServerReplayConfig
import com.woxloi.serverreplay.core.message.ConsoleMessages
import com.woxloi.serverreplay.core.module.ModuleInitializationException
import com.woxloi.serverreplay.core.module.PluginLogger
import com.woxloi.serverreplay.core.module.ServerReplayModule

/**
 * リプレイ service をモジュールライフサイクルへ接続する。
 *
 * `replay.enabled` が false の場合は service を停止状態に保ち、タスクを登録しない。
 * true の場合は初期状態を未再生へ移行し、最初の `/sr replay status` が有効設定を反映する。
 */
class ReplayModule(
    private val service: ReplayService,
    private val configProvider: () -> ServerReplayConfig?,
    private val logger: PluginLogger,
) : ServerReplayModule {

    override val name = "replay"

    override fun initialize() {
        val config = configProvider()
            ?: throw ModuleInitializationException("リプレイ設定が読み込まれていません。")

        logger.info(ConsoleMessages.replayWorldConfigured(config.replayWorldEnabled))

        if (!config.replayEnabled) {
            service.shutdown()
            logger.info(ConsoleMessages.replayDisabled())
            return
        }

        service.applyConfiguration()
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
