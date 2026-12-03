package com.woxloi.serverreplay.recording.session

import com.woxloi.serverreplay.recording.movement.EntityMovementLimits
import com.woxloi.serverreplay.recording.movement.PlayerMovementLimits
import com.woxloi.serverreplay.recording.snapshot.ContainerItemSnapshot
import com.woxloi.serverreplay.recording.snapshot.ContainerSnapshot

/**
 * イベント取得側から渡された値を、記録セッションへ渡す変換層。
 *
 * Bukkit のオブジェクトは受け取らず、文字列と整数だけを受け取る。
 * これにより、記録内容をサーバーなしで検証できる。
 *
 * 現在の対象は参加・退出・ブロック破壊・ブロック設置、opt-in のチャット本文、
 * コンテナ操作後のスロット要約、検証済みのプレイヤー移動サンプルである。
 * 移動は呼び出し側で間引きしてから渡し、1 件ごとに上限と有限値を検証する。
 */
class EventRecorder(private val session: RecordingSession) {

    fun playerJoin(playerName: String, world: String?) {
        session.record(
            type = TYPE_PLAYER_JOIN,
            world = world,
            fields = mapOf(FIELD_PLAYER to playerName),
        )
    }

    fun playerQuit(playerName: String, world: String?) {
        session.record(
            type = TYPE_PLAYER_QUIT,
            world = world,
            fields = mapOf(FIELD_PLAYER to playerName),
        )
    }

    /**
     * 1 時点のプレイヤー姿勢を記録する。
     *
     * 呼び出し側の間引きを前提とし、ここでは UUID の正規形、有限値、座標と回転の範囲を検証する。
     * 不正な値はセッションへ渡さず、理由付きで拒否する。
     */
    fun playerMove(
        playerName: String,
        world: String?,
        uuid: String,
        x: Double,
        y: Double,
        z: Double,
        yaw: Float,
        pitch: Float,
    ) {
        require(isSafeText(playerName, MAX_NAME_LENGTH)) {
            "移動プレイヤー名が不正です: $playerName"
        }
        require(world == null || isSafeText(world, MAX_WORLD_LENGTH)) {
            "移動のワールド名が不正です: $world"
        }
        val canonicalUuid = PlayerMovementLimits.canonicalUuid(uuid)
            ?: throw IllegalArgumentException("移動プレイヤーの UUID が不正です: $uuid")
        require(PlayerMovementLimits.isValidCoordinate(x, y, z)) {
            "移動プレイヤーの座標が不正です: $playerName"
        }
        require(PlayerMovementLimits.isValidRotation(yaw, pitch)) {
            "移動プレイヤーの回転が不正です: $playerName"
        }
        session.record(
            type = TYPE_PLAYER_MOVE,
            world = world,
            fields = mapOf(
                FIELD_PLAYER to playerName,
                FIELD_UUID to canonicalUuid,
                FIELD_X to x.toString(),
                FIELD_Y to y.toString(),
                FIELD_Z to z.toString(),
                FIELD_YAW to PlayerMovementLimits.normalizeYaw(yaw).toString(),
                FIELD_PITCH to pitch.toString(),
            ),
        )
    }

    /**
     * 1 時点のエンティティ姿勢を記録する。
     *
     * 呼び出し側の間引きを前提とし、UUID、種別、有限値、座標と回転の範囲を検証する。
     * 不正な値はセッションへ渡さず、理由付きで拒否する。
     */
    fun entityMove(
        world: String?,
        uuid: String,
        type: String,
        x: Double,
        y: Double,
        z: Double,
        yaw: Float,
        pitch: Float,
    ) {
        require(world == null || isSafeText(world, MAX_WORLD_LENGTH)) {
            "エンティティ移動のワールド名が不正です: $world"
        }
        val canonicalUuid = EntityMovementLimits.canonicalUuid(uuid)
            ?: throw IllegalArgumentException("移動エンティティの UUID が不正です: $uuid")
        require(EntityMovementLimits.isValidType(type)) {
            "移動エンティティの種別が不正です: $type"
        }
        require(EntityMovementLimits.isValidCoordinate(x, y, z)) {
            "移動エンティティの座標が不正です: $type"
        }
        require(EntityMovementLimits.isValidRotation(yaw, pitch)) {
            "移動エンティティの回転が不正です: $type"
        }
        session.record(
            type = TYPE_ENTITY_MOVE,
            world = world,
            fields = mapOf(
                FIELD_UUID to canonicalUuid,
                FIELD_ENTITY_TYPE to type,
                FIELD_X to x.toString(),
                FIELD_Y to y.toString(),
                FIELD_Z to z.toString(),
                FIELD_YAW to EntityMovementLimits.normalizeYaw(yaw).toString(),
                FIELD_PITCH to pitch.toString(),
            ),
        )
    }

