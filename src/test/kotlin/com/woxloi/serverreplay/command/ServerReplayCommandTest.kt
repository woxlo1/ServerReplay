package com.woxloi.serverreplay.command

import com.woxloi.serverreplay.core.config.ConfigManager
import com.woxloi.serverreplay.core.message.Messages
import com.woxloi.serverreplay.core.module.ModuleManager
import com.woxloi.serverreplay.core.module.PluginLogger
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.bukkit.command.Command
import org.bukkit.command.CommandSender
import sun.misc.Unsafe

/** /serverreplay の引数なし実行を確認する。 */
class ServerReplayCommandTest {

    @Test
    fun `引数なしでもヘルプを表示しクラッシュしない`() {
        val messages = mutableListOf<String>()
        val result = newCommand().onCommand(recordingSender(messages), FakeCommand(), "serverreplay", emptyArray())

        assertTrue(result)
        assertEquals(Messages.helpHeader(), messages.firstOrNull())
        assertTrue(messages.any { it.contains("/serverreplay help") })
        assertTrue(messages.any { it.contains("/serverreplay debug") })
        assertTrue(messages.any { it.contains("/serverreplay export") })
        assertTrue(messages.any { it.contains("/serverreplay stats") })
        assertTrue(messages.any { it.contains("/serverreplay search") })
        assertEquals(Messages.helpFooter(), messages.lastOrNull())
    }

    @Test
    fun `debug サブコマンドの権限チェックを呼び出す`() {
        val messages = mutableListOf<String>()
        val result = newCommand().onCommand(
            deniedSender(messages),
            FakeCommand(),
            "sr",
            arrayOf("debug", "server.srr", "10"),
        )

        assertTrue(result)
        assertTrue(messages.any { it.contains("権限") })
    }

    @Test
    fun `export サブコマンドの権限チェックを呼び出す`() {
        val messages = mutableListOf<String>()
        val result = newCommand().onCommand(
            deniedSender(messages),
            FakeCommand(),
            "sr",
            arrayOf("export", "server.srr"),
        )

        assertTrue(result)
        assertTrue(messages.any { it.contains("権限") })
    }

    @Test
    fun `stats サブコマンドの権限チェックを呼び出す`() {
        val messages = mutableListOf<String>()
        val result = newCommand().onCommand(
            deniedSender(messages),
            FakeCommand(),
            "sr",
            arrayOf("stats", "server.srr"),
        )

        assertTrue(result)
        assertTrue(messages.any { it.contains("権限") })
    }

    @Test
    fun `search サブコマンドの権限チェックを呼び出す`() {
        val messages = mutableListOf<String>()
        val result = newCommand().onCommand(
            deniedSender(messages),
            FakeCommand(),
            "sr",
            arrayOf("search", "server.srr", "hello"),
        )

        assertTrue(result)
        assertTrue(messages.any { it.contains("権限") })
    }

    private fun newCommand(): ServerReplayCommand {
        val logger = PluginLogger(Logger.getLogger("serverreplay-command-test-${System.nanoTime()}"))
        return ServerReplayCommand(allocate(ConfigManager::class.java), ModuleManager(logger), null, logger, "test")
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T : Any> allocate(type: Class<T>): T {
        val field = Unsafe::class.java.getDeclaredField("theUnsafe")
        field.isAccessible = true
        return (field.get(null) as Unsafe).allocateInstance(type) as T
    }

    private class FakeCommand : Command("serverreplay") {
        override fun execute(sender: CommandSender, commandLabel: String, args: Array<out String>): Boolean = true
    }

    private fun recordingSender(messages: MutableList<String>): CommandSender {
        val handler = InvocationHandler { _, method, args ->
            when (method.name) {
                "sendMessage" -> {
                    val value = args?.firstOrNull()
                    if (value is String) {
                        messages += value
                    }
                    if (value is Array<*>) {
                        messages += value.filterIsInstance<String>()
                    }
                    null
                }

                "hasPermission" -> true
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

    private fun deniedSender(messages: MutableList<String>): CommandSender {
        val handler = InvocationHandler { _, method, args ->
            when (method.name) {
                "sendMessage" -> {
                    val value = args?.firstOrNull()
                    if (value is String) messages += value
                    if (value is Array<*>) messages += value.filterIsInstance<String>()
                    null
                }

                "hasPermission" -> false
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
}
