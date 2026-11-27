package com.woxloi.serverreplay.command.debug

import com.woxloi.serverreplay.command.CommandEnvironment
import com.woxloi.serverreplay.command.Permissions
import com.woxloi.serverreplay.core.config.ConfigManager
import com.woxloi.serverreplay.core.message.Messages
import com.woxloi.serverreplay.core.module.ModuleManager
import com.woxloi.serverreplay.core.module.PluginLogger
import com.woxloi.serverreplay.debugger.model.DebuggerLimits
import com.woxloi.serverreplay.recording.session.RecordingEvent
import com.woxloi.serverreplay.recording.session.RecordingSnapshot
import com.woxloi.serverreplay.recording.snapshot.SnapshotRecorder
import com.woxloi.serverreplay.replay.file.ReplaySession
import com.woxloi.serverreplay.replay.file.ReplayTimeline
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.bukkit.command.CommandSender
import sun.misc.Unsafe

/** `/sr debug` の権限、引数検証、検査結果表示を確認する。 */
class DebugSubcommandTest {

    @Test
    fun `status 権限がなければファイルを読み込まない`() {
        val source = FakeSource(DebugSessionResult.Success(session()))
        val messages = mutableListOf<String>()

        DebugSubcommand(source).execute(
            sender(messages, emptySet()),
            "sr",
            arrayOf("server.srr", "15"),
            environment(),
        )

        assertEquals(listOf(Messages.noPermission()), messages)
        assertEquals(0, source.calls)
    }

    @Test
    fun `ファイル名と時刻から現在イベントと投影状態を表示する`() {
        val source = FakeSource(DebugSessionResult.Success(session()))
        val messages = mutableListOf<String>()

        DebugSubcommand(source).execute(
            sender(messages, setOf(Permissions.STATUS)),
            "sr",
            arrayOf("server.srr", "15"),
            environment(),
        )

        assertEquals("server.srr", source.lastFileName)
        assertTrue(messages.any { it.contains("デバッグ検査 [server.srr] 15ms") })
        assertTrue(messages.any { it.contains("#1 PLAYER_JOIN / world") })
        assertTrue(messages.any { it.contains("参加者 1 人") })
        assertTrue(messages.any { it.contains("一致ブレークポイント: 0 件") })
    }

    @Test
    fun `条件を渡すと一致したブレークポイント件数を表示する`() {
        val source = FakeSource(DebugSessionResult.Success(session()))
        val messages = mutableListOf<String>()

        DebugSubcommand(source).execute(
            sender(messages, setOf(Permissions.STATUS)),
            "sr",
            arrayOf("server.srr", "35", "PLAYER_CHAT", "world", "3"),
            environment(),
        )

        assertTrue(messages.any { it.contains("#3 PLAYER_CHAT / world") })
        assertTrue(messages.any { it.contains("一致ブレークポイント: 1 件") })
    }

    @Test
    fun `不正な引数はファイルを読み込まずに拒否する`() {
        listOf(
            emptyArray<String>(),
            arrayOf("server.srr"),
            arrayOf("server.srr", "abc"),
            arrayOf("server.srr", "-1"),
            arrayOf("server.srr", "15", "PLAYER_JOIN", "world", "x"),
            arrayOf("server.srr", "15", "a", "b", "1", "extra"),
            arrayOf("server.srr", Long.MAX_VALUE.toString()),
        ).forEach { args ->
            val source = FakeSource(DebugSessionResult.Success(session()))
            val messages = mutableListOf<String>()

            DebugSubcommand(source).execute(
                sender(messages, setOf(Permissions.STATUS)),
                "sr",
                args,
                environment(),
            )

            assertEquals(0, source.calls, "引数: ${args.joinToString()}")
            assertTrue(messages.isNotEmpty(), "引数: ${args.joinToString()}")
        }
    }

    @Test
    fun `ファイルの失敗種別ごとに日本語メッセージを返す`() {
        val pathMessages = mutableListOf<String>()
        DebugSubcommand(FakeSource(DebugSessionResult.PathRejected)).execute(
            sender(pathMessages, setOf(Permissions.STATUS)),
            "sr",
            arrayOf("../bad.srr", "10"),
            environment(),
        )
        assertTrue(pathMessages.any { it.contains("ファイルを指定できません") })

        val readMessages = mutableListOf<String>()
        DebugSubcommand(FakeSource(DebugSessionResult.ReadFailed)).execute(
            sender(readMessages, setOf(Permissions.STATUS)),
            "sr",
            arrayOf("broken.srr", "10"),
            environment(),
        )
        assertTrue(readMessages.any { it.contains("読み込めませんでした") })
    }

    @Test
    fun `読み込み境界が無効なら利用不可を返す`() {
        val messages = mutableListOf<String>()

        DebugSubcommand(null).execute(
            sender(messages, setOf(Permissions.STATUS)),
            "sr",
            arrayOf("server.srr", "10"),
            environment(),
        )

        assertEquals(listOf(Messages.debugUnavailable()), messages)
    }

    @Test
    fun `トレース上限超過は条件エラーとして返す`() {
        val entries = (0..DebuggerLimits.MAX_TRACE_ENTRIES).map { index ->
            RecordingEvent(index.toLong(), index.toLong(), "PLAYER_JOIN", "world")
        }
        val timeline = ReplayTimeline("session", 0L, entries)
        val source = FakeSource(DebugSessionResult.Success(ReplaySession(timeline)))
        val messages = mutableListOf<String>()

        DebugSubcommand(source).execute(
            sender(messages, setOf(Permissions.STATUS)),
            "sr",
            arrayOf("server.srr", "10"),
            environment(),
        )

        assertTrue(messages.any { it.contains("デバッグの引数が不正です") })
    }

    private fun session(): ReplaySession {
        val snapshot = RecordingSnapshot(10L, "world", 100L, false, false, emptyList())
        return ReplaySession(
            ReplayTimeline(
                "session",
                0L,
                listOf(
                    RecordingEvent(0L, 10L, SnapshotRecorder.TYPE_SNAPSHOT, "world", snapshot.toFields()),
                    RecordingEvent(1L, 10L + 5L * MILLIS_TO_NANOS, "PLAYER_JOIN", "world", mapOf("player" to "Alice")),
                    RecordingEvent(2L, 10L + 25L * MILLIS_TO_NANOS, "PLAYER_QUIT", "world", mapOf("player" to "Alice")),
                    RecordingEvent(3L, 10L + 35L * MILLIS_TO_NANOS, "PLAYER_CHAT", "world", mapOf("message" to "hello")),
                ),
            ),
        )
    }

    private fun environment(): CommandEnvironment {
        val logger = PluginLogger(Logger.getLogger("serverreplay-debug-command-test-${System.nanoTime()}"))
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

    private companion object {
        const val MILLIS_TO_NANOS = 1_000_000L
    }

    private class FakeSource(private val result: DebugSessionResult) : DebugSessionSource {
        var calls = 0
        var lastFileName: String? = null

        override fun load(fileName: String): DebugSessionResult {
            calls++
            lastFileName = fileName
            return result
        }
    }
}
