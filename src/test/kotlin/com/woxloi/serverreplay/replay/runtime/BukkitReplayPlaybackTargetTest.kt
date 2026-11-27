package com.woxloi.serverreplay.replay.runtime

import com.woxloi.serverreplay.replay.model.ReplayBlockPosition
import com.woxloi.serverreplay.replay.playback.ReplayBlockPlaybackPlanner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.bukkit.Material
import org.bukkit.entity.EntityType

/**
 * Bukkit adapter のうち、サーバーインスタンスを作らずに確認できる静的検証だけをテストする。
 * 実ワールドへの書き込みは Paper スモークで別途確認する。
 */
class BukkitReplayPlaybackTargetTest {

    @Test
    fun `マテリアル名は完全一致だけを解決する`() {
        assertEquals(Material.STONE, BukkitReplayPlaybackTarget.resolveExact("STONE"))

        assertNull(BukkitReplayPlaybackTarget.resolveExact("stone"))
        assertNull(BukkitReplayPlaybackTarget.resolveExact(" STONE"))
        assertNull(BukkitReplayPlaybackTarget.resolveExact("NOT_A_MATERIAL"))
        assertNull(BukkitReplayPlaybackTarget.resolveExact(""))
    }

    @Test
    fun `エンティティ種別名は完全一致だけを解決する`() {
        assertEquals(EntityType.COW, BukkitReplayPlaybackTarget.resolveExactEntityType("COW"))

        assertNull(BukkitReplayPlaybackTarget.resolveExactEntityType("cow"))
        assertNull(BukkitReplayPlaybackTarget.resolveExactEntityType("NOT_AN_ENTITY"))
        assertNull(BukkitReplayPlaybackTarget.resolveExactEntityType(""))
    }

    @Test
    fun `水平座標の境界値を含めて検証する`() {
        assertTrue(
            BukkitReplayPlaybackTarget.isWithinHorizontalBounds(
                ReplayBlockPosition(
                    ReplayBlockPlaybackPlanner.MIN_COORDINATE,
                    0,
                    ReplayBlockPlaybackPlanner.MAX_COORDINATE,
                ),
            ),
        )
        assertFalse(
            BukkitReplayPlaybackTarget.isWithinHorizontalBounds(
                ReplayBlockPosition(
                    ReplayBlockPlaybackPlanner.MAX_COORDINATE + 1,
                    0,
                    0,
                ),
            ),
        )
        assertFalse(
            BukkitReplayPlaybackTarget.isWithinHorizontalBounds(
                ReplayBlockPosition(
                    0,
                    0,
                    ReplayBlockPlaybackPlanner.MIN_COORDINATE - 1,
                ),
            ),
        )
    }
}
