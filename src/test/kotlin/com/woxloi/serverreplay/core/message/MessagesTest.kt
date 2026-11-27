package com.woxloi.serverreplay.core.message

import com.woxloi.serverreplay.replay.model.ReplayState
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
        assertFalse(ConsoleMessages.containerRecordingRejected("理由").contains("§"))
        assertTrue(ConsoleMessages.containerRecordingRejected("理由").contains("理由"))
    }

    @Test
    fun `Developer API のコンソールメッセージは日本語で色コードを含まない`() {
        val message = ConsoleMessages.apiInstallFailed()

        assertTrue(message.contains("Developer API"))
        assertTrue(message.contains("失敗"))
        assertFalse(message.contains("§"))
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
    fun `デバッグのプレイヤー向けメッセージは日本語で共通プレフィックスを持つ`() {
        val header = Messages.debugInspectionHeader("server_01.srr", 1500L)
        val event = Messages.debugCurrentEvent(3L, "PLAYER_CHAT", "world")

        assertTrue(header.startsWith(ServerReplayPrefix.LEGACY))
        assertTrue(header.contains("server_01.srr"))
        assertTrue(header.contains("1500ms"))
        assertTrue(event.contains("#3 PLAYER_CHAT / world"))
        assertTrue(Messages.debugNoCurrentEvent().contains("なし"))
        assertTrue(Messages.debugProjectedState(2, 100L).contains("参加者 2 人"))
        assertTrue(Messages.debugNoProjectedState().contains("なし"))
        assertTrue(Messages.debugMatchedBreakpoints(1).contains("1 件"))
        assertTrue(Messages.debugInvalidArgument("理由").contains("理由"))
        assertTrue(Messages.debugLoadFailed().contains("読み込めませんでした"))
        assertTrue(Messages.debugPathRejected().contains("指定できません"))
        assertTrue(Messages.debugUnavailable().contains("利用できません"))
    }

    @Test
    fun `エクスポートのプレイヤー向けメッセージは日本語で共通プレフィックスを持つ`() {
        val completed = Messages.exportCompleted("server.srr", "server.camera.txt", 3, 2)

        assertTrue(completed.startsWith(ServerReplayPrefix.LEGACY))
        assertTrue(completed.contains("server.srr -> server.camera.txt"))
        assertTrue(completed.contains("フレーム 3 件 / マーカー 2 件"))
        assertTrue(Messages.exportUnavailable().contains("利用できません"))
        assertTrue(Messages.exportLoadFailed().contains("読み込めませんでした"))
        assertTrue(Messages.exportPathRejected().contains("指定できません"))
        assertTrue(Messages.exportInvalidArgument("理由").contains("理由"))
        assertTrue(Messages.exportFailed().contains("失敗しました"))
    }

    @Test
    fun `解析と検索のプレイヤー向けメッセージは日本語で共通プレフィックスを持つ`() {
        val statsHeader = Messages.statsHeader("server.srr", 16, 10, 8)
        val searchHeader = Messages.searchHeader("server.srr", "hello", 10, 2, true)

        assertTrue(statsHeader.startsWith(ServerReplayPrefix.LEGACY))
        assertTrue(statsHeader.contains("セル 16"))
        assertTrue(statsHeader.contains("全イベント 10 件"))
        assertTrue(Messages.statsCombatUnavailable().contains("なし"))
        assertTrue(Messages.statsInvalidArgument("理由").contains("理由"))
        assertTrue(searchHeader.startsWith(ServerReplayPrefix.LEGACY))
        assertTrue(searchHeader.contains("上限超過 あり"))
        assertTrue(Messages.searchHit(1000L, 1L, "PLAYER_CHAT", "world", "Alice").contains("1000ms / #1"))
        assertTrue(Messages.searchOmitted(3).contains("3 件"))
        assertTrue(Messages.searchUnavailable().contains("利用できません"))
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
            ConsoleMessages.replayTaskStartFailed("理由"),
            ConsoleMessages.replayTaskStopped(),
            ConsoleMessages.replayNoDefaultFile(),
            ConsoleMessages.replayFileTooLarge("server_01.srr", 64),
            ConsoleMessages.replayLoadFailed("server_01.srr", "破損"),
            ConsoleMessages.replayFailed("失敗"),
            ConsoleMessages.replayWorldConfigured(true),
            ConsoleMessages.replayWorldUnavailable(),
            ConsoleMessages.replayWorldCreating("replay_mcid_world"),
            ConsoleMessages.replayWorldCreated("replay_mcid_world"),
            ConsoleMessages.replayWorldCreateFailed("replay_mcid_world", "理由"),
            ConsoleMessages.replayWorldEntered("replay_mcid_world", 1),
            ConsoleMessages.replayWorldEnterFailed("replay_mcid_world", "理由"),
            ConsoleMessages.replayWorldExited("replay_mcid_world"),
            ConsoleMessages.replayWorldExitFailed("replay_mcid_world", "理由"),
            ConsoleMessages.replayWorldDeleted("replay_mcid_world"),
            ConsoleMessages.replayWorldDeleteFailed("replay_mcid_world", "理由"),
            ConsoleMessages.replayContainerChangePlaybackFailed("理由"),
            ConsoleMessages.replayContainerChangePlaybackApplied("replay_mcid_world", 3),
        )

        messages.forEach { message ->
            assertFalse(message.contains("§"), message)
            assertTrue(message.isNotBlank())
        }
        assertTrue(ConsoleMessages.replayLoaded("server_01.srr", 12).contains("12"))
        assertTrue(ConsoleMessages.replayConfigured(true, 2, 64).contains("64MiB"))
    }

    @Test
    fun `専用ワールドのメッセージは日本語で共通プレフィックスを持つ`() {
        val started = Messages.replayStartedInWorld("server.srr", "replay_mcid_world")

        assertTrue(started.startsWith(ServerReplayPrefix.LEGACY))
        assertTrue(started.contains("replay_mcid_world"))
        assertTrue(Messages.replayWorldUnavailable().contains("利用できません"))
        assertTrue(Messages.replayWorldCreationFailed().contains("作成"))
        assertTrue(Messages.replayWorldEnterFailed().contains("移動"))
        assertTrue(Messages.replayWorldCleanupFailed().contains("削除"))
    }

    @Test
    fun `ヘルプは区切り線とラベル付きの行で構成する`() {
        assertEquals(ServerReplayPrefix.HELP_SEPARATOR, Messages.helpHeader())
        assertEquals(ServerReplayPrefix.HELP_SEPARATOR, Messages.helpFooter())
        assertEquals("/sr help", Messages.helpLine("sr", "help"))
        assertEquals("/sr", Messages.helpLine("sr", ""))
    }
}