    /** チャット本文を記録する。空、制御文字、上限超過はすべて拒否する。 */
    fun playerChat(playerName: String, world: String?, message: String) {
        require(isSafeText(playerName, MAX_NAME_LENGTH)) {
            "チャット発言者名が不正です: $playerName"
        }
        require(world == null || isSafeText(world, MAX_WORLD_LENGTH)) {
            "チャットのワールド名が不正です: $world"
        }
        require(isSafeText(message, MAX_MESSAGE_LENGTH)) {
            "チャット本文が空、制御文字を含む、または上限を超えています。"
        }
        session.record(
            type = TYPE_PLAYER_CHAT,
            world = world,
            fields = mapOf(FIELD_PLAYER to playerName, FIELD_MESSAGE to message),
        )
    }

    fun blockBreak(playerName: String, world: String?, blockType: String, x: Int, y: Int, z: Int) {
        session.record(
            type = TYPE_BLOCK_BREAK,
            world = world,
            fields = blockFields(playerName, blockType, x, y, z),
        )
    }

    fun blockPlace(playerName: String, world: String?, blockType: String, x: Int, y: Int, z: Int) {
        session.record(
            type = TYPE_BLOCK_PLACE,
            world = world,
            fields = blockFields(playerName, blockType, x, y, z),
        )
    }

    /**
     * コンテナ操作後の全スロットを記録する。
     *
     * NBT やアイテムメタデータは扱わず、非空スロットの Material.name と個数だけを渡す。
     * 座標、種別、スロット、個数が不正なら記録しない。
     */
    fun containerChange(
        playerName: String,
        world: String?,
        blockType: String,
        x: Int,
        y: Int,
        z: Int,
        items: List<ContainerItemSnapshot>,
    ) {
        require(isSafeText(playerName, MAX_NAME_LENGTH)) {
            "コンテナ操作者の名前が不正です: $playerName"
        }
        require(world == null || isSafeText(world, MAX_WORLD_LENGTH)) {
            "コンテナ操作のワールド名が不正です: $world"
        }
        // コンテナ要約の既存検証をそのまま使い、不正値を記録境界で拒否する。
        ContainerSnapshot(x, y, z, blockType, items)
        session.record(
            type = TYPE_CONTAINER_CHANGE,
            world = world,
            fields = containerChangeFields(playerName, blockType, x, y, z, items),
        )
    }

    private fun blockFields(playerName: String, blockType: String, x: Int, y: Int, z: Int) = mapOf(
        FIELD_PLAYER to playerName,
        FIELD_BLOCK_TYPE to blockType,
        FIELD_X to x.toString(),
        FIELD_Y to y.toString(),
        FIELD_Z to z.toString(),
    )

