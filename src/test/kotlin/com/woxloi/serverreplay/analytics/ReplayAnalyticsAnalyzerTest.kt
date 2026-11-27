package com.woxloi.serverreplay.analytics

import com.woxloi.serverreplay.recording.session.EventRecorder
import com.woxloi.serverreplay.recording.session.RecordingEvent
import com.woxloi.serverreplay.replay.file.ReplaySession
import com.woxloi.serverreplay.replay.file.ReplayTimeline
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** 解析が記録済みイベントだけを根拠に、決定的な統計を返すことを確認する。 */
class ReplayAnalyticsAnalyzerTest {

    @Test
    fun `参加とチャットとコンテナ操作を参加者ごとに集計する`() {
        val session = session(
            event(0L, 0L, EventRecorder.TYPE_PLAYER_JOIN, player = "Alice"),
            event(
                1L,
                1L,
                EventRecorder.TYPE_PLAYER_CHAT,
                player = "Alice",
                message = "hello",
            ),
            event(
                2L,
                2L,
                EventRecorder.TYPE_CONTAINER_CHANGE,
                player = "Alice",
                blockType = "CHEST",
            ),
            event(3L, 3L, EventRecorder.TYPE_PLAYER_QUIT, player = "Alice"),
            event(4L, 4L, EventRecorder.TYPE_PLAYER_JOIN, player = "Bob"),
        )

        val report = ReplayAnalyticsAnalyzer().analyze(session)

        assertEquals(5, report.sourceEventCount)
        assertEquals(5, report.recognizedEventCount)
        assertEquals(0, report.invalidEventFields)
        val alice = report.participants.single { it.player == "Alice" }
        assertEquals(1, alice.joins)
        assertEquals(1, alice.quits)
        assertEquals(1, alice.chats)
        assertEquals(1, alice.containerChanges)
        assertEquals(4, alice.total)
        assertEquals(1, report.participants.single { it.player == "Bob" }.joins)
    }

    @Test
    fun `ブロック破壊と設置を種別と負座標のセルへ集計する`() {
        val session = session(
            event(
                0L,
                0L,
                EventRecorder.TYPE_BLOCK_BREAK,
                player = "Alice",
                blockType = "STONE",
                x = 15,
                y = 64,
                z = 15,
            ),
            event(
                1L,
                1L,
                EventRecorder.TYPE_BLOCK_PLACE,
                player = "Bob",
                blockType = "DIRT",
                x = -16,
                y = 64,
                z = -1,
            ),
            event(
                2L,
                2L,
                EventRecorder.TYPE_BLOCK_BREAK,
                player = "Alice",
                blockType = "DIRT",
                x = -1,
                y = 64,
                z = -1,
            ),
        )

        val report = ReplayAnalyticsAnalyzer(cellSize = 16).analyze(session)

        assertEquals(listOf("DIRT", "STONE"), report.blocks.map { it.blockType })
        assertEquals(1, report.blocks.single { it.blockType == "DIRT" }.placed)
        assertEquals(1, report.blocks.single { it.blockType == "DIRT" }.broken)
        assertEquals(3, report.heatmap.sumOf { it.total })
        val negativeCell = report.heatmap.single { it.cellX == -1 && it.cellZ == -1 }
        assertEquals(2, negativeCell.total)
        assertEquals(1, report.heatmap.single { it.cellX == 0 && it.cellZ == 0 }.total)
    }

    @Test
    fun `不正なフィールドは無効として数え未知種別は認識しない`() {
        val session = session(
            RecordingEvent(0L, 0L, "CUSTOM_EVENT", "world"),
            event(
                1L,
                1L,
                EventRecorder.TYPE_BLOCK_BREAK,
                player = "Alice",
                blockType = "STONE",
                x = Int.MAX_VALUE,
                y = 64,
                z = 0,
            ),
            event(2L, 2L, EventRecorder.TYPE_PLAYER_JOIN, player = ""),
        )

        val report = ReplayAnalyticsAnalyzer().analyze(session)

        assertEquals(3, report.sourceEventCount)
        assertEquals(2, report.recognizedEventCount)
        assertEquals(2, report.invalidEventFields)
        assertEquals(1, report.typeCounts["CUSTOM_EVENT"])
        assertTrue(report.participants.isEmpty())
        assertTrue(report.blocks.isEmpty())
    }

    @Test
    fun `同点の結果は名前順で決定的に並ぶ`() {
        val session = session(
            event(0L, 0L, EventRecorder.TYPE_PLAYER_JOIN, player = "Bob"),
            event(1L, 1L, EventRecorder.TYPE_PLAYER_JOIN, player = "Alice"),
        )
        val analyzer = ReplayAnalyticsAnalyzer()

        val first = analyzer.analyze(session)
        val second = analyzer.analyze(session)

        assertEquals(listOf("Alice", "Bob"), first.participants.map { it.player })
        assertEquals(first.participants, second.participants)
        assertEquals(first.heatmap, second.heatmap)
    }

    @Test
    fun `参加者上限を超えた項目は除外数で明示する`() {
        val events = (0..AnalyticsLimits.MAX_PARTICIPANTS).map { index ->
            event(
                index.toLong(),
                index.toLong(),
                EventRecorder.TYPE_PLAYER_JOIN,
                player = "p%03d".format(index),
            )
        }

        val report = ReplayAnalyticsAnalyzer().analyze(session(*events.toTypedArray()))

        assertEquals(AnalyticsLimits.MAX_PARTICIPANTS, report.participants.size)
        assertEquals(1, report.participantOverflow)
    }

    @Test
    fun `セル尺寸は指定範囲内だけ許可する`() {
        listOf(0, -1, 257).forEach { size ->
            assertFailsWith<IllegalArgumentException> { ReplayAnalyticsAnalyzer(cellSize = size) }
        }
        ReplayAnalyticsAnalyzer(cellSize = 1)
        ReplayAnalyticsAnalyzer(cellSize = AnalyticsLimits.MAX_CELL_SIZE)
    }

    private fun session(vararg events: RecordingEvent): ReplaySession =
        ReplaySession(ReplayTimeline("session", 0L, events.toList()))

    private fun event(
        sequence: Long,
        timestamp: Long,
        type: String,
        player: String? = null,
        message: String? = null,
        blockType: String? = null,
        x: Int? = null,
        y: Int? = null,
        z: Int? = null,
    ): RecordingEvent {
        val fields = LinkedHashMap<String, String>()
        player?.let { fields[EventRecorder.FIELD_PLAYER] = it }
        message?.let { fields[EventRecorder.FIELD_MESSAGE] = it }
        blockType?.let { fields[EventRecorder.FIELD_BLOCK_TYPE] = it }
        x?.let { fields[EventRecorder.FIELD_X] = it.toString() }
        y?.let { fields[EventRecorder.FIELD_Y] = it.toString() }
        z?.let { fields[EventRecorder.FIELD_Z] = it.toString() }
        return RecordingEvent(sequence, timestamp, type, "world", fields)
    }
}
