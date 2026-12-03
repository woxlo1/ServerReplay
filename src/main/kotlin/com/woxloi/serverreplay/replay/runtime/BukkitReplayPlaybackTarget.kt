package com.woxloi.serverreplay.replay.runtime

import com.woxloi.serverreplay.replay.model.ReplayBlockChange
import com.woxloi.serverreplay.replay.model.ReplayBlockPosition
import com.woxloi.serverreplay.replay.model.ReplayChatMessage
import com.woxloi.serverreplay.replay.model.ReplayContainerState
import com.woxloi.serverreplay.replay.model.ReplayEntityPose
import com.woxloi.serverreplay.replay.model.ReplayPlayerPose
import com.woxloi.serverreplay.replay.model.ReplaySignState
import com.woxloi.serverreplay.replay.model.ReplayWorldId
import com.woxloi.serverreplay.replay.playback.ReplayBlockPlaybackPlanner
import com.woxloi.serverreplay.replay.playback.ReplayContainerPlaybackPlanner
import com.woxloi.serverreplay.replay.playback.ReplayEntityPlaybackPlanner
import com.woxloi.serverreplay.replay.playback.ReplayPlaybackResult
import com.woxloi.serverreplay.replay.playback.ReplayPlaybackTarget
import com.woxloi.serverreplay.replay.playback.ReplayPlayerPlaybackPlanner
import com.woxloi.serverreplay.replay.playback.ReplaySignPlaybackPlanner
import com.woxloi.serverreplay.core.message.ConsoleMessages
import com.woxloi.serverreplay.core.message.Messages
import com.woxloi.serverreplay.recording.session.EventRecorder
import java.util.UUID
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.Container
import org.bukkit.block.Sign
import org.bukkit.entity.Entity
import org.bukkit.entity.EntityType
import org.bukkit.entity.Player
import org.bukkit.NamespacedKey
import org.bukkit.inventory.ItemRarity
import org.bukkit.enchantments.Enchantment
import org.bukkit.inventory.ItemFlag
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.Damageable
import org.bukkit.inventory.meta.EnchantmentStorageMeta
import org.bukkit.inventory.meta.Repairable
import org.bukkit.plugin.java.JavaPlugin

/**
 * リプレイ専用ワールドへブロック変更を適用する Bukkit adapter。
 *
 * Multiverse-Core の型には依存せず、Bukkit の公開 API だけを使う。
 * メインスレッドでの呼び出しを前提とし、NMS やサーバー内部へアクセスしない。
 */