    companion object {
        const val TYPE_PLAYER_JOIN = "PLAYER_JOIN"
        const val TYPE_PLAYER_QUIT = "PLAYER_QUIT"
        const val TYPE_PLAYER_MOVE = "PLAYER_MOVE"
        const val TYPE_ENTITY_MOVE = "ENTITY_MOVE"
        const val TYPE_PLAYER_CHAT = "PLAYER_CHAT"
        const val TYPE_BLOCK_BREAK = "BLOCK_BREAK"
        const val TYPE_BLOCK_PLACE = "BLOCK_PLACE"
        const val TYPE_CONTAINER_CHANGE = "CONTAINER_CHANGE"

        const val FIELD_PLAYER = "player"
        const val FIELD_UUID = "uuid"
        const val FIELD_ENTITY_TYPE = "type"
        const val FIELD_YAW = "yaw"
        const val FIELD_PITCH = "pitch"
        const val FIELD_MESSAGE = "message"
        const val FIELD_BLOCK_TYPE = "block_type"
        const val FIELD_X = "x"
        const val FIELD_Y = "y"
        const val FIELD_Z = "z"
        const val FIELD_ITEM_COUNT = "item_count"
        const val FIELD_ITEM_SLOT = "slot"
        const val FIELD_ITEM_MATERIAL = "material"
        const val FIELD_ITEM_AMOUNT = "amount"
        const val FIELD_ITEM_META_NAME = "meta.name"
        const val FIELD_ITEM_META_LORE_COUNT = "meta.lore_count"
        const val FIELD_ITEM_META_LORE = "meta.lore"
        const val FIELD_ITEM_META_CUSTOM_MODEL_DATA = "meta.custom_model_data"
        const val FIELD_ITEM_META_DAMAGE = "meta.damage"
        const val FIELD_ITEM_META_REPAIR_COST = "meta.repair_cost"
        const val FIELD_ITEM_META_UNBREAKABLE = "meta.unbreakable"
        const val FIELD_ITEM_META_ITEM_FLAG_COUNT = "meta.item_flag_count"
        const val FIELD_ITEM_META_ITEM_FLAGS = "meta.item_flags"
        const val FIELD_ITEM_META_ENCHANT_COUNT = "meta.enchant_count"
        const val FIELD_ITEM_META_ENCHANTS = "meta.enchants"
        const val FIELD_ITEM_META_ENCHANT_KEY = "key"
        const val FIELD_ITEM_META_ENCHANT_LEVEL = "level"
        const val FIELD_ITEM_META_STORED_ENCHANT_COUNT = "meta.stored_enchant_count"
        const val FIELD_ITEM_META_STORED_ENCHANTS = "meta.stored_enchants"
        const val FIELD_ITEM_META_HIDE_TOOLTIP = "meta.hide_tooltip"
        const val FIELD_ITEM_META_ENCHANTMENT_GLINT_OVERRIDE = "meta.enchantment_glint_override"
        const val FIELD_ITEM_META_FIRE_RESISTANT = "meta.fire_resistant"
        const val FIELD_ITEM_META_MAX_STACK_SIZE = "meta.max_stack_size"
        const val FIELD_ITEM_META_RARITY = "meta.rarity"
        const val FIELD_ITEM_META_TOOLTIP_STYLE = "meta.tooltip_style"
        const val FIELD_ITEM_META_ITEM_MODEL = "meta.item_model"
        const val FIELD_ITEM_META_MAX_DAMAGE = "meta.max_damage"
        const val FIELD_ITEM_META_GLIDER = "meta.glider"
        const val FIELD_ITEM_META_ENCHANTABLE = "meta.enchantable"

        const val MAX_NAME_LENGTH = 64
        const val MAX_WORLD_LENGTH = 64
        const val MAX_MESSAGE_LENGTH = 256

        /** [containerChange] がセッションへ渡す平坦な fields を組み立てる。 */
        fun containerChangeFields(
            playerName: String,
            blockType: String,
            x: Int,
            y: Int,
            z: Int,
            items: List<ContainerItemSnapshot>,
        ): Map<String, String> {
            val fields = linkedMapOf(
                FIELD_PLAYER to playerName,
                FIELD_BLOCK_TYPE to blockType,
                FIELD_X to x.toString(),
                FIELD_Y to y.toString(),
                FIELD_Z to z.toString(),
                FIELD_ITEM_COUNT to items.size.toString(),
            )
            items.forEachIndexed { index, item ->
                val prefix = "items[$index]."
                fields[prefix + FIELD_ITEM_SLOT] = item.slot.toString()
                fields[prefix + FIELD_ITEM_MATERIAL] = item.material
                fields[prefix + FIELD_ITEM_AMOUNT] = item.amount.toString()
                writeContainerItemMeta(fields, prefix, item.meta)
            }
            return fields
        }

        private fun writeContainerItemMeta(
            fields: MutableMap<String, String>,
            itemPrefix: String,
            meta: com.woxloi.serverreplay.recording.snapshot.ContainerItemMetaSnapshot?,
        ) {
            val value = meta?.takeUnless { it.isEmpty() } ?: return
            value.displayName?.let { fields[itemPrefix + FIELD_ITEM_META_NAME] = it }
            if (value.lore.isNotEmpty()) {
                fields[itemPrefix + FIELD_ITEM_META_LORE_COUNT] = value.lore.size.toString()
                value.lore.forEachIndexed { index, line ->
                    fields["$itemPrefix$FIELD_ITEM_META_LORE[$index]"] = line
                }
            }
            value.customModelData?.let { fields[itemPrefix + FIELD_ITEM_META_CUSTOM_MODEL_DATA] = it.toString() }
            value.damage?.let { fields[itemPrefix + FIELD_ITEM_META_DAMAGE] = it.toString() }
            value.repairCost?.let { fields[itemPrefix + FIELD_ITEM_META_REPAIR_COST] = it.toString() }
            if (value.unbreakable) fields[itemPrefix + FIELD_ITEM_META_UNBREAKABLE] = true.toString()
            if (value.itemFlags.isNotEmpty()) {
                fields[itemPrefix + FIELD_ITEM_META_ITEM_FLAG_COUNT] = value.itemFlags.size.toString()
                value.itemFlags.forEachIndexed { index, flag ->
                    fields["$itemPrefix$FIELD_ITEM_META_ITEM_FLAGS[$index]"] = flag
                }
            }
            if (value.enchants.isNotEmpty()) {
                fields[itemPrefix + FIELD_ITEM_META_ENCHANT_COUNT] = value.enchants.size.toString()
                value.enchants.forEachIndexed { index, enchant ->
                    val enchantPrefix = "$itemPrefix$FIELD_ITEM_META_ENCHANTS[$index]."
                    fields[enchantPrefix + FIELD_ITEM_META_ENCHANT_KEY] = enchant.key
                    fields[enchantPrefix + FIELD_ITEM_META_ENCHANT_LEVEL] = enchant.level.toString()
                }
            }
            if (value.storedEnchants.isNotEmpty()) {
                fields[itemPrefix + FIELD_ITEM_META_STORED_ENCHANT_COUNT] = value.storedEnchants.size.toString()
                value.storedEnchants.forEachIndexed { index, enchant ->
                    val enchantPrefix = "$itemPrefix$FIELD_ITEM_META_STORED_ENCHANTS[$index]."
                    fields[enchantPrefix + FIELD_ITEM_META_ENCHANT_KEY] = enchant.key
                    fields[enchantPrefix + FIELD_ITEM_META_ENCHANT_LEVEL] = enchant.level.toString()
                }
            }
            if (value.hideTooltip) {
                fields[itemPrefix + FIELD_ITEM_META_HIDE_TOOLTIP] = true.toString()
            }
            value.enchantmentGlintOverride?.let {
                fields[itemPrefix + FIELD_ITEM_META_ENCHANTMENT_GLINT_OVERRIDE] = it.toString()
            }
            if (value.fireResistant) {
                fields[itemPrefix + FIELD_ITEM_META_FIRE_RESISTANT] = true.toString()
            }
            value.maxStackSize?.let {
                fields[itemPrefix + FIELD_ITEM_META_MAX_STACK_SIZE] = it.toString()
            }
            value.rarity?.let {
                fields[itemPrefix + FIELD_ITEM_META_RARITY] = it
            }
            value.tooltipStyle?.let {
                fields[itemPrefix + FIELD_ITEM_META_TOOLTIP_STYLE] = it
            }
            value.itemModel?.let {
                fields[itemPrefix + FIELD_ITEM_META_ITEM_MODEL] = it
            }
            value.maxDamage?.let {
                fields[itemPrefix + FIELD_ITEM_META_MAX_DAMAGE] = it.toString()
            }
            if (value.glider) {
                fields[itemPrefix + FIELD_ITEM_META_GLIDER] = true.toString()
            }
            value.enchantable?.let {
                fields[itemPrefix + FIELD_ITEM_META_ENCHANTABLE] = it.toString()
            }
        }

        /** 表示が壊れる制御文字と空文字を拒否する。前後の空白も保存しない。 */
        fun isSafeText(value: String, maxLength: Int): Boolean =
            value.isNotBlank() &&
                value.length <= maxLength &&
                !value.any { Character.isISOControl(it) }
    }
}
