package com.woxloi.serverreplay.debugger.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** ブレークポイント条件の server-free 契約を確認する。 */
class ReplayBreakpointTest {

    @Test
    fun `指定した条件がすべて一致したときだけ検出する`() {
        val entry = ReplayTraceEntry(7L, 20L, "CONTAINER_CHANGE", "world")
        val all = ReplayBreakpoint(type = "CONTAINER_CHANGE", world = "world", sequence = 7L)

        assertTrue(all.matches(entry))
        assertFalse(ReplayBreakpoint(type = "PLAYER_CHAT").matches(entry))
        assertFalse(ReplayBreakpoint(world = "other").matches(entry))
        assertFalse(ReplayBreakpoint(sequence = 8L).matches(entry))
    }

    @Test
    fun `単一条件でも検出できる`() {
        val entry = ReplayTraceEntry(1L, 0L, "SNAPSHOT", null)

        assertTrue(ReplayBreakpoint(type = "SNAPSHOT").matches(entry))
        assertTrue(ReplayBreakpoint(sequence = 1L).matches(entry))
        assertFalse(ReplayBreakpoint(world = "world").matches(entry))
    }

    @Test
    fun `条件がなければ生成できない`() {
        val error = assertFailsWith<IllegalArgumentException> { ReplayBreakpoint() }

        assertTrue(error.message!!.contains("条件"))
    }

    @Test
    fun `不正な条件は拒否する`() {
        val blank = assertFailsWith<IllegalArgumentException> {
            ReplayBreakpoint(type = "  ")
        }
        val control = assertFailsWith<IllegalArgumentException> {
            ReplayBreakpoint(world = "wor\u001Fld")
        }
        val negative = assertFailsWith<IllegalArgumentException> {
            ReplayBreakpoint(sequence = -1L)
        }

        assertTrue(blank.message!!.contains("種別"))
        assertTrue(control.message!!.contains("ワールド名"))
        assertTrue(negative.message!!.contains("連番"))
    }

    @Test
    fun `条件値は不変に保持する`() {
        val breakpoint = ReplayBreakpoint(type = "PLAYER_JOIN")

        assertEquals("PLAYER_JOIN", breakpoint.type)
        assertEquals(null, breakpoint.world)
        assertEquals(null, breakpoint.sequence)
    }
}
