package com.woxloi.serverreplay.command.list

import com.woxloi.serverreplay.command.CommandEnvironment
import com.woxloi.serverreplay.command.Permissions
import com.woxloi.serverreplay.core.config.ConfigManager
import com.woxloi.serverreplay.core.message.Messages
import com.woxloi.serverreplay.core.module.ModuleManager
import com.woxloi.serverreplay.core.module.PluginLogger
import com.woxloi.serverreplay.recording.catalog.RecordingCatalogResult
import com.woxloi.serverreplay.recording.catalog.RecordingEntry
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.bukkit.command.CommandSender
import sun.misc.Unsafe

/** `/sr list` の権限、引数検証、サーバー絞り込み、ページング、失敗分類を確認する。 */
class ListSubcommandTest {

    @Test
    fun `status 権限がなければ一覧を取得しない`() {
        val source = FakeSource(success(entry("server.srr")))
        val messages = mutableListOf<String>()

        ListSubcommand(source).execute(
            sender(messages, emptySet()),
            "sr",
            emptyArray(),
            environment(),
        )

        assertEquals(listOf(Messages.noPermission()), messages)
        assertEquals(0, source.calls)
    }

    @Test
    fun `一覧境界が無効なら利用不可を返す`() {
        val messages = mutableListOf<String>()

        ListSubcommand(null).execute(
            sender(messages, setOf(Permissions.STATUS)),
            "sr",
            emptyArray(),
            environment(),
        )

        assertEquals(listOf(Messages.listUnavailable()), messages)
    }

    @Test
    fun `記録がなければ空の一覧を返す`() {
        val messages = mutableListOf<String>()

        ListSubcommand(FakeSource(success())).execute(
            sender(messages, setOf(Permissions.STATUS)),
            "sr",
            emptyArray(),
            environment(),
        )

        assertEquals(listOf(Messages.listEmpty()), messages)
    }

    @Test
    fun `ファイル名順の一覧とマニフェストの有無を表示する`() {
        val result = success(
            entry("alpha.srr", 3L, true),
            entry("zeta.srr", 12L, false),
        )
        val messages = mutableListOf<String>()

        ListSubcommand(FakeSource(result)).execute(
            sender(messages, setOf(Permissions.STATUS)),
            "sr",
            emptyArray(),
            environment(),
        )

        assertEquals(Messages.listHeader(2, false, null, 1), messages[0])
        assertEquals(Messages.listEntry("alpha.srr", 3L, true), messages[1])
        assertEquals(Messages.listEntry("zeta.srr", 12L, false), messages[2])
        assertEquals(3, messages.size)
    }

    @Test
    fun `サーバーIDを境界へ渡し表示にも反映する`() {
        val source = FakeSource(success(entry("alpha.srr")))
        val messages = mutableListOf<String>()

        ListSubcommand(source).execute(
            sender(messages, setOf(Permissions.STATUS)),
            "sr",
            arrayOf("paper-1"),
            environment(),
        )

        assertEquals(listOf<String?>("paper-1"), source.receivedServerIds)
        assertEquals(Messages.listHeader(1, false, "paper-1", 1), messages[0])
        assertEquals(Messages.listEntry("alpha.srr", 1L, false), messages[1])
    }

    @Test
    fun `ページ番号は一覧の指定範囲だけを表示する`() {
        val entries = (1..25).map { index -> entry("f%02d.srr".format(index), 1L) }
        val messages = mutableListOf<String>()

        ListSubcommand(FakeSource(success(*entries.toTypedArray(), truncated = true))).execute(
            sender(messages, setOf(Permissions.STATUS)),
            "sr",
            arrayOf("paper-1", "2"),
            environment(),
        )

        assertEquals(Messages.listHeader(5, true, "paper-1", 2), messages.first())
        assertEquals(5, messages.count { it.contains(".srr / 1バイト") })
        assertTrue(messages.contains(Messages.listEntry("f21.srr", 1L, false)))
        assertTrue(messages.contains(Messages.listEntry("f25.srr", 1L, false)))
        assertTrue(messages.none { it.contains("f20.srr") })
    }

    @Test
    fun `数値のサーバーIDはページを明示して指定する`() {
        val source = FakeSource(success(entry("alpha.srr")))
        val messages = mutableListOf<String>()

        ListSubcommand(source).execute(
            sender(messages, setOf(Permissions.STATUS)),
            "sr",
            arrayOf("3", "1"),
            environment(),
        )

        assertEquals(listOf<String?>("3"), source.receivedServerIds)
        assertEquals(Messages.listHeader(1, false, "3", 1), messages[0])
    }

    @Test
    fun `範囲外のページは空ページを返す`() {
        val messages = mutableListOf<String>()
        val entries = (1..25).map { index -> entry("f%02d.srr".format(index)) }

        ListSubcommand(FakeSource(success(*entries.toTypedArray()))).execute(
            sender(messages, setOf(Permissions.STATUS)),
            "sr",
            arrayOf("3"),
            environment(),
        )

        assertEquals(listOf(Messages.listEmptyPage(3)), messages)
    }

