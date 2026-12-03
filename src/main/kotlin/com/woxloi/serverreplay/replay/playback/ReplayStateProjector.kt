package com.woxloi.serverreplay.replay.playback

import com.woxloi.serverreplay.replay.model.ReplayBlockPosition
import com.woxloi.serverreplay.replay.model.ReplayContainerItem
import com.woxloi.serverreplay.replay.model.ReplayContainerItemMeta
import com.woxloi.serverreplay.replay.model.ReplayContainerState
import com.woxloi.serverreplay.replay.model.ReplayEntityPose
import com.woxloi.serverreplay.replay.model.ReplayPlayerPose
import com.woxloi.serverreplay.replay.model.ReplayProjectedState
import com.woxloi.serverreplay.replay.model.ReplaySignState
import com.woxloi.serverreplay.recording.session.EventRecorder
import com.woxloi.serverreplay.recording.session.RecordingEvent
import com.woxloi.serverreplay.recording.session.RecordingSnapshot
import com.woxloi.serverreplay.recording.snapshot.ContainerItemEnchantmentSnapshot
import com.woxloi.serverreplay.recording.snapshot.ContainerItemMetaSnapshot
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
            ReplayContainerItem(
                slot = item.slot,
                material = item.material,
                amount = item.amount,
                meta = item.meta?.let { ReplayContainerItemMeta.fromSnapshot(it) },
            )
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
            val meta = readContainerItemMeta(event, prefix, expectedKeys)
            items.add(ContainerItemSnapshot(slot, material, amount, meta))
        }
        if (event.fields.keys.any { it.startsWith("items[") && it !in expectedKeys }) {
            throw IllegalArgumentException(
                "コンテナ変更イベントのアイテム数と実際の内容が一致しません: ${event.sequence}",
            )
        }
        return ContainerSnapshot(x, y, z, type, items.toList())
    }

    private fun readContainerItemMeta(
        event: RecordingEvent,
        itemPrefix: String,
        expectedKeys: MutableSet<String>,
    ): ContainerItemMetaSnapshot? {
        val metaPrefix = "${itemPrefix}meta."
        val metaKeys = event.fields.keys.filter { it.startsWith(metaPrefix) }
        if (metaKeys.isEmpty()) return null

        val recognized = HashSet<String>()
        fun mark(key: String): String? {
            val value = event.fields[key] ?: return null
            recognized += key
            expectedKeys += key
            return value
        }
        fun required(key: String, message: String): String {
            val value = mark(key)
            return value ?: throw IllegalArgumentException("$message: ${event.sequence} / $key")
        }

        val displayName = mark(itemPrefix + EventRecorder.FIELD_ITEM_META_NAME)

        val loreCount = readOptionalMetaCount(
            event, recognized, expectedKeys, itemPrefix + EventRecorder.FIELD_ITEM_META_LORE_COUNT,
            "Lore 行数", ContainerItemMetaSnapshot.MAX_LORE_LINES,
        )
        val lore = ArrayList<String>(loreCount)
        repeat(loreCount) { index ->
            val key = "$itemPrefix${EventRecorder.FIELD_ITEM_META_LORE}[$index]"
            lore += required(key, "コンテナ変更イベントの Lore が不足しています")
        }
        val loreExtra = "$itemPrefix${EventRecorder.FIELD_ITEM_META_LORE}[$loreCount]"
        if (event.fields.containsKey(loreExtra)) {
            throw IllegalArgumentException("コンテナ変更イベントの Lore 行数と実際の内容が一致しません: ${event.sequence}")
        }

        val customModelData = readOptionalMetaInt(event, recognized, expectedKeys, itemPrefix + EventRecorder.FIELD_ITEM_META_CUSTOM_MODEL_DATA, "CustomModelData")
        val damage = readOptionalMetaInt(event, recognized, expectedKeys, itemPrefix + EventRecorder.FIELD_ITEM_META_DAMAGE, "ダメージ")
        val repairCost = readOptionalMetaInt(event, recognized, expectedKeys, itemPrefix + EventRecorder.FIELD_ITEM_META_REPAIR_COST, "修復コスト")
        val unbreakable = readOptionalMetaBoolean(event, recognized, expectedKeys, itemPrefix + EventRecorder.FIELD_ITEM_META_UNBREAKABLE, "不可壊フラグ") ?: false

        val flagCount = readOptionalMetaCount(
            event, recognized, expectedKeys, itemPrefix + EventRecorder.FIELD_ITEM_META_ITEM_FLAG_COUNT,
            "ItemFlag 数", ContainerItemMetaSnapshot.MAX_ITEM_FLAGS,
        )
        val itemFlags = ArrayList<String>(flagCount)
        repeat(flagCount) { index ->
            val key = "$itemPrefix${EventRecorder.FIELD_ITEM_META_ITEM_FLAGS}[$index]"
            itemFlags += required(key, "コンテナ変更イベントの ItemFlag が不足しています")
        }
        val flagExtra = "$itemPrefix${EventRecorder.FIELD_ITEM_META_ITEM_FLAGS}[$flagCount]"
        if (event.fields.containsKey(flagExtra)) {
            throw IllegalArgumentException("コンテナ変更イベントの ItemFlag 数と実際の内容が一致しません: ${event.sequence}")
        }

        val enchantCount = readOptionalMetaCount(
            event, recognized, expectedKeys, itemPrefix + EventRecorder.FIELD_ITEM_META_ENCHANT_COUNT,
            "エンチャント数", ContainerItemMetaSnapshot.MAX_ENCHANTS,
        )
        val enchants = ArrayList<ContainerItemEnchantmentSnapshot>(enchantCount)
        repeat(enchantCount) { index ->
            val enchantPrefix = "$itemPrefix${EventRecorder.FIELD_ITEM_META_ENCHANTS}[$index]."
            val keyKey = enchantPrefix + EventRecorder.FIELD_ITEM_META_ENCHANT_KEY
            val levelKey = enchantPrefix + EventRecorder.FIELD_ITEM_META_ENCHANT_LEVEL
            val enchantKey = required(keyKey, "コンテナ変更イベントのエンチャント情報が不足しています")
            val levelText = required(levelKey, "コンテナ変更イベントのエンチャント情報が不足しています")
            val level = levelText.toIntOrNull()
                ?: throw IllegalArgumentException("コンテナ変更イベントのエンチャントレベルが不正です: ${event.sequence} / $levelKey")
            enchants += ContainerItemEnchantmentSnapshot(enchantKey, level)
        }
        val enchantExtra = "$itemPrefix${EventRecorder.FIELD_ITEM_META_ENCHANTS}[$enchantCount].key"
        if (event.fields.containsKey(enchantExtra)) {
            throw IllegalArgumentException("コンテナ変更イベントのエンチャント数と実際の内容が一致しません: ${event.sequence}")
        }

        val storedEnchantCount = readOptionalMetaCount(
            event, recognized, expectedKeys, itemPrefix + EventRecorder.FIELD_ITEM_META_STORED_ENCHANT_COUNT,
            "格納エンチャント数", ContainerItemMetaSnapshot.MAX_STORED_ENCHANTS,
        )
        val storedEnchants = ArrayList<ContainerItemEnchantmentSnapshot>(storedEnchantCount)
        repeat(storedEnchantCount) { index ->
            val enchantPrefix = "$itemPrefix${EventRecorder.FIELD_ITEM_META_STORED_ENCHANTS}[$index]."
            val keyKey = enchantPrefix + EventRecorder.FIELD_ITEM_META_ENCHANT_KEY
            val levelKey = enchantPrefix + EventRecorder.FIELD_ITEM_META_ENCHANT_LEVEL
            val enchantKey = required(keyKey, "コンテナ変更イベントの格納エンチャント情報が不足しています")
            val levelText = required(levelKey, "コンテナ変更イベントの格納エンチャント情報が不足しています")
            val level = levelText.toIntOrNull()
                ?: throw IllegalArgumentException("コンテナ変更イベントの格納エンチャントレベルが不正です: ${event.sequence} / $levelKey")
            storedEnchants += ContainerItemEnchantmentSnapshot(enchantKey, level)
        }
        val storedEnchantExtra = "$itemPrefix${EventRecorder.FIELD_ITEM_META_STORED_ENCHANTS}[$storedEnchantCount].key"
        if (event.fields.containsKey(storedEnchantExtra)) {
            throw IllegalArgumentException("コンテナ変更イベントの格納エンチャント数と実際の内容が一致しません: ${event.sequence}")
        }

        val hideTooltip = readOptionalMetaBoolean(
            event, recognized, expectedKeys, itemPrefix + EventRecorder.FIELD_ITEM_META_HIDE_TOOLTIP, "ツールチップ非表示",
        ) ?: false
        val enchantmentGlintOverride = readOptionalMetaBoolean(
            event, recognized, expectedKeys, itemPrefix + EventRecorder.FIELD_ITEM_META_ENCHANTMENT_GLINT_OVERRIDE, "エンチャント光沢上書き",
        )
        val fireResistant = readOptionalMetaBoolean(
            event, recognized, expectedKeys, itemPrefix + EventRecorder.FIELD_ITEM_META_FIRE_RESISTANT, "耐火フラグ",
        ) ?: false
        val maxStackSize = readOptionalMetaInt(
            event, recognized, expectedKeys, itemPrefix + EventRecorder.FIELD_ITEM_META_MAX_STACK_SIZE, "最大スタック数",
        )
        val rarity = mark(itemPrefix + EventRecorder.FIELD_ITEM_META_RARITY)
        val tooltipStyle = mark(itemPrefix + EventRecorder.FIELD_ITEM_META_TOOLTIP_STYLE)
        val itemModel = mark(itemPrefix + EventRecorder.FIELD_ITEM_META_ITEM_MODEL)
        val maxDamage = readOptionalMetaInt(
            event, recognized, expectedKeys, itemPrefix + EventRecorder.FIELD_ITEM_META_MAX_DAMAGE, "最大耐久値",
        )
        val glider = readOptionalMetaBoolean(
            event, recognized, expectedKeys, itemPrefix + EventRecorder.FIELD_ITEM_META_GLIDER, "グライダー",
        ) ?: false
        val enchantable = readOptionalMetaInt(
            event, recognized, expectedKeys, itemPrefix + EventRecorder.FIELD_ITEM_META_ENCHANTABLE, "エンチャント適性",
        )

        val unknown = metaKeys.firstOrNull { it !in recognized }
        if (unknown != null) {
            throw IllegalArgumentException("コンテナ変更イベントのメタデータに未知のキーがあります: ${event.sequence} / $unknown")
        }

        val meta = ContainerItemMetaSnapshot(
            displayName = displayName,
            lore = lore.toList(),
            customModelData = customModelData,
            damage = damage,
            repairCost = repairCost,
            unbreakable = unbreakable,
            itemFlags = itemFlags.toList(),
            enchants = enchants.toList(),
            storedEnchants = storedEnchants.toList(),
            hideTooltip = hideTooltip,
            enchantmentGlintOverride = enchantmentGlintOverride,
            fireResistant = fireResistant,
            maxStackSize = maxStackSize,
            rarity = rarity,
            tooltipStyle = tooltipStyle,
            itemModel = itemModel,
            maxDamage = maxDamage,
            glider = glider,
            enchantable = enchantable,
        )
        return meta.takeUnless { it.isEmpty() }
    }

    private fun readOptionalMetaCount(
        event: RecordingEvent,
        recognized: MutableSet<String>,
        expectedKeys: MutableSet<String>,
        key: String,
        label: String,
        max: Int,
    ): Int {
        val text = event.fields[key] ?: return 0
        recognized += key
        expectedKeys += key
        val count = text.toIntOrNull()
            ?: throw IllegalArgumentException("コンテナ変更イベントの $label が不正です: ${event.sequence} / $key")
        require(count in 0..max) { "コンテナ変更イベントの $label が不正です: ${event.sequence} / $count" }
        return count
    }

    private fun readOptionalMetaInt(
        event: RecordingEvent,
        recognized: MutableSet<String>,
        expectedKeys: MutableSet<String>,
        key: String,
        label: String,
    ): Int? {
        val text = event.fields[key] ?: return null
        recognized += key
        expectedKeys += key
        return text.toIntOrNull()
            ?: throw IllegalArgumentException("コンテナ変更イベントの $label が不正です: ${event.sequence} / $key")
    }

    private fun readOptionalMetaBoolean(
        event: RecordingEvent,
        recognized: MutableSet<String>,
        expectedKeys: MutableSet<String>,
        key: String,
        label: String,
    ): Boolean? {
        val text = event.fields[key] ?: return null
        recognized += key
        expectedKeys += key
        return text.toBooleanStrictOrNull()
            ?: throw IllegalArgumentException("コンテナ変更イベントの $label が不正です: ${event.sequence} / $key")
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
