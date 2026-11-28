package com.woxloi.serverreplay.recording.movement

import java.util.LinkedHashMap

/**
 * UUID ごとの移動サンプルを記録前に間引く server-free なゲート。
 *
 * プレイヤー移動と Paper のエンティティ移動で同じ UUID 単位の判定を共用する。
 *
 * 直前の採用 tick だけを UUID ごとに保持し、経過が [intervalTicks] 未満のサンプルを拒否する。
 * 拒否されたサンプルは採用時刻を進めないため、高頻度のイベントで間引きが無限に延期されることはない。
 * 時刻が後退したサンプルも拒否する。追跡する UUID 数は上限で切り、最古の項目から破棄する。
 *
 * ここで扱う tick は呼び出し側が渡す単調な整数であり、Bukkit のサーバー tick そのものではない。
 * リスナーは単調時計から 50ms 単位の値を導いて渡す。
 */
class PlayerMoveThrottle(
    val intervalTicks: Int,
    private val maxTrackedPlayers: Int = DEFAULT_MAX_TRACKED_PLAYERS,
) {

    init {
        require(intervalTicks in 1..MAX_INTERVAL_TICKS) {
            "移動サンプルの間隔は 1 以上 $MAX_INTERVAL_TICKS 以下でなければなりません。"
        }
        require(maxTrackedPlayers in 1..MAX_TRACKED_PLAYERS_LIMIT) {
            "追跡するプレイヤー数は 1 以上 $MAX_TRACKED_PLAYERS_LIMIT 以下でなければなりません。"
        }
    }

    private val lastRecordedTick = LinkedHashMap<String, Long>()

    /** 追跡中の UUID 数。上限を超えない。 */
    val trackedPlayers: Int
        get() = lastRecordedTick.size

    /**
     * このサンプルを記録すべきなら true を返し、採用時刻を更新する。
     * UUID が正規形でない場合は [IllegalArgumentException] を投げ、
     * 時刻が採用時刻以前または間隔未満なら false を返す。
     */
    fun shouldRecord(uuid: String, tick: Long): Boolean {
        val key = canonicalUuid(uuid)
        val last = lastRecordedTick[key] ?: run {
            remember(key, tick)
            return true
        }

        if (tick <= last) return false
        val elapsed = try {
            Math.subtractExact(tick, last)
        } catch (_: ArithmeticException) {
            Long.MAX_VALUE
        }
        if (elapsed < intervalTicks.toLong()) return false

        remember(key, tick)
        return true
    }

    /** 退出時などに UUID の採用時刻を破棄する。 */
    fun forget(uuid: String) {
        lastRecordedTick.remove(canonicalUuid(uuid))
    }

    private fun canonicalUuid(uuid: String): String =
        PlayerMovementLimits.canonicalUuid(uuid)
            ?: throw IllegalArgumentException("移動プレイヤーの UUID が不正です: $uuid")

    private fun remember(key: String, tick: Long) {
        if (!lastRecordedTick.containsKey(key) && lastRecordedTick.size >= maxTrackedPlayers) {
            val oldest = lastRecordedTick.keys.iterator().next()
            lastRecordedTick.remove(oldest)
        }
        lastRecordedTick[key] = tick
    }

    companion object {
        /** 間引き間隔の上限（20 tick = 1 秒）。 */
        const val MAX_INTERVAL_TICKS = 20

        /** 既定で追跡する UUID 数。 */
        const val DEFAULT_MAX_TRACKED_PLAYERS = 256

        /** 追跡上限の安全上の天井。 */
        const val MAX_TRACKED_PLAYERS_LIMIT = 1024
    }
}