    @Test
    fun `最大ページ番号を受け付ける`() {
        val entries = (1..25).map { index -> entry("f%02d.srr".format(index)) }
        val source = FakeSource(success(*entries.toTypedArray()))
        val messages = mutableListOf<String>()

        ListSubcommand(source).execute(
            sender(messages, setOf(Permissions.STATUS)),
            "sr",
            arrayOf("paper-1", "52"),
            environment(),
        )

        assertEquals(1, source.calls)
        assertEquals(listOf(Messages.listEmptyPage(52, "paper-1")), messages)
    }

    @Test
    fun `不正なページ番号は一覧を取得せずに拒否する`() {
        for (page in listOf("0", "53", "001", "abc", "-1", " 1", "1x", "")) {
            val source = FakeSource(success(entry("server.srr")))
            val messages = mutableListOf<String>()

            ListSubcommand(source).execute(
                sender(messages, setOf(Permissions.STATUS)),
                "sr",
                arrayOf("paper-1", page),
                environment(),
            )

            assertEquals(0, source.calls, "ページ: $page")
            assertEquals(listOf(Messages.listInvalidArgument("ページ番号")), messages, "ページ: $page")
        }
    }

    @Test
    fun `不正なサーバーIDは一覧を取得せずに拒否する`() {
        for (serverId in listOf("", "../outside", "a/b", "a.b", "サーバー", "bad§id", "bad\u0001id")) {
            val source = FakeSource(success(entry("server.srr")))
            val messages = mutableListOf<String>()

            ListSubcommand(source).execute(
                sender(messages, setOf(Permissions.STATUS)),
                "sr",
                arrayOf(serverId),
                environment(),
            )

            assertEquals(0, source.calls, "サーバー ID: $serverId")
            assertEquals(listOf(Messages.listInvalidServerId()), messages, "サーバー ID: $serverId")
        }
    }

    @Test
    fun `引数が多すぎる場合は使用法を返す`() {
        val source = FakeSource(success(entry("server.srr")))
        val messages = mutableListOf<String>()

        ListSubcommand(source).execute(
            sender(messages, setOf(Permissions.STATUS)),
            "sr",
            arrayOf("paper-1", "1", "extra"),
            environment(),
        )

        assertEquals(0, source.calls)
        assertTrue(messages.contains(Messages.helpHeader()))
        assertTrue(messages.contains(Messages.helpFooter()))
        assertTrue(messages.contains(Messages.helpLine("sr", "list [server-id] [page]")))
    }

    @Test
    fun `コアの失敗理由を日本語メッセージへ分類する`() {
        val cases = listOf(
            RecordingCatalogResult.DirectoryMissing to Messages.listMissing(),
            RecordingCatalogResult.InvalidServerId to Messages.listInvalidServerId(),
            RecordingCatalogResult.PathRejected to Messages.listPathRejected(),
            RecordingCatalogResult.IoError to Messages.listFailed(),
        )
        for ((result, expected) in cases) {
            val messages = mutableListOf<String>()
            ListSubcommand(FakeSource(result)).execute(
                sender(messages, setOf(Permissions.STATUS)),
                "sr",
                arrayOf("paper-1"),
                environment(),
            )
            assertEquals(listOf(expected), messages)
            assertTrue(messages.none { it.contains("Secret filesystem detail") })
        }
    }

    private fun success(
        vararg entries: RecordingEntry,
        truncated: Boolean = false,
    ): RecordingCatalogResult.Success = RecordingCatalogResult.Success(entries.toList(), truncated)

    private fun entry(
        fileName: String,
        sizeBytes: Long = 1L,
        manifestPresent: Boolean = false,
    ): RecordingEntry = RecordingEntry(fileName, sizeBytes, manifestPresent)

    private fun environment(): CommandEnvironment {
        val logger = PluginLogger(Logger.getLogger("serverreplay-list-command-test-${System.nanoTime()}"))
        return CommandEnvironment("test", allocate(ConfigManager::class.java), ModuleManager(logger), null)
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T : Any> allocate(type: Class<T>): T {
        val field = Unsafe::class.java.getDeclaredField("theUnsafe")
        field.isAccessible = true
        return (field.get(null) as Unsafe).allocateInstance(type) as T
    }

    private fun sender(messages: MutableList<String>, permissions: Set<String>): CommandSender {
        val handler = InvocationHandler { _, method, args ->
            when (method.name) {
                "sendMessage" -> {
                    val value = args?.firstOrNull()
                    if (value is String) messages += value
                    if (value is Array<*>) messages += value.filterIsInstance<String>()
                    null
                }

                "hasPermission" -> permissions.contains(args?.firstOrNull() as? String)
                "getName" -> "tester"
                else -> if (method.returnType == Boolean::class.javaPrimitiveType) false else null
            }
        }
        return Proxy.newProxyInstance(
            CommandSender::class.java.classLoader,
            arrayOf(CommandSender::class.java),
            handler,
        ) as CommandSender
    }

    private class FakeSource(private val result: RecordingCatalogResult) : RecordingCatalogSource {
        var calls = 0
            private set
        val receivedServerIds = mutableListOf<String?>()

        override fun list(serverId: String?): RecordingCatalogResult {
            calls++
            receivedServerIds += serverId
            return result
        }
    }
}
