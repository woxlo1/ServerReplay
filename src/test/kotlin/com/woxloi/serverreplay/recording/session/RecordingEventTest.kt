package com.woxloi.serverreplay.recording.session

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** RecordingEvent の検証と不変性を確認する。 */
class RecordingEventTest {

    @Test
    fun `イベント種別が空の場合は拒否する`() {
        assertFailsWith<IllegalArgumentException> {
            RecordingEvent(sequence = 0, timestampNanos = 1L, type = " ")
        }
    }

    @Test
    fun `連番が負の場合は拒否する`() {
        assertFailsWith<IllegalArgumentException> {
            RecordingEvent(sequence = -1, timestampNanos = 1L, type = "PLAYER_MOVE")
        }
    }

    @Test
    fun `追加情報とワールド名を保持する`() {
        val event = RecordingEvent(
            sequence = 3,
            timestampNanos = 1_000L,
            type = "BLOCK_BREAK",
            world = "world",
            fields = mapOf("x" to "1", "y" to "2", "z" to "3"),
        )

        assertEquals("world", event.world)
        assertEquals(mapOf("x" to "1", "y" to "2", "z" to "3"), event.fields)
    }
}
