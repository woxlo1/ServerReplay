package com.woxloi.serverreplay.recording.snapshot

/**
 * コンテナ内アイテムの公開 API 由来メタデータ要約。
 *
 * Bukkit/Paper の ItemMeta から取得できる限定フィールドのみを保持する。
 * NBT、PersistentDataContainer、複合メタデータ、Adventure Component のリッチ表現は扱わない。
 */
data class ContainerItemMetaSnapshot(
    val displayName: String? = null,
    val lore: List<String> = emptyList(),
    val customModelData: Int? = null,
    val damage: Int? = null,
    val repairCost: Int? = null,
    val unbreakable: Boolean = false,
    val itemFlags: List<String> = emptyList(),
    val enchants: List<ContainerItemEnchantmentSnapshot> = emptyList(),
    val storedEnchants: List<ContainerItemEnchantmentSnapshot> = emptyList(),
    val hideTooltip: Boolean = false,
    val enchantmentGlintOverride: Boolean? = null,
    val fireResistant: Boolean = false,
    val maxStackSize: Int? = null,
    val rarity: String? = null,
    val tooltipStyle: String? = null,
    val itemModel: String? = null,
    val maxDamage: Int? = null,
    val glider: Boolean = false,
    val enchantable: Int? = null,
) {
    init {
        displayName?.let { requireValidText(it, "表示名", MAX_DISPLAY_NAME_LENGTH) }
        require(lore.size <= MAX_LORE_LINES) { "アイテム Lore の行数が上限を超えています: ${lore.size}" }
        lore.forEachIndexed { index, line ->
            requireValidText(line, "Lore ${index + 1} 行目", MAX_LORE_LINE_LENGTH)
        }
        damage?.let { require(it in MIN_DAMAGE..MAX_DAMAGE) { "アイテムダメージが範囲外です: $it" } }
        repairCost?.let { require(it in MIN_REPAIR_COST..MAX_REPAIR_COST) { "アイテム修復コストが範囲外です: $it" } }
        require(itemFlags.size <= MAX_ITEM_FLAGS) { "アイテムフラグ数が上限を超えています: ${itemFlags.size}" }
        itemFlags.forEach { flag ->
            require(flag.length in 1..MAX_ITEM_FLAG_LENGTH && ITEM_FLAG_PATTERN.matches(flag)) {
                "アイテムフラグが不正です: $flag"
            }
        }
        require(itemFlags.toSet().size == itemFlags.size) { "アイテムフラグが重複しています。" }
        require(itemFlags == itemFlags.sorted()) { "アイテムフラグの順序が不正です。" }
        require(enchants.size <= MAX_ENCHANTS) { "アイテムエンチャント数が上限を超えています: ${enchants.size}" }
        require(enchants.map { it.key }.toSet().size == enchants.size) { "アイテムエンチャントが重複しています。" }
        require(enchants == enchants.sortedBy { it.key }) { "アイテムエンチャントの順序が不正です。" }
        require(storedEnchants.size <= MAX_STORED_ENCHANTS) {
            "アイテム格納エンチャント数が上限を超えています: ${storedEnchants.size}"
        }
        require(storedEnchants.map { it.key }.toSet().size == storedEnchants.size) {
            "アイテム格納エンチャントが重複しています。"
        }
        require(storedEnchants == storedEnchants.sortedBy { it.key }) {
            "アイテム格納エンチャントの順序が不正です。"
        }
        maxStackSize?.let {
            require(it in MIN_MAX_STACK_SIZE..MAX_MAX_STACK_SIZE) { "アイテム最大スタック数が範囲外です: $it" }
        }
        rarity?.let {
            require(it.length in 1..MAX_RARITY_LENGTH && RARITY_PATTERN.matches(it)) {
                "アイテムレアリティが不正です: $it"
            }
        }
        tooltipStyle?.let {
            require(it.length in 1..MAX_TOOLTIP_STYLE_LENGTH && NAMESPACED_KEY_PATTERN.matches(it)) {
                "アイテムツールチップスタイルが不正です: $it"
            }
        }
        itemModel?.let {
            require(it.length in 1..MAX_ITEM_MODEL_LENGTH && NAMESPACED_KEY_PATTERN.matches(it)) {
                "アイテムモデルが不正です: $it"
            }
        }
        maxDamage?.let {
            require(it in MIN_MAX_DAMAGE..MAX_MAX_DAMAGE) { "アイテム最大耐久値が範囲外です: $it" }
        }
        enchantable?.let {
            require(it in MIN_ENCHANTABLE..MAX_ENCHANTABLE) { "アイテムエンチャント適性が範囲外です: $it" }
        }
        require(totalTextLength() <= MAX_TOTAL_TEXT_LENGTH) {
            "アイテムメタデータの文字数が上限を超えています: ${totalTextLength()}"
        }
    }

    fun isEmpty(): Boolean =
        displayName == null &&
            lore.isEmpty() &&
            customModelData == null &&
            damage == null &&
            repairCost == null &&
            !unbreakable &&
            itemFlags.isEmpty() &&
            enchants.isEmpty() &&
            storedEnchants.isEmpty() &&
            !hideTooltip &&
            enchantmentGlintOverride == null &&
            !fireResistant &&
            maxStackSize == null &&
            rarity == null &&
            tooltipStyle == null &&
            itemModel == null &&
            maxDamage == null &&
            !glider &&
            enchantable == null

    private fun totalTextLength(): Int {
        var total = displayName?.length ?: 0
        for (line in lore) total += line.length
        for (enchant in enchants) total += enchant.key.length
        for (enchant in storedEnchants) total += enchant.key.length
        for (flag in itemFlags) total += flag.length
        total += rarity?.length ?: 0
        total += tooltipStyle?.length ?: 0
        total += itemModel?.length ?: 0
        return total
    }

    companion object {
        const val MAX_DISPLAY_NAME_LENGTH = 128
        const val MAX_LORE_LINES = 32
        const val MAX_LORE_LINE_LENGTH = 128
        const val MIN_DAMAGE = 0
        const val MAX_DAMAGE = 32767
        const val MIN_REPAIR_COST = 0
        const val MAX_REPAIR_COST = 65535
        const val MAX_ITEM_FLAGS = 16
        const val MAX_ITEM_FLAG_LENGTH = 64
        const val MAX_ENCHANTS = 16
        const val MAX_STORED_ENCHANTS = 16
        const val MIN_MAX_STACK_SIZE = 1
        const val MAX_MAX_STACK_SIZE = 99
        const val MAX_RARITY_LENGTH = 32
        const val MAX_TOOLTIP_STYLE_LENGTH = 128
        const val MAX_ITEM_MODEL_LENGTH = 128
        const val MIN_MAX_DAMAGE = 1
        const val MAX_MAX_DAMAGE = 32767
        const val MIN_ENCHANTABLE = 1
        const val MAX_ENCHANTABLE = 32767
        const val MAX_TOTAL_TEXT_LENGTH = 4096

        private val CONTROL_CHAR_REGEX = Regex("[\\p{Cntrl}]")
        private val ITEM_FLAG_PATTERN = Regex("^[A-Z][A-Z0-9_]*$")
        private val RARITY_PATTERN = Regex("^[A-Z][A-Z0-9_]*$")
        private val NAMESPACED_KEY_PATTERN = Regex("^[a-z0-9._\\-/]+:[a-z0-9._\\-/]+$")

        fun requireValidText(value: String, label: String, maxLength: Int) {
            require(value.length <= maxLength) { "アイテム${label}が上限を超えています: ${value.length}" }
            require(!CONTROL_CHAR_REGEX.containsMatchIn(value)) { "アイテム${label}に制御文字は使用できません。" }
        }
    }
}

/** コンテナアイテムのエンチャント 1 件。 */
data class ContainerItemEnchantmentSnapshot(
    val key: String,
    val level: Int,
) {
    init {
        require(key.length in 1..MAX_KEY_LENGTH && KEY_PATTERN.matches(key)) {
            "アイテムエンチャントのキーが不正です: $key"
        }
        require(level in MIN_LEVEL..MAX_LEVEL) { "アイテムエンチャントのレベルが不正です: $level" }
    }

    companion object {
        const val MIN_LEVEL = 1
        const val MAX_LEVEL = 255
        const val MAX_KEY_LENGTH = 128
        private val KEY_PATTERN = Regex("^[a-z0-9._\\-/]+:[a-z0-9._\\-/]+$")
    }
}
