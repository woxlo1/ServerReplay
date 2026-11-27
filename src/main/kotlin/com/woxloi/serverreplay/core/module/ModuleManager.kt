package com.woxloi.serverreplay.core.module

import com.woxloi.serverreplay.core.message.ConsoleMessages

/**
 * モジュールの登録・初期化・停止を順序立てて行う。
 *
 * 初期化に失敗した場合は、既に初期化済みのモジュールを逆順で停止する。
 * これにより、部分的に有効な状態でプラグインが動作し続けることを防ぐ。
 */
class ModuleManager(private val logger: PluginLogger) {

    private val modules = mutableListOf<ServerReplayModule>()
    private val initialized = mutableListOf<ServerReplayModule>()

    fun register(module: ServerReplayModule) {
        require(modules.none { it.name == module.name }) { "モジュールが重複しています: ${module.name}" }
        modules += module
    }

    /** すべてのモジュールを登録順に初期化する。1 つでも失敗した場合は false を返す。 */
    fun initializeAll(): Boolean {
        for (module in modules) {
            if (module in initialized) {
                continue
            }
            try {
                module.initialize()
                initialized += module
                logger.debug(ConsoleMessages.moduleInitialized(module.name))
            } catch (e: Exception) {
                logger.severe(ConsoleMessages.moduleInitializeFailed(module.name, e.message ?: "原因不明"))
                shutdownAll()
                return false
            }
        }
        return true
    }

    /** 初期化済みモジュールを逆順で停止する。 */
    fun shutdownAll() {
        for (module in initialized.asReversed()) {
            try {
                module.shutdown()
                logger.debug(ConsoleMessages.moduleShutdown(module.name))
            } catch (e: Exception) {
                logger.warning(ConsoleMessages.moduleShutdownFailed(module.name, e.message ?: "原因不明"))
            }
        }
        initialized.clear()
    }

    fun initializedNames(): List<String> = initialized.map { it.name }

    fun registeredNames(): List<String> = modules.map { it.name }
}
