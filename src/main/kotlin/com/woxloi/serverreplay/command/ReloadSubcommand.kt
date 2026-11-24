package com.woxloi.serverreplay.command

import com.woxloi.serverreplay.core.ConfigLoadResult
import com.woxloi.serverreplay.core.ConsoleMessages
import com.woxloi.serverreplay.core.Messages
import com.woxloi.serverreplay.core.PluginLogger
import org.bukkit.command.CommandSender

/** config.yml を再読み込みし、ログレベルへ反映する。 */
class ReloadSubcommand(private val logger: PluginLogger) : Subcommand {

    override val name = "reload"
    override val permission = Permissions.ADMIN
    override val description = "設定を再読み込みします"
    override val usage = "reload"

    override fun execute(sender: CommandSender, label: String, args: Array<out String>, environment: CommandEnvironment) {
        when (val result = environment.configManager.reload()) {
            is ConfigLoadResult.Success -> {
                logger.debugEnabled = result.config.debug
                // 再生中に設定を入れ替えないため、成功時のみ先に再生を停止する。
                environment.replayService?.onConfigReloaded()
                logger.info(ConsoleMessages.configurationLoaded(result.config.debug))
                sender.sendMessage(Messages.configReloaded())
            }

            is ConfigLoadResult.Failure -> {
                logger.severe(ConsoleMessages.configReloadFailed(result.reason))
                sender.sendMessage(Messages.configReloadFailed(result.reason))
            }
        }
    }
}
