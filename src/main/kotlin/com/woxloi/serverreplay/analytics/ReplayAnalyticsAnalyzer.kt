package com.woxloi.serverreplay.analytics

import com.woxloi.serverreplay.recording.session.EventRecorder
import com.woxloi.serverreplay.replay.file.ReplaySession
import java.util.TreeMap
import kotlin.math.max

/**
 * 再生セッションのタイムラインから統計とヒートマップを導くサーバー不要の解析器。
 *
 * カーソルを変更せず、現在の recorder が実際に発行するイベントだけを集計する。
 * 未知の種別は typeCounts には含めるが、認識済みイベントには数えない。
 */
class ReplayAnalyticsAnalyzer(private val cellSize: Int = AnalyticsLimits.DEFAULT_CELL_SIZE) {

    init {
        AnalyticsLimits.requireCellSize(cellSize)
    }

    fun analyze(session: ReplaySession): ReplayAnalyticsReport {
        val typeCounts = TreeMap<String, Int>()
        val participants = HashMap<String, MutableParticipant>()
        val blocks = HashMap<String, MutableBlock>()
        val cells = LinkedHashMap<String, MutableCell>()
        var recognized = 0
        var invalid = 0

        session.timeline.events.forEach { event ->
            typeCounts[event.type] = (typeCounts[event.type] ?: 0) + 1
            val player = event.fields[EventRecorder.FIELD_PLAYER]
            val world = event.world
            when (event.type) {
                EventRecorder.TYPE_PLAYER_JOIN -> {
                    recognized++
                    if (AnalyticsLimits.isSafeText(player)) {
                        participants.getOrPut(player!!) { MutableParticipant(player) }.joins++
                    } else {
                        invalid++
                    }
                }

                EventRecorder.TYPE_PLAYER_QUIT -> {
                    recognized++
                    if (AnalyticsLimits.isSafeText(player)) {
                        participants.getOrPut(player!!) { MutableParticipant(player) }.quits++
                    } else {
                        invalid++
                    }
                }

                EventRecorder.TYPE_PLAYER_CHAT -> {
                    recognized++
                    val message = event.fields[EventRecorder.FIELD_MESSAGE]
                    if (AnalyticsLimits.isSafeText(player) && !message.isNullOrBlank()) {
                        participants.getOrPut(player!!) { MutableParticipant(player) }.chats++
                    } else {
                        invalid++
                    }
                }

                EventRecorder.TYPE_CONTAINER_CHANGE -> {
                    recognized++
                    if (AnalyticsLimits.isSafeText(player)) {
                        participants.getOrPut(player!!) { MutableParticipant(player) }.containerChanges++
                    } else {
                        invalid++
                    }
                }

                EventRecorder.TYPE_BLOCK_BREAK,
                EventRecorder.TYPE_BLOCK_PLACE,
                -> {
                    recognized++
                    val blockType = event.fields[EventRecorder.FIELD_BLOCK_TYPE]
                    val x = event.fields[EventRecorder.FIELD_X]?.toIntOrNull()
                    val y = event.fields[EventRecorder.FIELD_Y]?.toIntOrNull()
                    val z = event.fields[EventRecorder.FIELD_Z]?.toIntOrNull()
                    val coordinatesValid = x != null && y != null && z != null &&
                        AnalyticsLimits.isSafeCoordinate(x, y, z)
                    if (AnalyticsLimits.isSafeText(player) &&
                        AnalyticsLimits.isSafeText(blockType) &&
                        AnalyticsLimits.isSafeText(world) &&
                        coordinatesValid
                    ) {
                        val broken = event.type == EventRecorder.TYPE_BLOCK_BREAK
                        val account = participants.getOrPut(player!!) { MutableParticipant(player) }
                        if (broken) account.blocksBroken++ else account.blocksPlaced++
                        val block = blocks.getOrPut(blockType!!) { MutableBlock(blockType) }
                        if (broken) block.broken++ else block.placed++
                        val cellX = Math.floorDiv(x!!, cellSize)
                        val cellY = Math.floorDiv(y!!, cellSize)
                        val cellZ = Math.floorDiv(z!!, cellSize)
                        val key = "$world/$cellX/$cellY/$cellZ"
                        val cell = cells.getOrPut(key) { MutableCell(world!!, cellX, cellY, cellZ) }
                        if (broken) cell.broken++ else cell.placed++
                    } else {
                        invalid++
                    }
                }

                else -> Unit
            }
        }

        val participantStats = participants.values
            .sortedWith(compareByDescending<MutableParticipant> { it.total }.thenBy { it.player })
            .take(AnalyticsLimits.MAX_PARTICIPANTS)
            .map {
                ReplayParticipantStats(
                    it.player,
                    it.joins,
                    it.quits,
                    it.chats,
                    it.blocksBroken,
                    it.blocksPlaced,
                    it.containerChanges,
                )
            }
        val blockStats = blocks.values
            .sortedWith(compareByDescending<MutableBlock> { it.broken + it.placed }.thenBy { it.blockType })
            .take(AnalyticsLimits.MAX_BLOCK_TYPES)
            .map { ReplayBlockStats(it.blockType, it.broken, it.placed) }
        val heatmap = cells.values
            .sortedWith(
                compareByDescending<MutableCell> { it.broken + it.placed }
                    .thenBy { it.world }
                    .thenBy { it.cellX }
                    .thenBy { it.cellY }
                    .thenBy { it.cellZ },
            )
            .take(AnalyticsLimits.MAX_HEATMAP_CELLS)
            .map {
                ReplayHeatmapCell(
                    it.world,
                    it.cellX,
                    it.cellY,
                    it.cellZ,
                    it.broken,
                    it.placed,
                )
            }

        return ReplayAnalyticsReport(
            sourceEventCount = session.timeline.events.size,
            recognizedEventCount = recognized,
            typeCounts = typeCounts.toMap(),
            participants = participantStats,
            blocks = blockStats,
            heatmap = heatmap,
            invalidEventFields = invalid,
            participantOverflow = max(0, participants.size - participantStats.size),
            blockTypeOverflow = max(0, blocks.size - blockStats.size),
            heatmapCellOverflow = max(0, cells.size - heatmap.size),
        )
    }

    private class MutableParticipant(val player: String) {
        var joins = 0
        var quits = 0
        var chats = 0
        var blocksBroken = 0
        var blocksPlaced = 0
        var containerChanges = 0

        val total: Int
            get() = joins + quits + chats + blocksBroken + blocksPlaced + containerChanges
    }

    private class MutableBlock(val blockType: String) {
        var broken = 0
        var placed = 0
    }

    private class MutableCell(val world: String, val cellX: Int, val cellY: Int, val cellZ: Int) {
        var broken = 0
        var placed = 0
    }
}
