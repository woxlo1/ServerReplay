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

/** `/sr list` の権限、一覧表示、失敗分類、引数検証を確認する。 */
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

        assertEquals(Messages.listHeader(2, false), messages[0])
        assertEquals(Messages.listEntry("alpha.srr", 3L, true), messages[1])
        assertEquals(Messages.listEntry("zeta.srr", 12L, false), messages[2])
        assertEquals(3, messages.size)
    }

    @Test
    fun `上限超過と省略件数を表示する`() {
        val entries = (0 until 25).map { index -> entry("f%02d.srr".format(index), 1L) }
        val messages = mutableListOf<String>()

        ListSubcommand(FakeSource(success(*entries.toTypedArray(), truncated = true))).execute(
            sender(messages, setOf(Permissions.STATUS)),
            "sr",
            emptyArray(),
            environment(),
        )

        assertEquals(Messages.listHeader(25, true), messages.first())
        assertEquals(20, messages.count { it.contains(".srr / 1バイト") })
        assertTrue(messages.contains(Messages.listOmitted(5)))
    }

    @Test
    fun `ディレクトリ欠落と読み取り失敗を分類する`() {
        val missingMessages = mutableListOf<String>()
        ListSubcommand(FakeSource(RecordingCatalogResult.DirectoryMissing)).execute(
            sender(missingMessages, setOf(Permissions.STATUS)),
            "sr",
            emptyArray(),
            environment(),
        )
        assertEquals(listOf(Messages.listMissing()), missingMessages)

        val failedMessages = mutableListOf<String>()
        ListSubcommand(FakeSource(RecordingCatalogResult.IoError)).execute(
            sender(failedMessages, setOf(Permissions.STATUS)),
            "sr",
            emptyArray(),
            environment(),
        )
        assertEquals(listOf(Messages.listFailed()), failedMessages)
        assertTrue(failedMessages.none { it.contains("Secret filesystem detail") })
    }

    @Test
    fun `引数がある場合は一覧を取得せず使用法を返す`() {
        for (args in listOf(arrayOf("extra"), arrayOf("a", "b"))) {
            val source = FakeSource(success(entry("server.srr")))
            val messages = mutableListOf<String>()

            ListSubcommand(source).execute(
                sender(messages, setOf(Permissions.STATUS)),
                "sr",
                args,
                environment(),
            )

            assertEquals(0, source.calls, "引数: ${args.joinToString()}")
            assertTrue(messages.contains(Messages.helpHeader()))
            assertTrue(messages.contains(Messages.helpFooter()))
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

        override fun list(): RecordingCatalogResult {
            calls++
            return result
        }
    }
}