class BukkitReplayPlaybackTarget(
    private val plugin: JavaPlugin,
) : ReplayPlaybackTarget {

    /** ワールド名 -> 記録 UUID -> 生成済みエンティティ。メインスレッドでのみ触る。 */
    private val spawnedEntities = LinkedHashMap<String, MutableMap<String, Entity>>()

    override fun apply(world: ReplayWorldId, changes: List<ReplayBlockChange>): ReplayPlaybackResult {
        if (!isPrimaryThread()) {
            return ReplayPlaybackResult.Failure(ConsoleMessages.replayPlaybackWrongThread())
        }

        val targetWorld = findWorld(world)
            ?: return ReplayPlaybackResult.Failure(
                ConsoleMessages.replayPlaybackWorldMissing(world.worldName),
            )

        val resolved = ArrayList<Pair<ReplayBlockChange, Material>>(changes.size)
        for (change in changes) {
            val position = change.position
            if (!isWithinHorizontalBounds(position) || !isWithinWorldBounds(targetWorld, position)) {
                return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replayPlaybackCoordinateInvalid(
                        position.x,
                        position.y,
                        position.z,
                    ),
                )
            }

            val material = if (change.blockType == null) {
                Material.AIR
            } else {
                resolveExact(change.blockType)
                    ?: return ReplayPlaybackResult.Failure(
                        ConsoleMessages.replayPlaybackMaterialInvalid(change.blockType),
                    )
            }
            if (change.blockType != null && !material.isBlock) {
                return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replayPlaybackMaterialNotBlock(change.blockType),
                )
            }
            resolved += change to material
        }

        val written = ArrayList<PendingWrite>(resolved.size)
        for ((change, material) in resolved) {
            try {
                val position = change.position
                val block = targetWorld.getBlockAt(position.x, position.y, position.z)
                written += PendingWrite(block, block.type)
                block.setType(material, false)
            } catch (_: RuntimeException) {
                rollback(written)
                return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replayPlaybackWriteFailed(world.worldName),
                )
            } catch (_: LinkageError) {
                rollback(written)
                return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replayPlaybackWriteFailed(world.worldName),
                )
            }
        }
        return ReplayPlaybackResult.Success(resolved.size)
    }

    override fun applyPlayers(
        world: ReplayWorldId,
        poses: List<ReplayPlayerPose>,
    ): ReplayPlaybackResult {
        if (!isPrimaryThread()) {
            return ReplayPlaybackResult.Failure(ConsoleMessages.replayPlayerPlaybackWrongThread())
        }

        val targetWorld = findWorld(world)
            ?: return ReplayPlaybackResult.Failure(
                ConsoleMessages.replayPlaybackWorldMissing(world.worldName),
            )

        for (pose in poses) {
            if (!ReplayPlayerPlaybackPlanner.isValidUuid(pose.uuid)) {
                return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replayPlayerPoseUuidInvalid(pose.name),
                )
            }
            if (!ReplayPlayerPlaybackPlanner.isFinite(pose.x) ||
                !ReplayPlayerPlaybackPlanner.isFinite(pose.y) ||
                !ReplayPlayerPlaybackPlanner.isFinite(pose.z) ||
                !ReplayPlayerPlaybackPlanner.isFinite(pose.yaw) ||
                !ReplayPlayerPlaybackPlanner.isFinite(pose.pitch)
            ) {
                return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replayPlayerPoseValueInvalid(pose.name),
                )
            }
            if (!isWithinHorizontalBounds(pose.x, pose.z) ||
                !isWithinWorldBounds(targetWorld, pose.y)
            ) {
                return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replayPlayerPoseCoordinateInvalid(pose.name),
                )
            }
            if (pose.pitch < ReplayPlayerPlaybackPlanner.MIN_PITCH ||
                pose.pitch > ReplayPlayerPlaybackPlanner.MAX_PITCH
            ) {
                return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replayPlayerPosePitchInvalid(pose.name),
                )
            }
        }

        val moved = ArrayList<PendingTeleport>(poses.size)
        for (pose in poses) {
            val player = findParticipant(UUID.fromString(pose.uuid))
                ?.takeIf { it.world.name == targetWorld.name }
                ?: continue

            val previous = try {
                player.location.clone()
            } catch (_: RuntimeException) {
                rollbackTeleports(moved)
                return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replayPlayerPlaybackTeleportFailed(world.worldName),
                )
            } catch (_: LinkageError) {
                rollbackTeleports(moved)
                return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replayPlayerPlaybackTeleportFailed(world.worldName),
                )
            }
            moved += PendingTeleport(player, previous)

            val location = Location(
                targetWorld,
                pose.x,
                pose.y,
                pose.z,
                pose.yaw,
                pose.pitch,
            )
            val succeeded = try {
                player.teleport(location)
            } catch (_: RuntimeException) {
                false
            } catch (_: LinkageError) {
                false
            }
            if (!succeeded) {
                rollbackTeleports(moved)
                return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replayPlayerPlaybackTeleportFailed(world.worldName),
                )
            }
        }
        return ReplayPlaybackResult.Success(moved.size)
    }

    override fun applyEntities(
        world: ReplayWorldId,
        poses: List<ReplayEntityPose>,
    ): ReplayPlaybackResult {
        if (!isPrimaryThread()) {
            return ReplayPlaybackResult.Failure(ConsoleMessages.replayEntityPlaybackWrongThread())
        }

        val targetWorld = findWorld(world)
            ?: return ReplayPlaybackResult.Failure(
                ConsoleMessages.replayPlaybackWorldMissing(world.worldName),
            )

        for (pose in poses) {
            if (!ReplayEntityPlaybackPlanner.isValidUuid(pose.uuid)) {
                return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replayEntityPoseUuidInvalid(pose.type),
                )
            }
            if (!ReplayEntityPlaybackPlanner.isFinite(pose.x) ||
                !ReplayEntityPlaybackPlanner.isFinite(pose.y) ||
                !ReplayEntityPlaybackPlanner.isFinite(pose.z) ||
                !ReplayEntityPlaybackPlanner.isFinite(pose.yaw) ||
                !ReplayEntityPlaybackPlanner.isFinite(pose.pitch)
            ) {
                return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replayEntityPoseValueInvalid(pose.type),
                )
            }
            if (!isWithinHorizontalBounds(pose.x, pose.z) ||
                !isWithinWorldBounds(targetWorld, pose.y)
            ) {
                return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replayEntityPoseCoordinateInvalid(pose.type),
                )
            }
            if (pose.pitch < ReplayEntityPlaybackPlanner.MIN_PITCH ||
                pose.pitch > ReplayEntityPlaybackPlanner.MAX_PITCH
            ) {
                return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replayEntityPosePitchInvalid(pose.type),
                )
            }
            if (resolveExactEntityType(pose.type) == null) {
                return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replayEntityPoseTypeInvalid(pose.type),
                )
            }
        }

        val tracked = spawnedEntities.getOrPut(world.worldName) { LinkedHashMap() }
        val touched = ArrayList<PendingEntityPose>(poses.size)
        for (pose in poses) {
            val existing = tracked[pose.uuid]?.takeIf { isLiveInWorld(it, targetWorld) }
            val previous = if (existing != null) {
                try {
                    existing.location.clone()
                } catch (_: RuntimeException) {
                    rollbackEntities(tracked, touched)
                    return ReplayPlaybackResult.Failure(
                        ConsoleMessages.replayEntitySpawnFailed(world.worldName),
                    )
                } catch (_: LinkageError) {
                    rollbackEntities(tracked, touched)
                    return ReplayPlaybackResult.Failure(
                        ConsoleMessages.replayEntitySpawnFailed(world.worldName),
                    )
                }
            } else {
                null
            }

            val location = Location(
                targetWorld,
                pose.x,
                pose.y,
                pose.z,
                pose.yaw,
                pose.pitch,
            )
            val current = if (existing != null) {
                val succeeded = try {
                    existing.teleport(location)
                } catch (_: RuntimeException) {
                    false
                } catch (_: LinkageError) {
                    false
                }
                if (!succeeded) {
                    rollbackEntities(tracked, touched)
                    return ReplayPlaybackResult.Failure(
                        ConsoleMessages.replayEntitySpawnFailed(world.worldName),
                    )
                }
                existing
            } else {
                val spawned = try {
                    targetWorld.spawnEntity(location, resolveExactEntityType(pose.type)!!)
                } catch (_: RuntimeException) {
                    null
                } catch (_: LinkageError) {
                    null
                }
                if (spawned == null) {
                    rollbackEntities(tracked, touched)
                    return ReplayPlaybackResult.Failure(
                        ConsoleMessages.replayEntitySpawnFailed(world.worldName),
                    )
                }
                spawned
            }

            touched += PendingEntityPose(current, previous)
            tracked[pose.uuid] = current
        }
        return ReplayPlaybackResult.Success(poses.size)
    }

    /**
     * コンテナの全スロットを記録内容へ置き換える。
     *
     * 書き込み前に種別とスロットを解決し、1 件でも不正なら何も変更しない。
     * 途中で失敗した場合は、変更済みコンテナを書き込み前の内容へ戻す。
     * NBT、アイテムメタデータ、カスタム名には触れない。
     */
    override fun applyContainers(
        world: ReplayWorldId,
        containers: List<ReplayContainerState>,
    ): ReplayPlaybackResult {
        if (!isPrimaryThread()) {
            return ReplayPlaybackResult.Failure(ConsoleMessages.replayContainerPlaybackWrongThread())
        }
        if (containers.isEmpty()) return ReplayPlaybackResult.Success(0)

        val targetWorld = findWorld(world)
            ?: return ReplayPlaybackResult.Failure(
                ConsoleMessages.replayPlaybackWorldMissing(world.worldName),
            )

        val resolved = ArrayList<ResolvedContainer>(containers.size)
        for (container in containers) {
            val position = container.position
            if (!ReplayContainerPlaybackPlanner.isValidCoordinate(position) ||
                !isWithinWorldBounds(targetWorld, position)
            ) {
                return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replayContainerPositionInvalid(position.x, position.y, position.z),
                )
            }

            resolveExact(container.type)?.takeIf { it.isBlock }
                ?: return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replayContainerTypeInvalid(container.type),
                )

            val state = try {
                targetWorld.getBlockAt(position.x, position.y, position.z).state
            } catch (_: RuntimeException) {
                null
            } catch (_: LinkageError) {
                null
            }
            if (state !is Container) {
                return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replayContainerTypeInvalid(container.type),
                )
            }

            val items = ArrayList<ResolvedContainerItem>(container.items.size)
            for (item in container.items) {
                val material = resolveExact(item.material)?.takeIf { it.isItem }
                    ?: return ReplayPlaybackResult.Failure(
                        ConsoleMessages.replayContainerMaterialNotItem(item.material),
                    )
                if (item.slot < 0 || item.slot >= state.inventory.size) {
                    return ReplayPlaybackResult.Failure(
                        ConsoleMessages.replayContainerSlotInvalid(item.slot),
                    )
                }
                val metaFailure = validateItemMeta(item.meta)
                if (metaFailure != null) {
                    return ReplayPlaybackResult.Failure(metaFailure)
                }
                items += ResolvedContainerItem(item.slot, material, item.amount, item.meta)
            }
            resolved += ResolvedContainer(state, items.toList())
        }

        val written = ArrayList<PendingContainerWrite>(resolved.size)
        for (container in resolved) {
            try {
                val previous = container.state.inventory.contents.map { it?.clone() }.toTypedArray()
                written += PendingContainerWrite(container.state, previous)
                container.state.inventory.clear()
                for (item in container.items) {
                    val stack = ItemStack(item.material, item.amount)
                    val metaFailure = applyItemMeta(stack, item.meta)
                    if (metaFailure != null) {
                        rollbackContainers(written)
                        return ReplayPlaybackResult.Failure(metaFailure)
                    }
                    container.state.inventory.setItem(item.slot, stack)
                }
                container.state.update()
            } catch (_: RuntimeException) {
                rollbackContainers(written)
                return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replayContainerWriteFailed(world.worldName),
                )
            } catch (_: LinkageError) {
                rollbackContainers(written)
                return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replayContainerWriteFailed(world.worldName),
                )
            }
        }
        return ReplayPlaybackResult.Success(resolved.size)
    }

    /**
     * コンテナ操作イベントを適用する。
     * 初期コンテナと同じ公開 API の全スロット置換を使い、履歴は残さない。
     */
    override fun applyContainerChanges(
        world: ReplayWorldId,
        changes: List<ReplayContainerState>,
    ): ReplayPlaybackResult = applyContainers(world, changes)

    /**
     * 看板の 4 行を記録内容へ置き換える。
     *
     * NBT、テキスト装飾、裏面には触れない。書き込み前に種別と行を解決し、
     * 1 件でも不正なら何も変更しない。途中失敗時は変更済み看板を元に戻す。
     */
    @Suppress("DEPRECATION")
    override fun applySigns(
        world: ReplayWorldId,
        signs: List<ReplaySignState>,
    ): ReplayPlaybackResult {
        if (!isPrimaryThread()) {
            return ReplayPlaybackResult.Failure(ConsoleMessages.replaySignPlaybackWrongThread())
        }
        if (signs.isEmpty()) return ReplayPlaybackResult.Success(0)

        val targetWorld = findWorld(world)
            ?: return ReplayPlaybackResult.Failure(
                ConsoleMessages.replayPlaybackWorldMissing(world.worldName),
            )

        val resolved = ArrayList<Pair<Sign, List<String>>>(signs.size)
        for (sign in signs) {
            val position = sign.position
            if (!ReplaySignPlaybackPlanner.isValidCoordinate(position) ||
                !isWithinWorldBounds(targetWorld, position)
            ) {
                return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replaySignPositionInvalid(position.x, position.y, position.z),
                )
            }
            resolveExact(sign.type)?.takeIf { it.isBlock }
                ?: return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replaySignTypeInvalid(sign.type),
                )
            val state = try {
                targetWorld.getBlockAt(position.x, position.y, position.z).state
            } catch (_: RuntimeException) {
                null
            } catch (_: LinkageError) {
                null
            }
            if (state !is Sign) {
                return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replaySignTypeInvalid(sign.type),
                )
            }
            if (sign.lines.size > 4 ||
                sign.lines.any { it.length > 128 || it.any { char -> char.isISOControl() } }
            ) {
                return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replaySignInvalid(),
                )
            }
            resolved += state to sign.lines.toList()
        }

        val written = ArrayList<Pair<Sign, List<String>>>()
        for ((state, lines) in resolved) {
            try {
                val previous = (0 until 4).map { index -> state.getLine(index) }
                written += state to previous
                for (index in 0 until 4) {
                    state.setLine(index, lines.getOrElse(index) { "" })
                }
                state.update()
            } catch (_: RuntimeException) {
                rollbackSigns(written)
                return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replaySignWriteFailed(world.worldName),
                )
            } catch (_: LinkageError) {
                rollbackSigns(written)
                return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replaySignWriteFailed(world.worldName),
                )
            }
        }
        return ReplayPlaybackResult.Success(resolved.size)
    }

    @Suppress("DEPRECATION")
    private fun rollbackSigns(writes: List<Pair<Sign, List<String>>>) {
        for ((state, previous) in writes.asReversed()) {
            try {
                previous.forEachIndexed { index, line -> state.setLine(index, line) }
                state.update()
            } catch (_: RuntimeException) {
                // 専用ワールドは失敗時に削除されるため、ここでは復元失敗を伝播させない。
            } catch (_: LinkageError) {
                Unit
            }
        }
    }

    override fun applyChat(
        world: ReplayWorldId,
        messages: List<ReplayChatMessage>,
    ): ReplayPlaybackResult {
        if (!isPrimaryThread()) {
            return ReplayPlaybackResult.Failure(ConsoleMessages.replayChatPlaybackWrongThread())
        }
        if (messages.isEmpty()) return ReplayPlaybackResult.Success(0)

        val targetWorld = findWorld(world)
            ?: return ReplayPlaybackResult.Failure(
                ConsoleMessages.replayPlaybackWorldMissing(world.worldName),
            )

        // 送信を始める前に全件を再検証し、不正な行が混ざっていれば 1 件も送らない。
        for (message in messages) {
            if (!EventRecorder.isSafeText(message.player, ReplayChatMessage.MAX_PLAYER_LENGTH) ||
                !EventRecorder.isSafeText(message.message, ReplayChatMessage.MAX_MESSAGE_LENGTH)
            ) {
                return ReplayPlaybackResult.Failure(
                    ConsoleMessages.replayChatSendFailed(world.worldName),
                )
            }
        }

        var sent = 0
        for (message in messages) {
            val line = Messages.replayChatLine(message.player, message.message)
            for (player in targetWorld.players) {
                val succeeded = try {
                    player.sendMessage(line)
                    true
                } catch (_: RuntimeException) {
                    false
                } catch (_: LinkageError) {
                    false
                }
                if (!succeeded) {
                    return ReplayPlaybackResult.Failure(
                        ConsoleMessages.replayChatSendFailed(world.worldName),
                    )
                }
                sent++
            }
        }
        return ReplayPlaybackResult.Success(sent)
    }

    /** ブロックを元に戻さない。専用ワールドの削除が最終的な片付けである。 */
    override fun reset(world: ReplayWorldId): ReplayPlaybackResult {
        if (!isPrimaryThread()) {
            return ReplayPlaybackResult.Failure(ConsoleMessages.replayEntityPlaybackWrongThread())
        }
        val tracked = spawnedEntities.remove(world.worldName).orEmpty()
        var removed = 0
        for (entity in tracked.values) {
            val succeeded = try {
                if (entity.isValid) {
                    entity.remove()
                    true
                } else {
                    false
                }
            } catch (_: RuntimeException) {
                false
            } catch (_: LinkageError) {
                false
            }
            if (succeeded) removed++
        }
        return ReplayPlaybackResult.Success(removed)
    }

    private fun findWorld(world: ReplayWorldId): World? = try {
        plugin.server.getWorld(world.worldName)
            ?.takeIf { it.name == world.worldName }
    } catch (_: RuntimeException) {
        null
    } catch (_: LinkageError) {
        null
    }

    private fun findParticipant(uuid: UUID): Player? = try {
        plugin.server.getPlayer(uuid)
    } catch (_: RuntimeException) {
        null
    } catch (_: LinkageError) {
        null
    }

    private fun rollbackTeleports(moves: List<PendingTeleport>) {
        for (move in moves.asReversed()) {
            try {
                move.player.teleport(move.previous)
            } catch (_: RuntimeException) {
                // 専用ワールドは失敗時に削除されるため、ここでは復元失敗を更に伝播させない。
            } catch (_: LinkageError) {
                Unit
            }
        }
    }

    private data class PendingTeleport(
        val player: Player,
        val previous: Location,
    )

    private fun rollback(writes: List<PendingWrite>) {
        for (write in writes.asReversed()) {
            try {
                write.block.setType(write.previous, false)
            } catch (_: RuntimeException) {
                // 専用ワールドは失敗時に削除されるため、ここでは復元失敗を更に伝播させない。
            } catch (_: LinkageError) {
                Unit
            }
        }
    }

    private data class PendingWrite(
        val block: Block,
        val previous: Material,
    )

    private data class ResolvedContainer(
        val state: Container,
        val items: List<ResolvedContainerItem>,
    )

    private data class ResolvedContainerItem(
        val slot: Int,
        val material: Material,
        val amount: Int,
        val meta: com.woxloi.serverreplay.replay.model.ReplayContainerItemMeta?,
    )

    private data class PendingContainerWrite(
        val state: Container,
        val previous: Array<ItemStack?>,
    )

    @Suppress("DEPRECATION")
    private fun validateItemMeta(meta: com.woxloi.serverreplay.replay.model.ReplayContainerItemMeta?): String? {
        val value = meta?.takeUnless { it.isEmpty() } ?: return null
        for (flag in value.itemFlags) {
            try {
                ItemFlag.valueOf(flag)
            } catch (_: IllegalArgumentException) {
                return ConsoleMessages.replayContainerItemFlagInvalid(flag)
            }
        }
        for (enchant in value.enchants) {
            val key = try {
                NamespacedKey.fromString(enchant.key)
            } catch (_: IllegalArgumentException) {
                null
            }
            val resolved = key?.let { Enchantment.getByKey(it) }
            if (resolved == null) {
                return ConsoleMessages.replayContainerItemEnchantInvalid(enchant.key)
            }
        }
        for (enchant in value.storedEnchants) {
            val key = try {
                NamespacedKey.fromString(enchant.key)
            } catch (_: IllegalArgumentException) {
                null
            }
            val resolved = key?.let { Enchantment.getByKey(it) }
            if (resolved == null) {
                return ConsoleMessages.replayContainerItemEnchantInvalid(enchant.key)
            }
        }
        return null
    }

    @Suppress("DEPRECATION")
    private fun applyItemMeta(
        stack: ItemStack,
        meta: com.woxloi.serverreplay.replay.model.ReplayContainerItemMeta?,
    ): String? {
        val value = meta?.takeUnless { it.isEmpty() } ?: return null
        val itemMeta = stack.itemMeta ?: return null
        value.displayName?.let { itemMeta.setDisplayName(it) }
        if (value.lore.isNotEmpty()) itemMeta.lore = value.lore.toList()
        value.customModelData?.let { itemMeta.setCustomModelData(it) }
        if (itemMeta is Damageable) {
            value.damage?.let { itemMeta.damage = it }
        }
        if (itemMeta is Repairable) {
            value.repairCost?.let { itemMeta.repairCost = it }
        }
        itemMeta.isUnbreakable = value.unbreakable
        itemMeta.isHideTooltip = value.hideTooltip
        itemMeta.setEnchantmentGlintOverride(value.enchantmentGlintOverride)
        itemMeta.isFireResistant = value.fireResistant
        itemMeta.setMaxStackSize(value.maxStackSize)
        val rarity = value.rarity?.let { rarityName ->
            try {
                ItemRarity.valueOf(rarityName)
            } catch (_: IllegalArgumentException) {
                return ConsoleMessages.replayContainerItemMetaInvalid("レアリティが不正です: $rarityName")
            }
        }
        itemMeta.setRarity(rarity)
        val tooltipStyle = value.tooltipStyle?.let { styleKey ->
            try {
                NamespacedKey.fromString(styleKey)
            } catch (_: IllegalArgumentException) {
                null
            } ?: return ConsoleMessages.replayContainerItemMetaInvalid("ツールチップスタイルが不正です: $styleKey")
        }
        itemMeta.setTooltipStyle(tooltipStyle)
        val itemModel = value.itemModel?.let { modelKey ->
            try {
                NamespacedKey.fromString(modelKey)
            } catch (_: IllegalArgumentException) {
                null
            } ?: return ConsoleMessages.replayContainerItemMetaInvalid("アイテムモデルが不正です: $modelKey")
        }
        itemMeta.setItemModel(itemModel)
        if (value.maxDamage != null && itemMeta !is Damageable) {
            return ConsoleMessages.replayContainerItemMetaInvalid("最大耐久値はこのアイテムに適用できません")
        }
        if (itemMeta is Damageable) {
            itemMeta.setMaxDamage(value.maxDamage)
        }
        itemMeta.isGlider = value.glider
        itemMeta.setEnchantable(value.enchantable)
        if (value.itemFlags.isNotEmpty()) {
            itemMeta.addItemFlags(*value.itemFlags.mapNotNull { flagName ->
                try {
                    ItemFlag.valueOf(flagName)
                } catch (_: IllegalArgumentException) {
                    null
                }
            }.toTypedArray())
        }
        if (value.enchants.isNotEmpty()) {
            value.enchants.forEach { enchant ->
                val key = try {
                    NamespacedKey.fromString(enchant.key)
                } catch (_: IllegalArgumentException) {
                    null
                }
                val bukkitEnchant = key?.let { Enchantment.getByKey(it) }
                if (bukkitEnchant != null) {
                    itemMeta.addEnchant(bukkitEnchant, enchant.level, true)
                }
            }
        }
        if (value.storedEnchants.isNotEmpty()) {
            if (itemMeta !is EnchantmentStorageMeta) {
                return ConsoleMessages.replayContainerItemMetaInvalid("格納エンチャントはこのアイテムに適用できません")
            }
            value.storedEnchants.forEach { enchant ->
                val key = try {
                    NamespacedKey.fromString(enchant.key)
                } catch (_: IllegalArgumentException) {
                    null
                }
                val bukkitEnchant = key?.let { Enchantment.getByKey(it) }
                if (bukkitEnchant != null) {
                    itemMeta.addStoredEnchant(bukkitEnchant, enchant.level, true)
                }
            }
        }
        stack.itemMeta = itemMeta
        return null
    }

    private fun rollbackContainers(writes: List<PendingContainerWrite>) {
        for (write in writes.asReversed()) {
            try {
                write.state.inventory.setContents(write.previous)
                write.state.update()
            } catch (_: RuntimeException) {
                // 専用ワールドは失敗時に削除されるため、ここでは復元失敗を伝播させない。
            } catch (_: LinkageError) {
                Unit
            }
        }
    }

    private data class PendingEntityPose(
        val entity: Entity,
        /** null は今回生成したエンティティを表す。 */
        val previous: Location?,
    )

    private fun rollbackEntities(
        tracked: MutableMap<String, Entity>,
        touched: List<PendingEntityPose>,
    ) {
        for (change in touched.asReversed()) {
            try {
                if (change.previous != null) {
                    change.entity.teleport(change.previous)
                } else {
                    change.entity.remove()
                    tracked.entries.removeAll { it.value === change.entity }
                }
            } catch (_: RuntimeException) {
                // 専用ワールドは失敗時に削除されるため、ここでは復元失敗を伝播させない。
            } catch (_: LinkageError) {
                Unit
            }
        }
    }

    private fun isLiveInWorld(entity: Entity, world: World): Boolean = try {
        entity.isValid && entity.world.name == world.name
    } catch (_: RuntimeException) {
        false
    } catch (_: LinkageError) {
        false
    }

    companion object {
        /**
         * 記録された Material.name と完全一致する場合だけ解決する。
         * 大文字小文字の違いやレガシー名の曖昧一致は受け付けない。
         */
        fun resolveExact(name: String): Material? = try {
            Material.getMaterial(name)?.takeIf { it.name == name }
        } catch (_: RuntimeException) {
            null
        } catch (_: LinkageError) {
            null
        }

        /** 記録された EntityType.name と完全一致する場合だけ解決する。 */
        fun resolveExactEntityType(name: String): EntityType? = try {
            EntityType.valueOf(name).takeIf { it.name == name }
        } catch (_: RuntimeException) {
            null
        } catch (_: LinkageError) {
            null
        }

        fun isWithinHorizontalBounds(position: ReplayBlockPosition): Boolean =
            position.x in ReplayBlockPlaybackPlanner.MIN_COORDINATE..ReplayBlockPlaybackPlanner.MAX_COORDINATE &&
                position.z in ReplayBlockPlaybackPlanner.MIN_COORDINATE..ReplayBlockPlaybackPlanner.MAX_COORDINATE

        fun isWithinHorizontalBounds(x: Double, z: Double): Boolean =
            x in -ReplayPlayerPlaybackPlanner.MAX_COORDINATE..ReplayPlayerPlaybackPlanner.MAX_COORDINATE &&
                z in -ReplayPlayerPlaybackPlanner.MAX_COORDINATE..ReplayPlayerPlaybackPlanner.MAX_COORDINATE

        /** 実ワールドの高さ範囲で再検証する。境界値は含む。 */
        fun isWithinWorldBounds(world: World, y: Double): Boolean = try {
            y in world.minHeight.toDouble()..(world.maxHeight - 1).toDouble()
        } catch (_: RuntimeException) {
            false
        } catch (_: LinkageError) {
            false
        }

        /** 実ワールドの高さ範囲で再検証する。境界値は含む。 */
        fun isWithinWorldBounds(world: World, position: ReplayBlockPosition): Boolean = try {
            position.y in world.minHeight..(world.maxHeight - 1)
        } catch (_: RuntimeException) {
            false
        } catch (_: LinkageError) {
            false
        }

        private fun isPrimaryThread(): Boolean = try {
            Bukkit.isPrimaryThread()
        } catch (_: RuntimeException) {
            false
        } catch (_: LinkageError) {
            false
        }
    }
}
