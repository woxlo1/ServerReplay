package com.woxloi.serverreplay.recording

import org.bukkit.Location
import org.bukkit.Server
import org.bukkit.World
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import kotlin.math.floor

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
        val terrain = terrainPatch(terrainOrigin(world))
        return RecordingSnapshot(
            timestampNanos = System.nanoTime(),
            world = world.name,
            timeTicks = world.time,
            raining = world.hasStorm(),
            thundering = world.isThundering,
            players = players,
            entities = entities,
            terrain = terrain,
        )
    }

    /** 参加者のうち UUID が最小のものを起点にし、いなければスポーン地点を使う。 */
    private fun terrainOrigin(world: World): Location? {
        val participant = server.onlinePlayers
            .asSequence()
            .filter { it.world.name == world.name }
            .sortedBy { it.uniqueId.toString() }
            .firstOrNull()
        return try {
            participant?.location ?: world.spawnLocation
        } catch (_: RuntimeException) {
            null
        } catch (_: LinkageError) {
            null
        }
    }

    /** 足元の 8×8 を Y 一定の床面として取得し、個別失敗はスキップする。 */
    private fun terrainPatch(origin: Location?): List<TerrainBlockSnapshot> {
        if (origin == null) return emptyList()

        val world = origin.world
        val centerX = floor(origin.x).toInt()
        val centerY = floor(origin.y).toInt()
        val centerZ = floor(origin.z).toInt()
        val half = TerrainBlockSnapshot.PATCH_SIZE / 2
        val blocks = ArrayList<TerrainBlockSnapshot>(TerrainBlockSnapshot.MAX_PER_SNAPSHOT)
        for (offsetX in -half until half) {
            for (offsetZ in -half until half) {
                val x = centerX + offsetX
                val y = centerY - 1
                val z = centerZ + offsetZ
                try {
                    blocks += TerrainBlockSnapshot(x, y, z, world.getBlockAt(x, y, z).type.name)
                } catch (_: RuntimeException) {
                    Unit
                } catch (_: LinkageError) {
                    Unit
                }
            }
        }
        return blocks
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
