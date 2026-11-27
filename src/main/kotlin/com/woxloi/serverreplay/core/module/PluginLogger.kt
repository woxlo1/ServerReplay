package com.woxloi.serverreplay.core.module

import java.util.logging.Level
import java.util.logging.Logger

/**
 * java.util.logging を薄くラップし、用途ごとのログメソッドを提供する。
 *
 * DEBUG は Level.FINE に対応し、設定で有効化された場合のみ出力する。
 */
class PluginLogger(private val delegate: Logger) {

    var debugEnabled: Boolean
        get() = delegate.isLoggable(Level.FINE)
        set(value) {
            delegate.level = if (value) Level.FINE else Level.INFO
        }

    fun info(message: String) {
        delegate.log(Level.INFO, message)
    }

    fun warning(message: String) {
        delegate.log(Level.WARNING, message)
    }

    fun severe(message: String) {
        delegate.log(Level.SEVERE, message)
    }

    fun debug(message: String) {
        if (debugEnabled) {
            delegate.log(Level.FINE, message)
        }
    }
}
