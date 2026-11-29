package com.woxloi.serverreplay.recording.snapshot

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** TerrainPatchSettings が決める取得座標を確認する。Bukkit のワールドは使わない。 */
class TerrainPatchSettingsTest {

    @Test
    fun `既定設定は第一段と同じ 8×8 の床面を返す`() {
        val coordinates = TerrainPatchSettings.DEFAULT.coordinates(10.9, 65.7, 3.2)

        assertEquals(TerrainBlockSnapshot.MAX_PER_SNAPSHOT, coordinates.size)
        assertEquals(TerrainPatchCoordinate(6, 64, -1), coordinates.first())
        assertEquals(TerrainPatchCoordinate(13, 64, 6), coordinates.last())
        assertEquals(coordinates, coordinates.sortedWith(compareBy({ it.x }, { it.z })))
    }

    @Test
    fun `半径 1 は起点を含む 2×2 を返す`() {
        val settings = TerrainPatchSettings(enabled = true, radius = 1)

        assertEquals(
            listOf(
                TerrainPatchCoordinate(-1, 9, -1),
                TerrainPatchCoordinate(-1, 9, 0),
                TerrainPatchCoordinate(0, 9, -1),
                TerrainPatchCoordinate(0, 9, 0),
            ),
            settings.coordinates(0.4, 10.9, 0.6),
        )
    }

    @Test
    fun `不正な半径は日本語で拒否する`() {
        listOf(0, 5, -1).forEach { radius ->
            val error = assertFailsWith<IllegalArgumentException> {
                TerrainPatchSettings(enabled = true, radius = radius)
            }
            assertTrue(error.message!!.contains("1 〜 4"), "拒否されませんでした: $radius")
        }
    }

    @Test
    fun `無効化された設定と非有限な起点は空を返す`() {
        assertTrue(TerrainPatchSettings(enabled = false, radius = 4).coordinates(1.0, 64.0, 1.0).isEmpty())

        val settings = TerrainPatchSettings.DEFAULT
        assertTrue(settings.coordinates(Double.NaN, 64.0, 1.0).isEmpty())
        assertTrue(settings.coordinates(1.0, Double.POSITIVE_INFINITY, 1.0).isEmpty())
        assertTrue(settings.coordinates(1.0, 64.0, Double.NEGATIVE_INFINITY).isEmpty())
    }

    @Test
    fun `記録形式の範囲外になる座標だけを除外する`() {
        val settings = TerrainPatchSettings(enabled = true, radius = 1)

        val horizontal = settings.coordinates(30_000_000.9, 0.9, -29_999_999.2)
        assertEquals(
            listOf(
                TerrainPatchCoordinate(29_999_999, -1, -30_000_000),
                TerrainPatchCoordinate(30_000_000, -1, -30_000_000),
            ),
            horizontal,
        )

        assertTrue(settings.coordinates(1.0, -63.2, 1.0).isEmpty())
        assertTrue(settings.coordinates(1.0, 321.0, 1.0).isEmpty())
    }
}
