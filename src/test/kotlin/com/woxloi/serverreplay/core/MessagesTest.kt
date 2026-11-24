package com.woxloi.serverreplay.core

import com.woxloi.serverreplay.replay.ReplayState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** 表示メッセージのプレフィックスとコンソール出力の分離を確認する。 */
class MessagesTest {

    @Test
    fun `プレイヤー向けメッセージには共通プレフィックスが付く`() {
        assertTrue(Messages.configReloaded().startsWith(ServerReplayPrefix.LEGACY))
        assertTrue(Messages.noPermission().contains("権限"))
    }

    @Test
    fun `コンソール向けメッセージには色コードを付けない`() {
        assertFalse(ConsoleMessages.enabled().contains("§"))
        assertFalse(ConsoleMessages.moduleInitialized("test").contains("§"))
    }

    @Test
    fun `記録に関するコンソールメッセージは日本語で色コードを含まない`() {
        val started = ConsoleMessages.recordingStarted(8192)

        assertFalse(ConsoleMessages.recordingDisabled().contains("§"))
        assertTrue(started.contains("記録を開始しました"))
        assertTrue(started.contains("8192"))
        assertFalse(ConsoleMessages.recordingStopped().contains("§"))
        assertFalse(ConsoleMessages.snapshotCaptureStarted(100).contains("§"))
        assertFalse(ConsoleMessages.snapshotCaptureStopped().contains("§"))
    }

    @Test
    fun `リプレイのプレイヤー向けメッセージは日本語で共通プレフィックスを持つ`() {
        val status = Messages.replayStatus(ReplayState.PLAYING, 1500L, "server_01.srr")

        assertTrue(status.startsWith(ServerReplayPrefix.LEGACY))
        assertTrue(status.contains("再生中"))
        assertTrue(status.contains("1500ms"))
        assertTrue(status.contains("server_01.srr"))
        assertTrue(Messages.replayDisabled().contains("無効"))
        assertTrue(Messages.replayNoDefaultFile().contains("ファイル名"))
        assertTrue(Messages.replaySeeked(200L).contains("200ms"))
        assertTrue(Messages.replayFailed("理由").contains("理由"))
    }

    @Test
    fun `リプレイのコンソール向けメッセージは日本語で色コードを含まない`() {
        val messages = listOf(
            ConsoleMessages.replayDisabled(),
            ConsoleMessages.replayConfigured(true, 2, 64),
            ConsoleMessages.replayLoadStarted("server_01.srr"),
            ConsoleMessages.replayLoaded("server_01.srr", 12),
            ConsoleMessages.replayStarted("server_01.srr", 2),
            ConsoleMessages.replayResumed(),
            ConsoleMessages.replayPaused(),
            ConsoleMessages.replayStopped(),
            ConsoleMessages.replaySeeked(200L),
            ConsoleMessages.replayTaskStarted(2),
            ConsoleMessages.replayTaskStopped(),
            ConsoleMessages.replayNoDefaultFile(),
            ConsoleMessages.replayFileTooLarge("server_01.srr", 64),
            ConsoleMessages.replayLoadFailed("server_01.srr", "破損"),
            ConsoleMessages.replayFailed("失敗"),
        )

        messages.forEach { message ->
            assertFalse(message.contains("§"), message)
            assertTrue(message.isNotBlank())
        }
        assertTrue(ConsoleMessages.replayLoaded("server_01.srr", 12).contains("12"))
        assertTrue(ConsoleMessages.replayConfigured(true, 2, 64).contains("64MiB"))
    }

    @Test
    fun `ヘルプは区切り線とラベル付きの行で構成する`() {
        assertEquals(ServerReplayPrefix.HELP_SEPARATOR, Messages.helpHeader())
        assertEquals(ServerReplayPrefix.HELP_SEPARATOR, Messages.helpFooter())
        assertEquals("/sr help", Messages.helpLine("sr", "help"))
        assertEquals("/sr", Messages.helpLine("sr", ""))
    }
}
