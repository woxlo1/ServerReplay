package com.woxloi.serverreplay.command

import kotlin.test.Test
import kotlin.test.assertEquals

/** UsageFormatter が選択肢を複数行へ展開することを確認する。 */
class UsageFormatterTest {

    @Test
    fun `選択肢を 1 行ずつに展開する`() {
        assertEquals(listOf("test a", "test b"), UsageFormatter.expand("test <a|b>"))
        assertEquals(listOf("test a", "test b"), UsageFormatter.expand("test a|b"))
    }

    @Test
    fun `選択肢がなければそのまま返す`() {
        assertEquals(listOf("help"), UsageFormatter.expand("help"))
        assertEquals(listOf("seek <time>"), UsageFormatter.expand("seek <time>"))
    }
}
