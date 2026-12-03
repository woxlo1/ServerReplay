package com.woxloi.serverreplay.recording.snapshot

import com.woxloi.serverreplay.recording.session.RecordingSnapshot
import org.bukkit.Location
import org.bukkit.Server
import org.bukkit.World
import org.bukkit.block.Container
import org.bukkit.block.Sign
import org.bukkit.entity.Entity
import org.bukkit.entity.Player

/**
 * Paper のサーバー状態からスナップショットを生成する取得元。
 *
 * 対象は最初のワールド、現在オンラインの全プレイヤー、
 * およびそのワールドに存在するプレイヤー以外のエンティティ。
 * main スレッドから呼び出すことを想定している。
 */
class BukkitSnapshotSource(
    private val server: Server,
    private val terrainSettings: TerrainPatchSettings = TerrainPatchSettings.DEFAULT,
) : SnapshotSource {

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
        val containers = containerSnapshots(world, terrain)
        val signs = signSnapshots(world, terrain)
        return RecordingSnapshot(
            timestampNanos = System.nanoTime(),
            world = world.name,
            timeTicks = world.time,
            raining = world.hasStorm(),
            thundering = world.isThundering,
            players = players,
            entities = entities,
            terrain = terrain,
            containers = containers,
            signs = signs,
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

    /** 設定された半径の足元パッチを Y 一定の床面として取得し、個別失敗はスキップする。 */
    private fun terrainPatch(origin: Location?): List<TerrainBlockSnapshot> {
        if (origin == null) return emptyList()

        val coordinates = terrainSettings.coordinates(origin.x, origin.y, origin.z)
        if (coordinates.isEmpty()) return emptyList()

        val world = origin.world
        val blocks = ArrayList<TerrainBlockSnapshot>(coordinates.size)
        coordinates.forEach { coordinate ->
            try {
                blocks += TerrainBlockSnapshot(
                    coordinate.x,
                    coordinate.y,
                    coordinate.z,
                    world.getBlockAt(coordinate.x, coordinate.y, coordinate.z).type.name,
                )
            } catch (_: RuntimeException) {
                Unit
            } catch (_: LinkageError) {
                Unit
            }
        }
        return blocks
    }

    /**
     * 初期地形パッチ内のコンテナだけを読み取る。
     *
     * NBT やアイテムメタデータには触れず、公開 API のスロット・種別・個数だけを不変データへ変換する。
     * 個別のブロックで例外が出てもスナップショット全体は破棄しない。
     */
    private fun containerSnapshots(
        world: World,
        terrain: List<TerrainBlockSnapshot>,
    ): List<ContainerSnapshot> {
        val positions = terrain.map { Triple(it.x, it.y, it.z) }.distinct()
            .sortedWith(compareBy<Triple<Int, Int, Int>> { it.second }.thenBy { it.first }.thenBy { it.third })
        val containers = ArrayList<ContainerSnapshot>()
        var totalItems = 0
        for ((x, y, z) in positions) {
            if (containers.size >= ContainerSnapshot.MAX_PER_SNAPSHOT) break
            val container = try {
                world.getBlockAt(x, y, z).state
            } catch (_: RuntimeException) {
                null
            } catch (_: LinkageError) {
                null
            }
            if (container !is Container) continue

            val items = ArrayList<ContainerItemSnapshot>()
            try {
                container.inventory.contents.forEachIndexed { slot, item ->
                    if (item == null || !item.type.isItem) return@forEachIndexed
                    if (items.size >= ContainerSnapshot.MAX_ITEMS_PER_CONTAINER) return@forEachIndexed
                    if (totalItems + items.size >= ContainerSnapshot.MAX_ITEMS_PER_SNAPSHOT) {
                        return@forEachIndexed
                    }
                    val meta = BukkitContainerItemMetaCapture.capture(item)
                    items += ContainerItemSnapshot(slot, item.type.name, item.amount, meta)
                }
            } catch (_: RuntimeException) {
                continue
            } catch (_: LinkageError) {
                continue
            }
            containers += ContainerSnapshot(x, y, z, container.type.name, items.toList())
            totalItems += items.size
        }
        return containers.toList()
    }

    /**
     * 足元の高さにある看板の行だけを読み取る。
     *
     * NBT、テキスト装飾、裏面、wax / glow 状態には触れず、公開 API の文字列だけを
     * 不変データへ変換する。個別ブロックの失敗はスナップショット全体を壊さない。
     */
    @Suppress("DEPRECATION")
    private fun signSnapshots(
        world: World,
        terrain: List<TerrainBlockSnapshot>,
    ): List<SignSnapshot> {
        val positions = terrain.map { Triple(it.x, it.y + 1, it.z) }.distinct()
            .sortedWith(compareBy<Triple<Int, Int, Int>> { it.second }.thenBy { it.first }.thenBy { it.third })
        val signs = ArrayList<SignSnapshot>()
        var totalLines = 0
        for ((x, y, z) in positions) {
            if (signs.size >= SignSnapshot.MAX_PER_SNAPSHOT) break
            // 地形の最上層の 1 つ上は build 範囲外のためスキップする。
            if (y !in TerrainBlockSnapshot.MIN_Y..TerrainBlockSnapshot.MAX_Y) continue
            val state = try {
                world.getBlockAt(x, y, z).state
            } catch (_: RuntimeException) {
                null
            } catch (_: LinkageError) {
                null
            }
            if (state !is Sign) continue

            val lines = ArrayList<String>(SignSnapshot.MAX_LINES)
            var invalid = false
            try {
                for (index in 0 until SignSnapshot.MAX_LINES) {
                    val line = state.getLine(index) ?: ""
                    if (line.length > SignSnapshot.MAX_LINE_LENGTH || line.any { it.isISOControl() }) {
                        invalid = true
                        break
                    }
                    lines += line
                }
            } catch (_: RuntimeException) {
                continue
            } catch (_: LinkageError) {
                continue
            }
            if (invalid) continue
            if (totalLines + lines.size > SignSnapshot.MAX_TOTAL_LINES) break
            signs += SignSnapshot(x, y, z, state.type.name, lines.toList())
            totalLines += lines.size
        }
        return signs.toList()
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
