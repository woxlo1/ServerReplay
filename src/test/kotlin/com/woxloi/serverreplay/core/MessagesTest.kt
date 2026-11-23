package com.woxloi.serverreplay.core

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
    fun `ヘルプは区切り線とラベル付きの行で構成する`() {
        assertEquals(ServerReplayPrefix.HELP_SEPARATOR, Messages.helpHeader())
        assertEquals(ServerReplayPrefix.HELP_SEPARATOR, Messages.helpFooter())
        assertEquals("/sr help", Messages.helpLine("sr", "help"))
        assertEquals("/sr", Messages.helpLine("sr", ""))
    }
}
