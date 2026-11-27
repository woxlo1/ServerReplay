package com.woxloi.serverreplay.command.replay

import com.woxloi.serverreplay.command.CommandEnvironment
import com.woxloi.serverreplay.command.Permissions
import com.woxloi.serverreplay.core.config.ConfigManager
import com.woxloi.serverreplay.core.message.Messages
import com.woxloi.serverreplay.core.module.ModuleManager
import com.woxloi.serverreplay.core.module.PluginLogger
import com.woxloi.serverreplay.replay.runtime.ReplayActionResult
import com.woxloi.serverreplay.replay.runtime.ReplayInitiator
import com.woxloi.serverreplay.replay.runtime.ReplayOperations
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy
import java.util.UUID
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import sun.misc.Unsafe

/** /sr replay の権限、引数、応答を確認する。 */
class ReplaySubcommandTest {

    @Test
    fun `引数がなければ使用方法を表示する`() {
        val messages = mutableListOf<String>()
        val ops = FakeOperations()
        subcommand(ops).execute(sender(messages, allPermissions()), "sr", emptyArray(), environment(ops))

        assertEquals(Messages.helpHeader(), messages.firstOrNull())
        assertEquals(listOf("status", "start", "pause", "stop", "seek").map { "/sr replay $it" }, messages.drop(1).dropLast(1))
        assertFalse(messages.any { it.contains("<status|") })
        assertEquals(Messages.helpFooter(), messages.lastOrNull())
    }

    @Test
    fun `使用方法は渡されたコマンドラベルを使う`() {
        val messages = mutableListOf<String>()
        val ops = FakeOperations()
        subcommand(ops).execute(sender(messages, allPermissions()), "sr-alias", emptyArray(), environment(ops))

        assertTrue(messages.contains("/sr-alias replay status"))
        assertTrue(messages.contains("/sr-alias replay pause"))
        assertFalse(messages.any { it.contains("/sr replay") })
    }

    @Test
    fun `status は status 権限だけで参照できる`() {
        val messages = mutableListOf<String>()
        val ops = FakeOperations(statusText = "現在の状態")
        subcommand(ops).execute(sender(messages, setOf(Permissions.STATUS)), "sr", arrayOf("status"), environment(ops))

        assertEquals(listOf("現在の状態"), messages)
        assertEquals(1, ops.statusCalls)

        val denied = mutableListOf<String>()
        val other = FakeOperations(statusText = "現在の状態")
        subcommand(other).execute(sender(denied, setOf(Permissions.REPLAY)), "sr", arrayOf("status"), environment(other))

        assertTrue(denied.firstOrNull()?.contains("権限") == true)
        assertEquals(0, other.statusCalls)
    }

    @Test
    fun `start は replay 権限を要求しファイル名を渡す`() {
        val ops = FakeOperations()
        val denied = mutableListOf<String>()
        subcommand(ops).execute(
            sender(denied, setOf(Permissions.STATUS)),
            "sr",
            arrayOf("start", "server.srr"),
            environment(ops),
        )

        assertTrue(denied.firstOrNull()?.contains("権限") == true)
        assertEquals(0, ops.startCalls)

        val messages = mutableListOf<String>()
        subcommand(ops).execute(
            sender(messages, setOf(Permissions.REPLAY)),
            "sr",
            arrayOf("start", "server.srr"),
            environment(ops),
        )

        assertEquals("server.srr", ops.startedFile)
        assertEquals(ReplayInitiator.CONSOLE, ops.lastInitiator)
        assertTrue(messages.firstOrNull()?.contains("開始") == true)
    }

    @Test
    fun `start はプレイヤーの UUID を service へ渡す`() {
        val messages = mutableListOf<String>()
        val ops = FakeOperations()
        val playerId = UUID.randomUUID()

        subcommand(ops).execute(
            playerSender(messages, setOf(Permissions.REPLAY), playerId),
            "sr",
            arrayOf("start", "server.srr"),
            environment(ops),
        )

        assertEquals("server.srr", ops.startedFile)
        assertEquals(ReplayInitiator(playerId), ops.lastInitiator)
        assertTrue(ops.lastInitiator?.isPlayer == true)
    }

