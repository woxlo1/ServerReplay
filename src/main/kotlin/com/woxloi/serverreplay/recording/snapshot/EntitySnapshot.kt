package com.woxloi.serverreplay.recording.snapshot

/**
 * スナップショット時点のエンティティ 1 体の姿勢。
 *
 * Bukkit のライブオブジェクトや NBT は保持せず、公開 API から取得した値だけを持つ。
 */
data class EntitySnapshot(
    /** エンティティ UUID の文字列表現。 */
    val uuid: String,

    /** `EntityType.name` と一致する大文字の種別名。 */
    val type: String,

    val x: Double,
    val y: Double,
    val z: Double,
    val yaw: Float,
    val pitch: Float,
) {
    init {
        require(uuid.isNotBlank()) { "エンティティ UUID は空にできません。" }
        require(type.isNotBlank() && TYPE_PATTERN.matches(type) && type.length <= MAX_TYPE_LENGTH) {
            "エンティティ種別が不正です: $type"
        }
        require(isFinite(x) && isFinite(y) && isFinite(z) && isFinite(yaw) && isFinite(pitch)) {
            "エンティティ姿勢の数値が不正です: $uuid"
        }
        require(pitch in -90f..90f) { "エンティティのピッチが範囲外です: $uuid" }
    }

    companion object {
        /** 1 スナップショットあたりの上限。記録と再生の両方で同じ値を使う。 */
        const val MAX_PER_SNAPSHOT = 128

        private const val MAX_TYPE_LENGTH = 64
        private val TYPE_PATTERN = Regex("^[A-Z][A-Z0-9_]*$")

        fun isFinite(value: Double): Boolean = !value.isNaN() && !value.isInfinite()

        fun isFinite(value: Float): Boolean = !value.isNaN() && !value.isInfinite()
    }
}
