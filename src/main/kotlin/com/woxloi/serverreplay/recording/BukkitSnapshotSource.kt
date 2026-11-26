package com.woxloi.serverreplay.recording

import org.bukkit.Server
import org.bukkit.entity.Entity
import org.bukkit.entity.Player

/**
 * Paper のサーバー状態からスナップショットを生成する取得元。
 *
 * 対象は最初のワールド、現在オンラインの全プレイヤー、
 * およびそのワールドに存在するプレイヤー以外のエンティティ。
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
        val entities = world.entities.asSequence()
            .filter { it !is Player }
            .mapNotNull { entity ->
                try {
                    val location = entity.location
                    entitySnapshot(entity, location.x, location.y, location.z, location.yaw, location.pitch)
                } catch (_: RuntimeException) {
                    null
                } catch (_: LinkageError) {
                    null
                }
            }
            .sortedBy { it.uuid }
            .take(EntitySnapshot.MAX_PER_SNAPSHOT)
            .toList()
        return RecordingSnapshot(
            timestampNanos = System.nanoTime(),
            world = world.name,
            timeTicks = world.time,
            raining = world.hasStorm(),
            thundering = world.isThundering,
            players = players,
            entities = entities,
        )
    }

    private fun entitySnapshot(
        entity: Entity,
        x: Double,
        y: Double,
        z: Double,
        yaw: Float,
        pitch: Float,
    ) = EntitySnapshot(
        uuid = entity.uniqueId.toString(),
        type = entity.type.name,
        x = x,
        y = y,
        z = z,
        yaw = yaw,
        pitch = pitch,
    )
}
