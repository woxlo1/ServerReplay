package com.woxloi.serverreplay.api

import com.woxloi.serverreplay.ServerReplay
import java.util.Collections
import java.util.LinkedHashMap

/**
 * 外部プラグインが ServerReplay へ渡すカスタムイベント。
 *
 * Bukkit 型やライブなオブジェクトは保持しない。生成時に値を検証し、渡された
 * マップをコピーして保持するため、呼び出し側が後から変更しても記録内容は変わらない。
 */
class CustomEvent private constructor(
    val pluginId: String,
    val type: String,
    val world: String?,
    fields: Map<String, String>,
) {

    /** 検証済みの追加情報。順序を保つ読み取り専用マップ。 */
    val fields: Map<String, String> = Collections.unmodifiableMap(LinkedHashMap(fields))

    override fun equals(other: Any?): Boolean =
        other is CustomEvent &&
            pluginId == other.pluginId &&
            type == other.type &&
            world == other.world &&
            fields == other.fields

    override fun hashCode(): Int {
        var result = pluginId.hashCode()
        result = 31 * result + type.hashCode()
        result = 31 * result + (world?.hashCode() ?: 0)
        result = 31 * result + fields.hashCode()
        return result
    }

    override fun toString(): String =
        "CustomEvent(pluginId=$pluginId, type=$type, world=$world, fields=$fields)"

    companion object {

        const val MAX_ID_LENGTH = 64
        const val MAX_VALUE_LENGTH = 256
        const val MAX_FIELDS = 16

        private val ID_PATTERN = Regex("[A-Za-z0-9._-]+")

        /** 検証済みのカスタムイベントを生成する。不正な値は IllegalArgumentException で拒否する。 */
        @JvmStatic
        @JvmOverloads
        fun of(
            pluginId: String,
            type: String,
            world: String? = null,
            fields: Map<String, String> = emptyMap(),
        ): CustomEvent {
            require(isValidId(pluginId)) { "プラグイン ID が不正です。" }
            require(isValidId(type)) { "イベント種別が不正です。" }
            require(world == null || isSafeText(world, MAX_ID_LENGTH)) { "ワールド名が不正です。" }
            require(fields.size <= MAX_FIELDS) { "追加情報が多すぎます。" }
            fields.forEach { (key, value) ->
                require(isValidId(key)) { "追加情報のキーが不正です。" }
                require(isSafeValue(value)) { "追加情報の値が不正です。" }
            }
            return CustomEvent(pluginId, type, world, fields)
        }

        /** 識別子として安全な ASCII トークンか。 */
        @JvmStatic
        fun isValidId(value: String): Boolean =
            value.length in 1..MAX_ID_LENGTH && ID_PATTERN.matches(value)

        private fun isSafeText(value: String, maxLength: Int): Boolean =
            value.isNotEmpty() && value.length <= maxLength && value.none(::isUnsafeChar)

        private fun isSafeValue(value: String): Boolean =
            value.length <= MAX_VALUE_LENGTH && value.none(::isUnsafeChar)

        /** 制御文字と色コードは、表示と形式の両方で問題になるため拒否する。 */
        private fun isUnsafeChar(char: Char): Boolean =
            char < ' ' || char == '\u007F' || char == '\u00A7'
    }
}
