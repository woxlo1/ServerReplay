package com.woxloi.serverreplay.core.module

/** 個別に初期化・停止ができるモジュールの契約。 */
interface ServerReplayModule {
    val name: String

    fun initialize()

    fun shutdown()
}

/** モジュール初期化の失敗を表す。理由は日本語のメッセージで保持する。 */
class ModuleInitializationException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)
