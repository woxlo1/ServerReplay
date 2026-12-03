package com.woxloi.serverreplay.recording.session

import com.woxloi.serverreplay.recording.snapshot.ContainerItemEnchantmentSnapshot
import com.woxloi.serverreplay.recording.snapshot.ContainerItemMetaSnapshot
import com.woxloi.serverreplay.recording.snapshot.ContainerItemSnapshot
import com.woxloi.serverreplay.recording.snapshot.ContainerSnapshot
import com.woxloi.serverreplay.recording.snapshot.EntitySnapshot
import com.woxloi.serverreplay.recording.snapshot.PlayerSnapshot
import com.woxloi.serverreplay.recording.snapshot.SignSnapshot
import com.woxloi.serverreplay.recording.snapshot.TerrainBlockSnapshot

/**
 * ある時点のワールド状態、プレイヤー姿勢、エンティティ姿勢をまとめた不変データ。
 *
 * Bukkit に依存しないため、変換結果をサーバーなしで検証できる。
 */
data class RecordingSnapshot(
    val timestampNanos: Long,
    val world: String,
    val timeTicks: Long,
    val raining: Boolean,
    val thundering: Boolean,
    val players: List<PlayerSnapshot>,
    /** プレイヤー以外のエンティティ姿勢。旧形式には存在しないため既定は空。 */
    val entities: List<EntitySnapshot> = emptyList(),

    /** 参加者周辺の初期地形パッチ。旧形式には存在しないため既定は空。 */
    val terrain: List<TerrainBlockSnapshot> = emptyList(),

    /** 初期地形内のコンテナ要約。旧形式には存在しないため既定は空。 */
    val containers: List<ContainerSnapshot> = emptyList(),

    /** 足元の高さにある看板の行。旧形式には存在しないため既定は空。 */
    val signs: List<SignSnapshot> = emptyList(),
) {
    init {
        require(world.isNotBlank()) { "ワールド名は空にできません。" }
        require(entities.size <= EntitySnapshot.MAX_PER_SNAPSHOT) {
            "スナップショットのエンティティ数が上限を超えています: ${entities.size}"
        }
        require(entities.map { it.uuid }.toSet().size == entities.size) {
            "スナップショットに重複するエンティティ UUID があります。"
        }
        require(terrain.size <= TerrainBlockSnapshot.MAX_PER_SNAPSHOT) {
            "スナップショットの地形ブロック数が上限を超えています: ${terrain.size}"
        }
        require(terrain.map { Triple(it.x, it.y, it.z) }.toSet().size == terrain.size) {
            "スナップショットに重複する地形座標があります。"
        }
        require(containers.size <= ContainerSnapshot.MAX_PER_SNAPSHOT) {
            "スナップショットのコンテナ数が上限を超えています: ${containers.size}"
        }
        require(containers.map { Triple(it.x, it.y, it.z) }.toSet().size == containers.size) {
            "スナップショットに重複するコンテナ座標があります。"
        }
        val containerItems = containers.sumOf { it.items.size }
        require(containerItems <= ContainerSnapshot.MAX_ITEMS_PER_SNAPSHOT) {
            "スナップショットのコンテナアイテム数が上限を超えています: $containerItems"
        }
        require(signs.size <= SignSnapshot.MAX_PER_SNAPSHOT) {
            "スナップショットの看板数が上限を超えています: ${signs.size}"
        }
        require(signs.map { Triple(it.x, it.y, it.z) }.toSet().size == signs.size) {
            "スナップショットに重複する看板座標があります。"
        }
        val signLines = signs.sumOf { it.lines.size }
        require(signLines <= SignSnapshot.MAX_TOTAL_LINES) {
            "スナップショットの看板行数が上限を超えています: $signLines"
        }
    }

    /** 既存の [RecordingEvent.fields] へ格納できる平坦なマップへ変換する。 */
    fun toFields(): Map<String, String> {
        val fields = linkedMapOf(
            FIELD_TIMESTAMP to timestampNanos.toString(),
            FIELD_TIME_TICKS to timeTicks.toString(),
            FIELD_RAINING to raining.toString(),
            FIELD_THUNDERING to thundering.toString(),
            FIELD_PLAYER_COUNT to players.size.toString(),
        )
        players.forEachIndexed { index, player ->
            val prefix = "players[$index]."
            fields[prefix + FIELD_PLAYER_UUID] = player.uuid
            fields[prefix + FIELD_PLAYER_NAME] = player.name
            fields[prefix + FIELD_PLAYER_X] = player.x.toString()
            fields[prefix + FIELD_PLAYER_Y] = player.y.toString()
            fields[prefix + FIELD_PLAYER_Z] = player.z.toString()
            fields[prefix + FIELD_PLAYER_YAW] = player.yaw.toString()
            fields[prefix + FIELD_PLAYER_PITCH] = player.pitch.toString()
        }
        // 旧 v1 スナップショットと同じ fields を保つため、空ならキーを追加しない。
        if (entities.isNotEmpty()) {
            fields[FIELD_ENTITY_COUNT] = entities.size.toString()
            entities.forEachIndexed { index, entity ->
                val prefix = "entities[$index]."
                fields[prefix + FIELD_ENTITY_UUID] = entity.uuid
                fields[prefix + FIELD_ENTITY_TYPE] = entity.type
                fields[prefix + FIELD_ENTITY_X] = entity.x.toString()
                fields[prefix + FIELD_ENTITY_Y] = entity.y.toString()
                fields[prefix + FIELD_ENTITY_Z] = entity.z.toString()
                fields[prefix + FIELD_ENTITY_YAW] = entity.yaw.toString()
                fields[prefix + FIELD_ENTITY_PITCH] = entity.pitch.toString()
            }
        }
        if (terrain.isNotEmpty()) {
            fields[FIELD_TERRAIN_COUNT] = terrain.size.toString()
            terrain.forEachIndexed { index, block ->
                val prefix = "terrain[$index]."
                fields[prefix + FIELD_TERRAIN_X] = block.x.toString()
                fields[prefix + FIELD_TERRAIN_Y] = block.y.toString()
                fields[prefix + FIELD_TERRAIN_Z] = block.z.toString()
                fields[prefix + FIELD_TERRAIN_TYPE] = block.type
            }
        }
        if (containers.isNotEmpty()) {
            fields[FIELD_CONTAINER_COUNT] = containers.size.toString()
            containers.forEachIndexed { index, container ->
                val prefix = "containers[$index]."
                fields[prefix + FIELD_CONTAINER_X] = container.x.toString()
                fields[prefix + FIELD_CONTAINER_Y] = container.y.toString()
                fields[prefix + FIELD_CONTAINER_Z] = container.z.toString()
                fields[prefix + FIELD_CONTAINER_TYPE] = container.type
                fields[prefix + FIELD_CONTAINER_ITEM_COUNT] = container.items.size.toString()
                container.items.forEachIndexed { itemIndex, item ->
                    val itemPrefix = "${prefix}items[$itemIndex]."
                    fields[itemPrefix + FIELD_CONTAINER_ITEM_SLOT] = item.slot.toString()
                    fields[itemPrefix + FIELD_CONTAINER_ITEM_MATERIAL] = item.material
                    fields[itemPrefix + FIELD_CONTAINER_ITEM_AMOUNT] = item.amount.toString()
                    writeContainerItemMeta(fields, itemPrefix, item.meta)
                }
            }
        }
        if (signs.isNotEmpty()) {
            fields[FIELD_SIGN_COUNT] = signs.size.toString()
            signs.forEachIndexed { index, sign ->
                val prefix = "signs[$index]."
                fields[prefix + FIELD_SIGN_X] = sign.x.toString()
                fields[prefix + FIELD_SIGN_Y] = sign.y.toString()
                fields[prefix + FIELD_SIGN_Z] = sign.z.toString()
                fields[prefix + FIELD_SIGN_TYPE] = sign.type
                fields[prefix + FIELD_SIGN_LINE_COUNT] = sign.lines.size.toString()
                sign.lines.forEachIndexed { lineIndex, line ->
                    fields["${prefix}lines[$lineIndex]"] = line
                }
            }
        }
        return fields
    }

    companion object {
        private const val FIELD_TIMESTAMP = "timestamp_nanos"
        private const val FIELD_TIME_TICKS = "time_ticks"
        private const val FIELD_RAINING = "raining"
        private const val FIELD_THUNDERING = "thundering"
        private const val FIELD_PLAYER_COUNT = "player_count"

        private const val FIELD_PLAYER_UUID = "uuid"
        private const val FIELD_PLAYER_NAME = "name"
        private const val FIELD_PLAYER_X = "x"
        private const val FIELD_PLAYER_Y = "y"
        private const val FIELD_PLAYER_Z = "z"
        private const val FIELD_PLAYER_YAW = "yaw"
        private const val FIELD_PLAYER_PITCH = "pitch"

        private const val FIELD_ENTITY_COUNT = "entity_count"
        private const val FIELD_ENTITY_UUID = "uuid"
        private const val FIELD_ENTITY_TYPE = "type"
        private const val FIELD_ENTITY_X = "x"
        private const val FIELD_ENTITY_Y = "y"
        private const val FIELD_ENTITY_Z = "z"
        private const val FIELD_ENTITY_YAW = "yaw"
        private const val FIELD_ENTITY_PITCH = "pitch"

        private const val FIELD_TERRAIN_COUNT = "terrain_count"
        private const val FIELD_TERRAIN_X = "x"
        private const val FIELD_TERRAIN_Y = "y"
        private const val FIELD_TERRAIN_Z = "z"
        private const val FIELD_TERRAIN_TYPE = "type"

        private const val FIELD_CONTAINER_COUNT = "container_count"
        private const val FIELD_CONTAINER_X = "x"
        private const val FIELD_CONTAINER_Y = "y"
        private const val FIELD_CONTAINER_Z = "z"
        private const val FIELD_CONTAINER_TYPE = "type"
        private const val FIELD_CONTAINER_ITEM_COUNT = "item_count"
        private const val FIELD_CONTAINER_ITEM_SLOT = "slot"
        private const val FIELD_CONTAINER_ITEM_MATERIAL = "material"
        private const val FIELD_CONTAINER_ITEM_AMOUNT = "amount"
        private const val FIELD_CONTAINER_ITEM_META_NAME = "meta.name"
        private const val FIELD_CONTAINER_ITEM_META_LORE_COUNT = "meta.lore_count"
        private const val FIELD_CONTAINER_ITEM_META_LORE = "meta.lore"
        private const val FIELD_CONTAINER_ITEM_META_CUSTOM_MODEL_DATA = "meta.custom_model_data"
        private const val FIELD_CONTAINER_ITEM_META_DAMAGE = "meta.damage"
        private const val FIELD_CONTAINER_ITEM_META_REPAIR_COST = "meta.repair_cost"
        private const val FIELD_CONTAINER_ITEM_META_UNBREAKABLE = "meta.unbreakable"
        private const val FIELD_CONTAINER_ITEM_META_ITEM_FLAG_COUNT = "meta.item_flag_count"
        private const val FIELD_CONTAINER_ITEM_META_ITEM_FLAGS = "meta.item_flags"
        private const val FIELD_CONTAINER_ITEM_META_ENCHANT_COUNT = "meta.enchant_count"
        private const val FIELD_CONTAINER_ITEM_META_ENCHANTS = "meta.enchants"
        private const val FIELD_CONTAINER_ITEM_META_ENCHANT_KEY = "key"
        private const val FIELD_CONTAINER_ITEM_META_ENCHANT_LEVEL = "level"
        private const val FIELD_CONTAINER_ITEM_META_STORED_ENCHANT_COUNT = "meta.stored_enchant_count"
        private const val FIELD_CONTAINER_ITEM_META_STORED_ENCHANTS = "meta.stored_enchants"
        private const val FIELD_CONTAINER_ITEM_META_HIDE_TOOLTIP = "meta.hide_tooltip"
        private const val FIELD_CONTAINER_ITEM_META_ENCHANTMENT_GLINT_OVERRIDE = "meta.enchantment_glint_override"
        private const val FIELD_CONTAINER_ITEM_META_FIRE_RESISTANT = "meta.fire_resistant"
        private const val FIELD_CONTAINER_ITEM_META_MAX_STACK_SIZE = "meta.max_stack_size"
        private const val FIELD_CONTAINER_ITEM_META_RARITY = "meta.rarity"
        private const val FIELD_CONTAINER_ITEM_META_TOOLTIP_STYLE = "meta.tooltip_style"
        private const val FIELD_CONTAINER_ITEM_META_ITEM_MODEL = "meta.item_model"
        private const val FIELD_CONTAINER_ITEM_META_MAX_DAMAGE = "meta.max_damage"
        private const val FIELD_CONTAINER_ITEM_META_GLIDER = "meta.glider"
        private const val FIELD_CONTAINER_ITEM_META_ENCHANTABLE = "meta.enchantable"

        private const val FIELD_SIGN_COUNT = "sign_count"
        private const val FIELD_SIGN_X = "x"
        private const val FIELD_SIGN_Y = "y"
        private const val FIELD_SIGN_Z = "z"
        private const val FIELD_SIGN_TYPE = "type"
        private const val FIELD_SIGN_LINE_COUNT = "line_count"

        private fun writeContainerItemMeta(
            fields: MutableMap<String, String>,
            itemPrefix: String,
            meta: ContainerItemMetaSnapshot?,
        ) {
            val value = meta?.takeUnless { it.isEmpty() } ?: return
            value.displayName?.let { fields[itemPrefix + FIELD_CONTAINER_ITEM_META_NAME] = it }
            if (value.lore.isNotEmpty()) {
                fields[itemPrefix + FIELD_CONTAINER_ITEM_META_LORE_COUNT] = value.lore.size.toString()
                value.lore.forEachIndexed { index, line ->
                    fields["$itemPrefix$FIELD_CONTAINER_ITEM_META_LORE[$index]"] = line
                }
            }
            value.customModelData?.let { fields[itemPrefix + FIELD_CONTAINER_ITEM_META_CUSTOM_MODEL_DATA] = it.toString() }
            value.damage?.let { fields[itemPrefix + FIELD_CONTAINER_ITEM_META_DAMAGE] = it.toString() }
            value.repairCost?.let { fields[itemPrefix + FIELD_CONTAINER_ITEM_META_REPAIR_COST] = it.toString() }
            if (value.unbreakable) fields[itemPrefix + FIELD_CONTAINER_ITEM_META_UNBREAKABLE] = true.toString()
            if (value.itemFlags.isNotEmpty()) {
                fields[itemPrefix + FIELD_CONTAINER_ITEM_META_ITEM_FLAG_COUNT] = value.itemFlags.size.toString()
                value.itemFlags.forEachIndexed { index, flag ->
                    fields["$itemPrefix$FIELD_CONTAINER_ITEM_META_ITEM_FLAGS[$index]"] = flag
                }
            }
            if (value.enchants.isNotEmpty()) {
                fields[itemPrefix + FIELD_CONTAINER_ITEM_META_ENCHANT_COUNT] = value.enchants.size.toString()
                value.enchants.forEachIndexed { index, enchant ->
                    val enchantPrefix = "$itemPrefix$FIELD_CONTAINER_ITEM_META_ENCHANTS[$index]."
                    fields[enchantPrefix + FIELD_CONTAINER_ITEM_META_ENCHANT_KEY] = enchant.key
                    fields[enchantPrefix + FIELD_CONTAINER_ITEM_META_ENCHANT_LEVEL] = enchant.level.toString()
                }
            }
            if (value.storedEnchants.isNotEmpty()) {
                fields[itemPrefix + FIELD_CONTAINER_ITEM_META_STORED_ENCHANT_COUNT] = value.storedEnchants.size.toString()
                value.storedEnchants.forEachIndexed { index, enchant ->
                    val enchantPrefix = "$itemPrefix$FIELD_CONTAINER_ITEM_META_STORED_ENCHANTS[$index]."
                    fields[enchantPrefix + FIELD_CONTAINER_ITEM_META_ENCHANT_KEY] = enchant.key
                    fields[enchantPrefix + FIELD_CONTAINER_ITEM_META_ENCHANT_LEVEL] = enchant.level.toString()
                }
            }
            if (value.hideTooltip) {
                fields[itemPrefix + FIELD_CONTAINER_ITEM_META_HIDE_TOOLTIP] = true.toString()
            }
            value.enchantmentGlintOverride?.let {
                fields[itemPrefix + FIELD_CONTAINER_ITEM_META_ENCHANTMENT_GLINT_OVERRIDE] = it.toString()
            }
            if (value.fireResistant) {
                fields[itemPrefix + FIELD_CONTAINER_ITEM_META_FIRE_RESISTANT] = true.toString()
            }
            value.maxStackSize?.let {
                fields[itemPrefix + FIELD_CONTAINER_ITEM_META_MAX_STACK_SIZE] = it.toString()
            }
            value.rarity?.let {
                fields[itemPrefix + FIELD_CONTAINER_ITEM_META_RARITY] = it
            }
            value.tooltipStyle?.let {
                fields[itemPrefix + FIELD_CONTAINER_ITEM_META_TOOLTIP_STYLE] = it
            }
            value.itemModel?.let {
                fields[itemPrefix + FIELD_CONTAINER_ITEM_META_ITEM_MODEL] = it
            }
            value.maxDamage?.let {
                fields[itemPrefix + FIELD_CONTAINER_ITEM_META_MAX_DAMAGE] = it.toString()
            }
            if (value.glider) {
                fields[itemPrefix + FIELD_CONTAINER_ITEM_META_GLIDER] = true.toString()
            }
            value.enchantable?.let {
                fields[itemPrefix + FIELD_CONTAINER_ITEM_META_ENCHANTABLE] = it.toString()
            }
        }

        private fun readContainerItemMeta(
            fields: Map<String, String>,
            itemPrefix: String,
        ): ContainerItemMetaSnapshot? {
            val metaPrefix = "${itemPrefix}meta."
            val metaKeys = fields.keys.filter { it.startsWith(metaPrefix) }
            if (metaKeys.isEmpty()) return null

            val recognized = HashSet<String>()

            val displayName = fields[itemPrefix + FIELD_CONTAINER_ITEM_META_NAME]?.also {
                recognized += itemPrefix + FIELD_CONTAINER_ITEM_META_NAME
            }

            val loreCount = readOptionalMetaCount(
                fields, recognized, itemPrefix + FIELD_CONTAINER_ITEM_META_LORE_COUNT,
                "Lore 行数", ContainerItemMetaSnapshot.MAX_LORE_LINES,
            )
            val lore = ArrayList<String>(loreCount)
            repeat(loreCount) { index ->
                val key = "$itemPrefix$FIELD_CONTAINER_ITEM_META_LORE[$index]"
                val line = fields[key]
                    ?: throw IllegalArgumentException("コンテナアイテムの Lore が不足しています: $key")
                recognized += key
                lore += line
            }
            val loreExtra = "$itemPrefix$FIELD_CONTAINER_ITEM_META_LORE[$loreCount]"
            if (fields.containsKey(loreExtra)) {
                throw IllegalArgumentException("コンテナアイテムの Lore 行数と実際の内容が一致しません。")
            }

            val customModelData = readOptionalMetaInt(
                fields, recognized, itemPrefix + FIELD_CONTAINER_ITEM_META_CUSTOM_MODEL_DATA, "CustomModelData",
            )
            val damage = readOptionalMetaInt(
                fields, recognized, itemPrefix + FIELD_CONTAINER_ITEM_META_DAMAGE, "ダメージ",
            )
            val repairCost = readOptionalMetaInt(
                fields, recognized, itemPrefix + FIELD_CONTAINER_ITEM_META_REPAIR_COST, "修復コスト",
            )
            val unbreakable = readOptionalMetaBoolean(
                fields, recognized, itemPrefix + FIELD_CONTAINER_ITEM_META_UNBREAKABLE, "不可壊フラグ",
            ) ?: false

            val flagCount = readOptionalMetaCount(
                fields, recognized, itemPrefix + FIELD_CONTAINER_ITEM_META_ITEM_FLAG_COUNT,
                "ItemFlag 数", ContainerItemMetaSnapshot.MAX_ITEM_FLAGS,
            )
            val itemFlags = ArrayList<String>(flagCount)
            repeat(flagCount) { index ->
                val key = "$itemPrefix$FIELD_CONTAINER_ITEM_META_ITEM_FLAGS[$index]"
                val flag = fields[key]
                    ?: throw IllegalArgumentException("コンテナアイテムの ItemFlag が不足しています: $key")
                recognized += key
                itemFlags += flag
            }
            val flagExtra = "$itemPrefix$FIELD_CONTAINER_ITEM_META_ITEM_FLAGS[$flagCount]"
            if (fields.containsKey(flagExtra)) {
                throw IllegalArgumentException("コンテナアイテムの ItemFlag 数と実際の内容が一致しません。")
            }

            val enchantCount = readOptionalMetaCount(
                fields, recognized, itemPrefix + FIELD_CONTAINER_ITEM_META_ENCHANT_COUNT,
                "エンチャント数", ContainerItemMetaSnapshot.MAX_ENCHANTS,
            )
            val enchants = ArrayList<ContainerItemEnchantmentSnapshot>(enchantCount)
            repeat(enchantCount) { index ->
                val enchantPrefix = "$itemPrefix$FIELD_CONTAINER_ITEM_META_ENCHANTS[$index]."
                val keyKey = enchantPrefix + FIELD_CONTAINER_ITEM_META_ENCHANT_KEY
                val levelKey = enchantPrefix + FIELD_CONTAINER_ITEM_META_ENCHANT_LEVEL
                val enchantKey = fields[keyKey]
                    ?: throw IllegalArgumentException("コンテナアイテムのエンチャント情報が不足しています: $keyKey")
                val levelText = fields[levelKey]
                    ?: throw IllegalArgumentException("コンテナアイテムのエンチャント情報が不足しています: $levelKey")
                recognized += keyKey
                recognized += levelKey
                val level = levelText.toIntOrNull()
                    ?: throw IllegalArgumentException("コンテナアイテムのエンチャントレベルが不正です: $levelKey")
                enchants += ContainerItemEnchantmentSnapshot(enchantKey, level)
            }
            val enchantExtra = "$itemPrefix$FIELD_CONTAINER_ITEM_META_ENCHANTS[$enchantCount].key"
            if (fields.containsKey(enchantExtra)) {
                throw IllegalArgumentException("コンテナアイテムのエンチャント数と実際の内容が一致しません。")
            }

            val storedEnchantCount = readOptionalMetaCount(
                fields, recognized, itemPrefix + FIELD_CONTAINER_ITEM_META_STORED_ENCHANT_COUNT,
                "格納エンチャント数", ContainerItemMetaSnapshot.MAX_STORED_ENCHANTS,
            )
            val storedEnchants = ArrayList<ContainerItemEnchantmentSnapshot>(storedEnchantCount)
            repeat(storedEnchantCount) { index ->
                val enchantPrefix = "$itemPrefix$FIELD_CONTAINER_ITEM_META_STORED_ENCHANTS[$index]."
                val keyKey = enchantPrefix + FIELD_CONTAINER_ITEM_META_ENCHANT_KEY
                val levelKey = enchantPrefix + FIELD_CONTAINER_ITEM_META_ENCHANT_LEVEL
                val enchantKey = fields[keyKey]
                    ?: throw IllegalArgumentException("コンテナアイテムの格納エンチャント情報が不足しています: $keyKey")
                val levelText = fields[levelKey]
                    ?: throw IllegalArgumentException("コンテナアイテムの格納エンチャント情報が不足しています: $levelKey")
                recognized += keyKey
                recognized += levelKey
                val level = levelText.toIntOrNull()
                    ?: throw IllegalArgumentException("コンテナアイテムの格納エンチャントレベルが不正です: $levelKey")
                storedEnchants += ContainerItemEnchantmentSnapshot(enchantKey, level)
            }
            val storedEnchantExtra = "$itemPrefix$FIELD_CONTAINER_ITEM_META_STORED_ENCHANTS[$storedEnchantCount].key"
            if (fields.containsKey(storedEnchantExtra)) {
                throw IllegalArgumentException("コンテナアイテムの格納エンチャント数と実際の内容が一致しません。")
            }

            val hideTooltip = readOptionalMetaBoolean(
                fields, recognized, itemPrefix + FIELD_CONTAINER_ITEM_META_HIDE_TOOLTIP, "ツールチップ非表示",
            ) ?: false
            val enchantmentGlintOverride = readOptionalMetaBoolean(
                fields, recognized, itemPrefix + FIELD_CONTAINER_ITEM_META_ENCHANTMENT_GLINT_OVERRIDE, "エンチャント光沢上書き",
            )
            val fireResistant = readOptionalMetaBoolean(
                fields, recognized, itemPrefix + FIELD_CONTAINER_ITEM_META_FIRE_RESISTANT, "耐火フラグ",
            ) ?: false
            val maxStackSize = readOptionalMetaInt(
                fields, recognized, itemPrefix + FIELD_CONTAINER_ITEM_META_MAX_STACK_SIZE, "最大スタック数",
            )
            val rarity = fields[itemPrefix + FIELD_CONTAINER_ITEM_META_RARITY]?.also {
                recognized += itemPrefix + FIELD_CONTAINER_ITEM_META_RARITY
            }
            val tooltipStyle = fields[itemPrefix + FIELD_CONTAINER_ITEM_META_TOOLTIP_STYLE]?.also {
                recognized += itemPrefix + FIELD_CONTAINER_ITEM_META_TOOLTIP_STYLE
            }
            val itemModel = fields[itemPrefix + FIELD_CONTAINER_ITEM_META_ITEM_MODEL]?.also {
                recognized += itemPrefix + FIELD_CONTAINER_ITEM_META_ITEM_MODEL
            }
            val maxDamage = readOptionalMetaInt(
                fields, recognized, itemPrefix + FIELD_CONTAINER_ITEM_META_MAX_DAMAGE, "最大耐久値",
            )
            val glider = readOptionalMetaBoolean(
                fields, recognized, itemPrefix + FIELD_CONTAINER_ITEM_META_GLIDER, "グライダー",
            ) ?: false
            val enchantable = readOptionalMetaInt(
                fields, recognized, itemPrefix + FIELD_CONTAINER_ITEM_META_ENCHANTABLE, "エンチャント適性",
            )

            val unknown = metaKeys.firstOrNull { it !in recognized }
            if (unknown != null) {
                throw IllegalArgumentException("コンテナアイテムのメタデータに未知のキーがあります: $unknown")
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
            fields: Map<String, String>,
            recognized: MutableSet<String>,
            key: String,
            label: String,
            max: Int,
        ): Int {
            val text = fields[key] ?: return 0
            recognized += key
            val count = text.toIntOrNull()
                ?: throw IllegalArgumentException("コンテナアイテムの $label が不正です: $key")
            require(count in 0..max) { "コンテナアイテムの $label が不正です: $count" }
            return count
        }

        private fun readOptionalMetaInt(
            fields: Map<String, String>,
            recognized: MutableSet<String>,
            key: String,
            label: String,
        ): Int? {
            val text = fields[key] ?: return null
            recognized += key
            return text.toIntOrNull()
                ?: throw IllegalArgumentException("コンテナアイテムの $label が不正です: $key")
        }

        private fun readOptionalMetaBoolean(
            fields: Map<String, String>,
            recognized: MutableSet<String>,
            key: String,
            label: String,
        ): Boolean? {
            val text = fields[key] ?: return null
            recognized += key
            return text.toBooleanStrictOrNull()
                ?: throw IllegalArgumentException("コンテナアイテムの $label が不正です: $key")
        }

        /**
         * [toFields] で平坦化された追加情報からスナップショットを復元する。
         *
         * 必須キーが不足している場合はスナップショットではないと判断して null を返す。
         * 数値・真偽値・プレイヤー情報が不正な場合は日本語の [IllegalArgumentException] を投げる。
         */
        fun fromFields(world: String?, fields: Map<String, String>): RecordingSnapshot? {
            if (world.isNullOrBlank()) return null

            val timestampText = fields[FIELD_TIMESTAMP] ?: return null
            val timeTicksText = fields[FIELD_TIME_TICKS] ?: return null
            val rainingText = fields[FIELD_RAINING] ?: return null
            val thunderingText = fields[FIELD_THUNDERING] ?: return null
            val playerCountText = fields[FIELD_PLAYER_COUNT] ?: return null

            val timestampNanos = timestampText.toLongOrNull()
                ?: throw IllegalArgumentException("スナップショットの記録時刻が不正です: $timestampText")
            val timeTicks = timeTicksText.toLongOrNull()
                ?: throw IllegalArgumentException("スナップショットのワールド時刻が不正です: $timeTicksText")
            val raining = rainingText.toBooleanStrictOrNull()
                ?: throw IllegalArgumentException("スナップショットの降雨状態が不正です: $rainingText")
            val thundering = thunderingText.toBooleanStrictOrNull()
                ?: throw IllegalArgumentException("スナップショットの雷雨状態が不正です: $thunderingText")
            val playerCount = playerCountText.toIntOrNull()
                ?: throw IllegalArgumentException("スナップショットのプレイヤー数が不正です: $playerCountText")
            require(playerCount >= 0) { "スナップショットのプレイヤー数が不正です: $playerCount" }

            val players = ArrayList<PlayerSnapshot>(playerCount)
            repeat(playerCount) { index ->
                val prefix = "players[$index]."
                fun required(key: String): String = fields[prefix + key]
                    ?: throw IllegalArgumentException("スナップショットのプレイヤー情報が不足しています: $prefix$key")

                val uuid = required(FIELD_PLAYER_UUID)
                val name = required(FIELD_PLAYER_NAME)
                val x = required(FIELD_PLAYER_X).toDoubleOrNull()
                    ?: throw IllegalArgumentException("スナップショットの X 座標が不正です: $prefix$FIELD_PLAYER_X")
                val y = required(FIELD_PLAYER_Y).toDoubleOrNull()
                    ?: throw IllegalArgumentException("スナップショットの Y 座標が不正です: $prefix$FIELD_PLAYER_Y")
                val z = required(FIELD_PLAYER_Z).toDoubleOrNull()
                    ?: throw IllegalArgumentException("スナップショットの Z 座標が不正です: $prefix$FIELD_PLAYER_Z")
                val yaw = required(FIELD_PLAYER_YAW).toFloatOrNull()
                    ?: throw IllegalArgumentException("スナップショットのヨーが不正です: $prefix$FIELD_PLAYER_YAW")
                val pitch = required(FIELD_PLAYER_PITCH).toFloatOrNull()
                    ?: throw IllegalArgumentException("スナップショットのピッチが不正です: $prefix$FIELD_PLAYER_PITCH")
                players.add(PlayerSnapshot(uuid, name, x, y, z, yaw, pitch))
            }

            if (fields.containsKey("players[$playerCount].uuid")) {
                throw IllegalArgumentException("スナップショットのプレイヤー数と実際の内容が一致しません。")
            }

            val entityCountText = fields[FIELD_ENTITY_COUNT]
            val entityCount = if (entityCountText == null) {
                0
            } else {
                entityCountText.toIntOrNull()
                    ?: throw IllegalArgumentException("スナップショットのエンティティ数が不正です: $entityCountText")
            }
            require(entityCount in 0..EntitySnapshot.MAX_PER_SNAPSHOT) {
                "スナップショットのエンティティ数が不正です: $entityCount"
            }

            val entities = ArrayList<EntitySnapshot>(entityCount)
            repeat(entityCount) { index ->
                val prefix = "entities[$index]."
                fun required(key: String): String = fields[prefix + key]
                    ?: throw IllegalArgumentException("スナップショットのエンティティ情報が不足しています: $prefix$key")

                val uuid = required(FIELD_ENTITY_UUID)
                val type = required(FIELD_ENTITY_TYPE)
                val x = required(FIELD_ENTITY_X).toDoubleOrNull()
                    ?: throw IllegalArgumentException("スナップショットのエンティティ X 座標が不正です: $prefix$FIELD_ENTITY_X")
                val y = required(FIELD_ENTITY_Y).toDoubleOrNull()
                    ?: throw IllegalArgumentException("スナップショットのエンティティ Y 座標が不正です: $prefix$FIELD_ENTITY_Y")
                val z = required(FIELD_ENTITY_Z).toDoubleOrNull()
                    ?: throw IllegalArgumentException("スナップショットのエンティティ Z 座標が不正です: $prefix$FIELD_ENTITY_Z")
                val yaw = required(FIELD_ENTITY_YAW).toFloatOrNull()
                    ?: throw IllegalArgumentException("スナップショットのエンティティヨーが不正です: $prefix$FIELD_ENTITY_YAW")
                val pitch = required(FIELD_ENTITY_PITCH).toFloatOrNull()
                    ?: throw IllegalArgumentException("スナップショットのエンティティピッチが不正です: $prefix$FIELD_ENTITY_PITCH")
                entities.add(EntitySnapshot(uuid, type, x, y, z, yaw, pitch))
            }
            if (fields.containsKey("entities[$entityCount].uuid")) {
                throw IllegalArgumentException("スナップショットのエンティティ数と実際の内容が一致しません。")
            }

            val terrainCountText = fields[FIELD_TERRAIN_COUNT]
            val terrainCount = if (terrainCountText == null) {
                0
            } else {
                terrainCountText.toIntOrNull()
                    ?: throw IllegalArgumentException("スナップショットの地形ブロック数が不正です: $terrainCountText")
            }
            require(terrainCount in 0..TerrainBlockSnapshot.MAX_PER_SNAPSHOT) {
                "スナップショットの地形ブロック数が不正です: $terrainCount"
            }

            val terrain = ArrayList<TerrainBlockSnapshot>(terrainCount)
            repeat(terrainCount) { index ->
                val prefix = "terrain[$index]."
                fun required(key: String): String = fields[prefix + key]
                    ?: throw IllegalArgumentException("スナップショットの地形情報が不足しています: $prefix$key")

                val x = required(FIELD_TERRAIN_X).toIntOrNull()
                    ?: throw IllegalArgumentException("スナップショットの地形 X 座標が不正です: $prefix$FIELD_TERRAIN_X")
                val y = required(FIELD_TERRAIN_Y).toIntOrNull()
                    ?: throw IllegalArgumentException("スナップショットの地形 Y 座標が不正です: $prefix$FIELD_TERRAIN_Y")
                val z = required(FIELD_TERRAIN_Z).toIntOrNull()
                    ?: throw IllegalArgumentException("スナップショットの地形 Z 座標が不正です: $prefix$FIELD_TERRAIN_Z")
                val type = required(FIELD_TERRAIN_TYPE)
                terrain.add(TerrainBlockSnapshot(x, y, z, type))
            }
            if (fields.containsKey("terrain[$terrainCount].x")) {
                throw IllegalArgumentException("スナップショットの地形ブロック数と実際の内容が一致しません。")
            }

            val containerCountText = fields[FIELD_CONTAINER_COUNT]
            val containerCount = if (containerCountText == null) {
                0
            } else {
                containerCountText.toIntOrNull()
                    ?: throw IllegalArgumentException("スナップショットのコンテナ数が不正です: $containerCountText")
            }
            require(containerCount in 0..ContainerSnapshot.MAX_PER_SNAPSHOT) {
                "スナップショットのコンテナ数が不正です: $containerCount"
            }

            val containers = ArrayList<ContainerSnapshot>(containerCount)
            repeat(containerCount) { index ->
                val prefix = "containers[$index]."
                fun required(key: String): String = fields[prefix + key]
                    ?: throw IllegalArgumentException("スナップショットのコンテナ情報が不足しています: $prefix$key")

                val x = required(FIELD_CONTAINER_X).toIntOrNull()
                    ?: throw IllegalArgumentException("スナップショットのコンテナ X 座標が不正です: $prefix$FIELD_CONTAINER_X")
                val y = required(FIELD_CONTAINER_Y).toIntOrNull()
                    ?: throw IllegalArgumentException("スナップショットのコンテナ Y 座標が不正です: $prefix$FIELD_CONTAINER_Y")
                val z = required(FIELD_CONTAINER_Z).toIntOrNull()
                    ?: throw IllegalArgumentException("スナップショットのコンテナ Z 座標が不正です: $prefix$FIELD_CONTAINER_Z")
                val type = required(FIELD_CONTAINER_TYPE)
                val itemCount = required(FIELD_CONTAINER_ITEM_COUNT).toIntOrNull()
                    ?: throw IllegalArgumentException("スナップショットのコンテナアイテム数が不正です: $prefix$FIELD_CONTAINER_ITEM_COUNT")
                require(itemCount in 0..ContainerSnapshot.MAX_ITEMS_PER_CONTAINER) {
                    "スナップショットのコンテナアイテム数が不正です: $itemCount"
                }

                val items = ArrayList<ContainerItemSnapshot>(itemCount)
                repeat(itemCount) { itemIndex ->
                    val itemPrefix = "${prefix}items[$itemIndex]."
                    fun requiredItem(key: String): String = fields[itemPrefix + key]
                        ?: throw IllegalArgumentException(
                            "スナップショットのコンテナアイテム情報が不足しています: $itemPrefix$key",
                        )

                    val slot = requiredItem(FIELD_CONTAINER_ITEM_SLOT).toIntOrNull()
                        ?: throw IllegalArgumentException("コンテナアイテムのスロットが不正です: $itemPrefix$FIELD_CONTAINER_ITEM_SLOT")
                    val material = requiredItem(FIELD_CONTAINER_ITEM_MATERIAL)
                    val amount = requiredItem(FIELD_CONTAINER_ITEM_AMOUNT).toIntOrNull()
                        ?: throw IllegalArgumentException("コンテナアイテムの個数が不正です: $itemPrefix$FIELD_CONTAINER_ITEM_AMOUNT")
                    val meta = readContainerItemMeta(fields, itemPrefix)
                    items.add(ContainerItemSnapshot(slot, material, amount, meta))
                }
                if (fields.containsKey("${prefix}items[$itemCount].slot")) {
                    throw IllegalArgumentException("スナップショットのコンテナアイテム数と実際の内容が一致しません。")
                }
                containers.add(ContainerSnapshot(x, y, z, type, items.toList()))
            }
            if (fields.containsKey("containers[$containerCount].x")) {
                throw IllegalArgumentException("スナップショットのコンテナ数と実際の内容が一致しません。")
            }

            val signCountText = fields[FIELD_SIGN_COUNT]
            val signCount = if (signCountText == null) {
                0
            } else {
                signCountText.toIntOrNull()
                    ?: throw IllegalArgumentException("スナップショットの看板数が不正です: $signCountText")
            }
            require(signCount in 0..SignSnapshot.MAX_PER_SNAPSHOT) {
                "スナップショットの看板数が不正です: $signCount"
            }

            val signs = ArrayList<SignSnapshot>(signCount)
            repeat(signCount) { index ->
                val prefix = "signs[$index]."
                fun required(key: String): String = fields[prefix + key]
                    ?: throw IllegalArgumentException("スナップショットの看板情報が不足しています: $prefix$key")

                val x = required(FIELD_SIGN_X).toIntOrNull()
                    ?: throw IllegalArgumentException("スナップショットの看板 X 座標が不正です: $prefix$FIELD_SIGN_X")
                val y = required(FIELD_SIGN_Y).toIntOrNull()
                    ?: throw IllegalArgumentException("スナップショットの看板 Y 座標が不正です: $prefix$FIELD_SIGN_Y")
                val z = required(FIELD_SIGN_Z).toIntOrNull()
                    ?: throw IllegalArgumentException("スナップショットの看板 Z 座標が不正です: $prefix$FIELD_SIGN_Z")
                val type = required(FIELD_SIGN_TYPE)
                val lineCount = required(FIELD_SIGN_LINE_COUNT).toIntOrNull()
                    ?: throw IllegalArgumentException("スナップショットの看板行数が不正です: $prefix$FIELD_SIGN_LINE_COUNT")
                require(lineCount in 0..SignSnapshot.MAX_LINES) {
                    "スナップショットの看板行数が不正です: $lineCount"
                }

                val lines = ArrayList<String>(lineCount)
                repeat(lineCount) { lineIndex ->
                    lines += fields["${prefix}lines[$lineIndex]"]
                        ?: throw IllegalArgumentException(
                            "スナップショットの看板行が不足しています: ${prefix}lines[$lineIndex]",
                        )
                }
                if (fields.containsKey("${prefix}lines[$lineCount]")) {
                    throw IllegalArgumentException("スナップショットの看板行数と実際の内容が一致しません。")
                }
                signs.add(SignSnapshot(x, y, z, type, lines.toList()))
            }
            if (fields.containsKey("signs[$signCount].x")) {
                throw IllegalArgumentException("スナップショットの看板数と実際の内容が一致しません。")
            }

            return RecordingSnapshot(
                timestampNanos,
                world,
                timeTicks,
                raining,
                thundering,
                players,
                entities,
                terrain,
                containers,
                signs,
            )
        }
    }
}
