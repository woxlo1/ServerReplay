package com.woxloi.serverreplay.recording.movement

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** プレイヤー移動の間引きゲートを Bukkit なしで確認する。 */
class PlayerMoveThrottleTest {

    @Test
    fun `初回は採用し間隔未満のサンプルは拒否する`() {
        val throttle = PlayerMoveThrottle(5)

        assertTrue(throttle.shouldRecord(UUID_A, 100L))
        assertFalse(throttle.shouldRecord(UUID_A, 104L))
        assertTrue(throttle.shouldRecord(UUID_A, 105L))
    }

    @Test
    fun `拒否されたサンプルは採用時刻を進めない`() {
        val throttle = PlayerMoveThrottle(20)

        assertTrue(throttle.shouldRecord(UUID_A, 0L))
        repeat(19) { tick -> assertFalse(throttle.shouldRecord(UUID_A, tick.toLong() + 1L)) }
        assertTrue(throttle.shouldRecord(UUID_A, 20L))
    }

    @Test
    fun `同じ時刻と後退した時刻は拒否する`() {
        val throttle = PlayerMoveThrottle(1)

        assertTrue(throttle.shouldRecord(UUID_A, 100L))
        assertFalse(throttle.shouldRecord(UUID_A, 100L))
        assertFalse(throttle.shouldRecord(UUID_A, 99L))
        assertTrue(throttle.shouldRecord(UUID_A, 101L))
    }

    @Test
    fun `UUID ごとに採用時刻を独立して持つ`() {
        val throttle = PlayerMoveThrottle(5)

        assertTrue(throttle.shouldRecord(UUID_A, 10L))
        assertFalse(throttle.shouldRecord(UUID_A, 11L))
        assertTrue(throttle.shouldRecord(UUID_B, 10L))
        assertTrue(throttle.shouldRecord(UUID_A, 15L))
    }

    @Test
    fun `追跡上限に達したら最古の UUID を破棄する`() {
        val throttle = PlayerMoveThrottle(1, 2)

        assertTrue(throttle.shouldRecord(UUID_A, 0L))
        assertTrue(throttle.shouldRecord(UUID_B, 0L))
        assertEquals(2, throttle.trackedPlayers)

        assertTrue(throttle.shouldRecord(UUID_C, 0L))
        assertEquals(2, throttle.trackedPlayers)
        // 破棄された UUID は次のサンプルが採用される。
        assertTrue(throttle.shouldRecord(UUID_A, 1L))
        assertEquals(2, throttle.trackedPlayers)
    }

    @Test
    fun `退出時の破棄で同じ UUID を再び採用できる`() {
        val throttle = PlayerMoveThrottle(5)

        assertTrue(throttle.shouldRecord(UUID_A, 0L))
        assertFalse(throttle.shouldRecord(UUID_A, 1L))
        throttle.forget(UUID_A)
        assertEquals(0, throttle.trackedPlayers)
        assertTrue(throttle.shouldRecord(UUID_A, 0L))
    }

    @Test
    fun `不正な間隔と不正な UUID は拒否する`() {
        listOf(0, -1, 21).forEach { interval ->
            assertFailsWith<IllegalArgumentException> { PlayerMoveThrottle(interval) }
        }
        val throttle = PlayerMoveThrottle(1)
        assertFailsWith<IllegalArgumentException> { throttle.shouldRecord("not-a-uuid", 0L) }
        assertFailsWith<IllegalArgumentException> { PlayerMoveThrottle(1, 0) }
    }

    private companion object {
        const val UUID_A = "00000000-0000-4000-8000-000000000001"
        const val UUID_B = "00000000-0000-4000-8000-000000000002"
        const val UUID_C = "00000000-0000-4000-8000-000000000003"
    }
}
