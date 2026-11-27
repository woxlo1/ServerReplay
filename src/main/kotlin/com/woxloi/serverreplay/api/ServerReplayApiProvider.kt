package com.woxloi.serverreplay.api

import com.woxloi.serverreplay.ServerReplay

/**
 * 外部プラグインが参照する公開 API のエントリーポイント。
 *
 * インストールと解除は ServerReplay 本体だけが行う。外部プラグインは [get] だけを利用する。
 * 二重インストールは拒否し、解除は同一インスタンスだけに効かせる。
 */
object ServerReplayApiProvider {

    private val lock = Any()

    @Volatile
    private var current: ServerReplayApi = UnavailableServerReplayApi

    @JvmStatic
    fun get(): ServerReplayApi = current

    internal fun install(api: ServerReplayApi): Boolean = synchronized(lock) {
        if (current !== UnavailableServerReplayApi) {
            false
        } else {
            current = api
            true
        }
    }

    internal fun clear(api: ServerReplayApi) {
        synchronized(lock) {
            if (current === api) {
                current = UnavailableServerReplayApi
            }
        }
    }
}
