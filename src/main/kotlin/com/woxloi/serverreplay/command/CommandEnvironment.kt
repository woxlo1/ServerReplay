package com.woxloi.serverreplay.command

import com.woxloi.serverreplay.core.config.ConfigManager
import com.woxloi.serverreplay.core.module.ModuleManager
import com.woxloi.serverreplay.replay.runtime.ReplayOperations

/** サブコマンドが共有する情報。Bukkit 非依存の値だけを保持する。 */
data class CommandEnvironment(
    val version: String,
    val configManager: ConfigManager,
    val moduleManager: ModuleManager,
    val replayService: ReplayOperations? = null,
)