    @Test
    fun `seek は不正なミリ秒を service へ渡さない`() {
        val messages = mutableListOf<String>()
        val ops = FakeOperations()
        subcommand(ops).execute(
            sender(messages, setOf(Permissions.REPLAY)),
            "sr",
            arrayOf("seek", "abc"),
            environment(ops),
        )

        assertTrue(messages.firstOrNull()?.contains("ミリ秒") == true)
        assertEquals(0, ops.seekCalls)

        subcommand(ops).execute(
            sender(messages, setOf(Permissions.REPLAY)),
            "sr",
            arrayOf("seek", "250"),
            environment(ops),
        )
        assertEquals(250L, ops.seekedMillis)
    }

    @Test
    fun `service が無効なら操作を拒否する`() {
        val messages = mutableListOf<String>()
        val ops = FakeOperations()
        subcommand(null).execute(
            sender(messages, allPermissions()),
            "sr",
            arrayOf("stop"),
            environment(ops),
        )

        assertTrue(messages.firstOrNull()?.contains("無効") == true)
        assertEquals(0, ops.stopCalls)
    }

    @Test
    fun `補完は操作名を接頭辞で絞る`() {
        assertEquals(listOf("start", "status"), subcommand(FakeOperations()).tabComplete(arrayOf("sta")))
        assertEquals(
            listOf("pause", "seek", "start", "status", "stop"),
            subcommand(FakeOperations()).tabComplete(arrayOf("")),
        )
    }

    private fun allPermissions(): Set<String> = setOf(Permissions.ADMIN, Permissions.STATUS, Permissions.REPLAY)

    private fun subcommand(ops: ReplayOperations?): ReplaySubcommand = ReplaySubcommand(ops)

    private fun environment(ops: ReplayOperations?): CommandEnvironment {
        val logger = PluginLogger(Logger.getLogger("serverreplay-replay-command-test-${System.nanoTime()}"))
        return CommandEnvironment("test", allocate(ConfigManager::class.java), ModuleManager(logger), ops)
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

    @Suppress("UNCHECKED_CAST")
    private fun playerSender(
        messages: MutableList<String>,
        permissions: Set<String>,
        playerId: UUID,
    ): Player {
        val handler = InvocationHandler { _, method, args ->
            when (method.name) {
                "sendMessage" -> {
                    val value = args?.firstOrNull()
                    if (value is String) messages += value
                    if (value is Array<*>) messages += value.filterIsInstance<String>()
                    null
                }

                "hasPermission" -> permissions.contains(args?.firstOrNull() as? String)
                "getUniqueId" -> playerId
                "getName" -> "tester"
                else -> if (method.returnType == Boolean::class.javaPrimitiveType) false else null
            }
        }
        return Proxy.newProxyInstance(
            Player::class.java.classLoader,
            arrayOf(Player::class.java),
            handler,
        ) as Player
    }

    private class FakeOperations(private val statusText: String = "状態") : ReplayOperations {
        var statusCalls = 0
        var startCalls = 0
        var startedFile: String? = null
        var lastInitiator: ReplayInitiator? = null
        var pauseCalls = 0
        var stopCalls = 0
        var seekCalls = 0
        var seekedMillis: Long = -1L
        var reloadCalls = 0

        override fun statusMessage(): String {
            statusCalls++
            return statusText
        }

        override fun start(requestedFile: String?): ReplayActionResult {
            startCalls++
            startedFile = requestedFile
            return ReplayActionResult.Success("リプレイを開始しました: ${requestedFile.orEmpty()}")
        }

        override fun start(requestedFile: String?, initiator: ReplayInitiator): ReplayActionResult {
            lastInitiator = initiator
            return start(requestedFile)
        }

        override fun pause(): ReplayActionResult {
            pauseCalls++
            return ReplayActionResult.Success("一時停止")
        }

        override fun stop(): ReplayActionResult {
            stopCalls++
            return ReplayActionResult.Success("停止")
        }

        override fun seek(millis: Long): ReplayActionResult {
            seekCalls++
            seekedMillis = millis
            return ReplayActionResult.Success("移動")
        }

        override fun onConfigReloaded() {
            reloadCalls++
        }
    }
}
