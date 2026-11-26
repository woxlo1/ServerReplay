package com.woxloi.serverreplay.replay

import com.woxloi.serverreplay.recording.ContainerSnapshot
import com.woxloi.serverreplay.recording.EntitySnapshot
import com.woxloi.serverreplay.recording.EventRecorder
import com.woxloi.serverreplay.recording.PlayerSnapshot
import com.woxloi.serverreplay.recording.RecordingEvent
import com.woxloi.serverreplay.recording.RecordingSnapshot
import com.woxloi.serverreplay.recording.SignSnapshot
import com.woxloi.serverreplay.recording.SnapshotRecorder
import com.woxloi.serverreplay.recording.TerrainBlockSnapshot

/**
 * スナップショットへ記録済みイベントを順に適用し、サーバー不要の状態を導出する変換処理。
 *
 * Bukkit のワールドやエンティティは変更せず、記録に存在する値だけを扱う。
 */
object ReplayStateProjector {

    private const val FIELD_PLAYER = "player"
    private const val FIELD_BLOCK_TYPE = "block_type"
    private const val FIELD_X = "x"
    private const val FIELD_Y = "y"
    private const val FIELD_Z = "z"

    /** [snapshot] を起点として [events] を順に適用する。 */
    fun project(
        snapshot: RecordingSnapshot,
        events: List<RecordingEvent>,
    ): ReplayProjectedState {
        val players = LinkedHashSet<String>()
        val poses = LinkedHashMap<String, ReplayPlayerPose>()
        snapshot.players.forEach { player ->
            players.add(player.name)
            poses[player.uuid] = poseOf(player)
        }
        val entities = LinkedHashMap<String, ReplayEntityPose>()
        snapshot.entities.forEach { entity ->
            entities[entity.uuid] = poseOf(entity)
        }

        val terrain = LinkedHashMap<ReplayBlockPosition, String>()
        snapshot.terrain.forEach { block ->
            terrain[positionOf(block)] = block.type
        }

        val containers = LinkedHashMap<ReplayBlockPosition, ReplayContainerState>()
        snapshot.containers.forEach { container ->
            containers[positionOf(container)] = containerState(container)
        }

        val signs = LinkedHashMap<ReplayBlockPosition, ReplaySignState>()
        snapshot.signs.forEach { sign ->
            signs[positionOf(sign)] = signState(sign)
        }

        val blocks = LinkedHashMap<ReplayBlockPosition, String?>()
        var applied = 0
        var ignored = 0
        var previousSequence = -1L

        events.forEach { event ->
            require(event.sequence > previousSequence) {
                "イベント連番が単調ではありません: ${event.sequence}"
            }
            previousSequence = event.sequence

            if (event.world != null && event.world != snapshot.world) {
                ignored++
                return@forEach
            }

            when (event.type) {
                SnapshotRecorder.TYPE_SNAPSHOT -> ignored++
                EventRecorder.TYPE_PLAYER_JOIN -> {
                    players.add(playerName(event))
                    applied++
                }
                EventRecorder.TYPE_PLAYER_QUIT -> {
                    val name = playerName(event)
                    players.remove(name)
                    poses.entries.removeAll { it.value.name == name }
                    applied++
                }
                EventRecorder.TYPE_BLOCK_BREAK -> {
                    blocks[position(event)] = null
                    applied++
                }
                EventRecorder.TYPE_BLOCK_PLACE -> {
                    blocks[position(event)] = blockType(event)
                    applied++
                }
                else -> ignored++
            }
        }

        // 同じ座標にブロック変更イベントがあれば、初期コンテナと看板の適用は外す。
        containers.entries.removeAll { it.key in blocks }
        signs.entries.removeAll { it.key in blocks }

        return ReplayProjectedState(
            snapshotTimestampNanos = snapshot.timestampNanos,
            world = snapshot.world,
            timeTicks = snapshot.timeTicks,
            raining = snapshot.raining,
            thundering = snapshot.thundering,
            playerNames = players.toSet(),
            playerPoses = poses.toMap(),
            entityPoses = entities.toMap(),
            blockChanges = blocks.toMap(),
            appliedEventCount = applied,
            ignoredEventCount = ignored,
            initialTerrain = terrain.toMap(),
            initialContainers = containers.values.toList(),
            initialSigns = signs.values.toList(),
        )
    }

    private fun poseOf(player: PlayerSnapshot): ReplayPlayerPose = ReplayPlayerPose(
        uuid = player.uuid,
        name = player.name,
        x = player.x,
        y = player.y,
        z = player.z,
        yaw = player.yaw,
        pitch = player.pitch,
    )

    private fun poseOf(entity: EntitySnapshot): ReplayEntityPose = ReplayEntityPose(
        uuid = entity.uuid,
        type = entity.type,
        x = entity.x,
        y = entity.y,
        z = entity.z,
        yaw = entity.yaw,
        pitch = entity.pitch,
    )

    private fun playerName(event: RecordingEvent): String =
        event.fields[FIELD_PLAYER]?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException(
                "プレイヤーイベントの player 情報が不正です: ${event.sequence}",
            )

    private fun blockType(event: RecordingEvent): String =
        event.fields[FIELD_BLOCK_TYPE]?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException(
                "ブロック配置イベントの block_type が不正です: ${event.sequence}",
            )

    private fun positionOf(block: TerrainBlockSnapshot): ReplayBlockPosition = ReplayBlockPosition(
        x = block.x,
        y = block.y,
        z = block.z,
    )

    private fun positionOf(container: ContainerSnapshot): ReplayBlockPosition = ReplayBlockPosition(
        x = container.x,
        y = container.y,
        z = container.z,
    )

    private fun containerState(container: ContainerSnapshot): ReplayContainerState = ReplayContainerState(
        position = positionOf(container),
        type = container.type,
        items = container.items.map { item ->
            ReplayContainerItem(slot = item.slot, material = item.material, amount = item.amount)
        },
    )

    private fun positionOf(sign: SignSnapshot): ReplayBlockPosition = ReplayBlockPosition(
        x = sign.x,
        y = sign.y,
        z = sign.z,
    )

    private fun signState(sign: SignSnapshot): ReplaySignState = ReplaySignState(
        position = positionOf(sign),
        type = sign.type,
        lines = sign.lines.toList(),
    )

    private fun position(event: RecordingEvent): ReplayBlockPosition = ReplayBlockPosition(
        x = coordinate(event, FIELD_X),
        y = coordinate(event, FIELD_Y),
        z = coordinate(event, FIELD_Z),
    )

    private fun coordinate(event: RecordingEvent, key: String): Int =
        event.fields[key]?.toIntOrNull()
            ?: throw IllegalArgumentException(
                "ブロックイベントの座標が不正です: ${event.sequence} / $key",
            )
}
