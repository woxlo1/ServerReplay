package com.woxloi.serverreplay.recording

import org.bukkit.Server

/**
 * Paper のサーバー状態からスナップショットを生成する取得元。
 *
 * 対象は最初のワールドと、現在オンラインの全プレイヤー。
 * main スレッドから呼び出すことを想定している。
 */
class BukkitSnapshotSource(private val server: Server) : SnapshotSource {

    override fun capture(): RecordingSnapshot? {
        val world = server.worlds.firstOrNull() ?: return null
        val players = server.onlinePlayers.map { player ->
            val location = player.location
            PlayerSnapshot(
                uuid = player.uniqueId.toString(),
                name = player.name,
                x = location.x,
                y = location.y,
                z = location.z,
                yaw = location.yaw,
                pitch = location.pitch,
            )
        }
        return RecordingSnapshot(
            timestampNanos = System.nanoTime(),
            world = world.name,
            timeTicks = world.time,
            raining = world.hasStorm(),
            thundering = world.isThundering,
            players = players,
        )
    }
}
