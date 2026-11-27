package com.woxloi.serverreplay.replay.model

/**
 * リプレイ専用ワールドへ適用する 1 ブロック分の変更。
 *
 * [blockType] が null の場合は破壊、文字列の場合はその Material.name の配置を表す。
 * Bukkit の型は含まない。
 */
data class ReplayBlockChange(
    val position: ReplayBlockPosition,
    val blockType: String?,
)
