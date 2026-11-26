package com.woxloi.serverreplay.api

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** 確認応答の整合性テスト。 */
class CustomEventAckTest {

    @Test
    fun `受け入れ応答は連番だけを保持する`() {
        val ack = CustomEventAck.accepted(7L)

        assertEquals(CustomEventStatus.ACCEPTED, ack.status)
        assertEquals(7L, ack.sequence)
        assertEquals(null, ack.rejection)
    }

    @Test
    fun `拒否応答には理由が必要で連番は持たない`() {
        val ack = CustomEventAck.rejected(CustomEventRejection.INVALID_FIELDS)

        assertEquals(CustomEventStatus.REJECTED, ack.status)
        assertEquals(CustomEventRejection.INVALID_FIELDS, ack.rejection)
        assertEquals(null, ack.sequence)
        assertFailsWith<IllegalArgumentException> { CustomEventAck(CustomEventStatus.REJECTED) }
    }

    @Test
    fun `利用不可と破棄は理由と連番を持たない`() {
        assertEquals(CustomEventAck(CustomEventStatus.UNAVAILABLE), CustomEventAck.unavailable())
        assertEquals(CustomEventAck(CustomEventStatus.DROPPED), CustomEventAck.dropped())
        assertFailsWith<IllegalArgumentException> {
            CustomEventAck(CustomEventStatus.DROPPED, sequence = 1L)
        }
    }
}
