package com.woxloi.serverreplay.replay.playback

import com.woxloi.serverreplay.replay.model.ReplayBlockPosition
import com.woxloi.serverreplay.replay.model.ReplayContainerItem
import com.woxloi.serverreplay.replay.model.ReplayContainerState
import com.woxloi.serverreplay.replay.model.ReplayEntityPose
import com.woxloi.serverreplay.replay.model.ReplayPlayerPose
import com.woxloi.serverreplay.replay.model.ReplayProjectedState
import com.woxloi.serverreplay.replay.model.ReplaySignState
import com.woxloi.serverreplay.recording.session.EventRecorder
import com.woxloi.serverreplay.recording.session.RecordingEvent
import com.woxloi.serverreplay.recording.session.RecordingSnapshot
import com.woxloi.serverreplay.recording.snapshot.ContainerItemSnapshot
import com.woxloi.serverreplay.recording.snapshot.ContainerSnapshot
import com.woxloi.serverreplay.recording.snapshot.EntitySnapshot
import com.woxloi.serverreplay.recording.snapshot.PlayerSnapshot
import com.woxloi.serverreplay.recording.snapshot.SignSnapshot
import com.woxloi.serverreplay.recording.snapshot.SnapshotRecorder
import com.woxloi.serverreplay.recording.snapshot.TerrainBlockSnapshot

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

        val containerChanges = LinkedHashMap<ReplayBlockPosition, ReplayContainerState>()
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
                EventRecorder.TYPE_CONTAINER_CHANGE -> {
                    val change = containerChange(event)
                    containerChanges[positionOf(change)] = containerState(change)
                    applied++
                }
                else -> ignored++
            }
        }

        // 同じ座標にブロック変更イベントがあれば、初期コンテナ、変更、看板の適用は外す。
        containers.entries.removeAll { it.key in blocks }
        containerChanges.entries.removeAll { it.key in blocks }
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
            containerChanges = containerChanges.values.toList(),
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

    private fun containerChange(event: RecordingEvent): ContainerSnapshot {
        val x = coordinate(event, EventRecorder.FIELD_X)
        val y = coordinate(event, EventRecorder.FIELD_Y)
        val z = coordinate(event, EventRecorder.FIELD_Z)
        val type = event.fields[EventRecorder.FIELD_BLOCK_TYPE]?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException(
                "コンテナ変更イベントの block_type が不正です: ${event.sequence}",
            )
        val itemCount = event.fields[EventRecorder.FIELD_ITEM_COUNT]?.toIntOrNull()
            ?: throw IllegalArgumentException(
                "コンテナ変更イベントのアイテム数が不正です: ${event.sequence}",
            )
        require(itemCount in 0..ContainerSnapshot.MAX_ITEMS_PER_CONTAINER) {
            "コンテナ変更イベントのアイテム数が不正です: ${event.sequence} / $itemCount"
        }

        val items = ArrayList<ContainerItemSnapshot>(itemCount)
        val expectedKeys = HashSet<String>()
        repeat(itemCount) { index ->
            val prefix = "items[$index]."
            fun required(key: String): String {
                val field = prefix + key
                expectedKeys += field
                return event.fields[field]
                    ?: throw IllegalArgumentException(
                        "コンテナ変更イベントのアイテム情報が不足しています: ${event.sequence} / $field",
                    )
            }

            val slot = required(EventRecorder.FIELD_ITEM_SLOT).toIntOrNull()
                ?: throw IllegalArgumentException(
                    "コンテナ変更イベントのスロットが不正です: ${event.sequence} / $prefix",
                )
            val material = required(EventRecorder.FIELD_ITEM_MATERIAL)
            val amount = required(EventRecorder.FIELD_ITEM_AMOUNT).toIntOrNull()
                ?: throw IllegalArgumentException(
                    "コンテナ変更イベントの個数が不正です: ${event.sequence} / $prefix",
                )
            items.add(ContainerItemSnapshot(slot, material, amount))
        }
        if (event.fields.keys.any { it.startsWith("items[") && it !in expectedKeys }) {
            throw IllegalArgumentException(
                "コンテナ変更イベントのアイテム数と実際の内容が一致しません: ${event.sequence}",
            )
        }
        return ContainerSnapshot(x, y, z, type, items.toList())
    }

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
