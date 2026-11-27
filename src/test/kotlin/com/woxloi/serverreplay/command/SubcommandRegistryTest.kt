package com.woxloi.serverreplay.command

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.bukkit.command.CommandSender

/** SubcommandRegistry の検索と一覧取得を確認する。 */
class SubcommandRegistryTest {

    @Test
    fun `大文字小文字を区別せずに検索する`() {
        val registry = SubcommandRegistry(listOf(FakeSubcommand("help"), FakeSubcommand("status")))

        assertNotNull(registry.find("HELP"))
        assertNull(registry.find("unknown"))
    }

    @Test
    fun `登録済みの名前を返す`() {
        val registry = SubcommandRegistry(listOf(FakeSubcommand("reload"), FakeSubcommand("help")))

        assertEquals(setOf("help", "reload"), registry.names().toSet())
    }

    private class FakeSubcommand(override val name: String) : Subcommand {
        override val permission: String? = null
        override val description = "テスト用のサブコマンド"

        override fun execute(sender: CommandSender, label: String, args: Array<out String>, environment: CommandEnvironment) = Unit
    }
}
