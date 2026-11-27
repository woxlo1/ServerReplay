package com.woxloi.serverreplay.replay.model

import com.woxloi.serverreplay.replay.runtime.NoOpReplayWorldGateway
import com.woxloi.serverreplay.replay.runtime.ReplayWorldResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** ReplayWorldId の生成と拒否を確認する。 */
class ReplayWorldIdTest {

    @Test
    fun `ファイル名から小文字のワールド名を生成する`() {
        val id = successId(ReplayWorldId.fromFileName("mcid.srr"))

        assertEquals("mcid", id.value)
        assertEquals("replay_mcid_world", id.worldName)
    }

    @Test
    fun `大文字と記号は安全な識別子へ正規化する`() {
        val id = successId(ReplayWorldId.fromFileName("Server_01-A.srr"))

        assertEquals("server_01-a", id.value)
        assertEquals("replay_server_01-a_world", id.worldName)
    }

    @Test
    fun `区切り文字や別拡張子は日本語の理由で拒否する`() {
        val invalidNames = listOf(
            "",
            ".srr",
            "server",
            "server.txt",
            "../server.srr",
            "sub/server.srr",
            "sub\\server.srr",
            "/tmp/server.srr",
            "日本語.srr",
        )

        invalidNames.forEach { name ->
            val result = ReplayWorldId.fromFileName(name)
            assertTrue(result is ReplayWorldIdResult.Failure, "拒否されませんでした: $name")
            assertTrue(result.reason.isNotBlank(), "理由がありません: $name")
        }
    }

    @Test
    fun `長すぎる識別子は切り詰めず拒否する`() {
        val result = ReplayWorldId.fromFileName("${"a".repeat(33)}.srr")

        assertTrue(result is ReplayWorldIdResult.Failure)
        assertTrue(result.reason.contains("32"))
    }

    @Test
    fun `既定の gateway は利用不可を報告する`() {
        val id = successId(ReplayWorldId.fromFileName("server.srr"))

        assertEquals(false, NoOpReplayWorldGateway.isAvailable())
        assertTrue(NoOpReplayWorldGateway.create(id) is ReplayWorldResult.Failure)
        assertTrue(NoOpReplayWorldGateway.enter(id, emptyList()) is ReplayWorldResult.Failure)
        assertTrue(NoOpReplayWorldGateway.exit(id) is ReplayWorldResult.Failure)
        assertTrue(NoOpReplayWorldGateway.delete(id) is ReplayWorldResult.Failure)
    }

    private fun successId(result: ReplayWorldIdResult): ReplayWorldId {
        assertTrue(result is ReplayWorldIdResult.Success, result.toString())
        return result.id
    }
}
