package com.woxloi.serverreplay.core.config

import com.woxloi.serverreplay.core.message.ConsoleMessages
import com.woxloi.serverreplay.core.module.ModuleInitializationException
import com.woxloi.serverreplay.core.module.PluginLogger
import com.woxloi.serverreplay.core.module.ServerReplayModule

/** 設定を読み込み、ログレベルへ反映するモジュール。 */
class ConfigurationModule(
    private val configManager: ConfigManager,
    private val logger: PluginLogger,
) : ServerReplayModule {

    override val name = "configuration"

    override fun initialize() {
        when (val result = configManager.load()) {
            is ConfigLoadResult.Success -> {
                logger.debugEnabled = result.config.debug
                logger.info(ConsoleMessages.configurationLoaded(result.config.debug))
            }

            is ConfigLoadResult.Failure -> throw ModuleInitializationException(result.reason)
        }
    }

    override fun shutdown() {
        // 停止時はデバッグログを確実に閉じる。
        logger.debugEnabled = false
    }
}
