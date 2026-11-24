package com.woxloi.serverreplay.command

import com.woxloi.serverreplay.core.ConfigManager
import com.woxloi.serverreplay.core.ModuleManager
import com.woxloi.serverreplay.replay.ReplayOperations

/** サブコマンドが共有する情報。Bukkit 非依存の値だけを保持する。 */
data class CommandEnvironment(
    val version: String,
    val configManager: ConfigManager,
    val moduleManager: ModuleManager,
    val replayService: ReplayOperations? = null,
)
