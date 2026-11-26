package com.woxloi.serverreplay.analytics

/** 参加者ごとの記録済み操作回数。 */
data class ReplayParticipantStats(
    val player: String,
    val joins: Int,
    val quits: Int,
    val chats: Int,
    val blocksBroken: Int,
    val blocksPlaced: Int,
    val containerChanges: Int,
) {
    init {
        AnalyticsLimits.requireSafeText(player, "参加者名")
        listOf(joins, quits, chats, blocksBroken, blocksPlaced, containerChanges).forEach {
            require(it >= 0) { "参加者の統計に負の値は使用できません。" }
        }
    }

    val total: Int
        get() = joins + quits + chats + blocksBroken + blocksPlaced + containerChanges
}

/** ブロック種別ごとの破壊・設置回数。 */
data class ReplayBlockStats(
    val blockType: String,
    val broken: Int,
    val placed: Int,
) {
    init {
        AnalyticsLimits.requireSafeText(blockType, "ブロック種別")
        require(broken >= 0 && placed >= 0) { "ブロック統計に負の値は使用できません。" }
    }
}

/** ワールド座標をセル尺寸で丸めたヒートマップの 1 マス。 */
data class ReplayHeatmapCell(
    val world: String,
    val cellX: Int,
    val cellY: Int,
    val cellZ: Int,
    val broken: Int,
    val placed: Int,
) {
    init {
        AnalyticsLimits.requireSafeText(world, "ワールド名")
        require(broken >= 0 && placed >= 0) { "ヒートマップに負の値は使用できません。" }
    }

    val total: Int
        get() = broken + placed

    val key: String
        get() = "$world/$cellX/$cellY/$cellZ"
}

/**
 * 記録済みイベントから導いた解析結果。
 *
 * 件数と順序は入力が同じなら常に同じになる。上限を超えた種類は結果に含めず、
 * その数を overflow として明示する。
 */
class ReplayAnalyticsReport(
    sourceEventCount: Int,
    recognizedEventCount: Int,
    typeCounts: Map<String, Int>,
    participants: List<ReplayParticipantStats>,
    blocks: List<ReplayBlockStats>,
    heatmap: List<ReplayHeatmapCell>,
    invalidEventFields: Int,
    participantOverflow: Int,
    blockTypeOverflow: Int,
    heatmapCellOverflow: Int,
) {
    val sourceEventCount: Int = sourceEventCount
    val recognizedEventCount: Int = recognizedEventCount
    val typeCounts: Map<String, Int> = typeCounts.toMap()
    val participants: List<ReplayParticipantStats> = participants.toList()
    val blocks: List<ReplayBlockStats> = blocks.toList()
    val heatmap: List<ReplayHeatmapCell> = heatmap.toList()
    val invalidEventFields: Int = invalidEventFields
    val participantOverflow: Int = participantOverflow
    val blockTypeOverflow: Int = blockTypeOverflow
    val heatmapCellOverflow: Int = heatmapCellOverflow

    init {
        require(sourceEventCount >= 0 && recognizedEventCount >= 0) {
            "イベント数に負の値は使用できません。"
        }
        require(recognizedEventCount <= sourceEventCount) {
            "認識済みイベント数が総イベント数を超えています。"
        }
        require(invalidEventFields >= 0) { "不正イベント数に負の値は使用できません。" }
        require(participantOverflow >= 0 && blockTypeOverflow >= 0 && heatmapCellOverflow >= 0) {
            "上限超過数に負の値は使用できません。"
        }
    }
}
