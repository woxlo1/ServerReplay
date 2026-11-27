package com.woxloi.serverreplay.command.search

import com.woxloi.serverreplay.command.CommandEnvironment
import com.woxloi.serverreplay.command.Permissions
import com.woxloi.serverreplay.command.stats.AnalyticsSessionResult
import com.woxloi.serverreplay.command.stats.AnalyticsSessionSource
import com.woxloi.serverreplay.core.config.ConfigManager
import com.woxloi.serverreplay.core.message.Messages
import com.woxloi.serverreplay.core.module.ModuleManager
import com.woxloi.serverreplay.core.module.PluginLogger
import com.woxloi.serverreplay.recording.session.EventRecorder
import com.woxloi.serverreplay.recording.session.RecordingEvent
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

/** `/sr search` の権限、引数検証、検索結果表示を確認する。 */
class SearchSubcommandTest {

    @Test
    fun `status 権限がなければファイルを読み込まない`() {
        val source = FakeSource(AnalyticsSessionResult.Success(session()))
        val messages = mutableListOf<String>()

        SearchSubcommand(source).execute(
            sender(messages, emptySet()),
            "sr",
            arrayOf("server.srr", "hello"),
            environment(),
        )

        assertEquals(listOf(Messages.noPermission()), messages)
        assertEquals(0, source.calls)
    }

    @Test
    fun `文字列に一致したイベントを時刻順で表示する`() {
        val source = FakeSource(AnalyticsSessionResult.Success(session()))
        val messages = mutableListOf<String>()

        SearchSubcommand(source).execute(
            sender(messages, setOf(Permissions.STATUS)),
            "sr",
            arrayOf("server.srr", "hello"),
            environment(),
        )

        assertEquals("server.srr", source.lastFileName)
        assertTrue(messages.any { it.contains("検索結果 [server.srr] / 文字列 hello / 走査 4 件 / 一致 2 件 / 上限超過 なし") })
        assertTrue(messages.any { it.contains("1ms / #1 / PLAYER_CHAT / world / Bob") })
        assertTrue(messages.any { it.contains("2ms / #2 / PLAYER_CHAT / world / Alice") })
        assertTrue(messages.none { it.contains("Secret filesystem detail") })
    }

    @Test
    fun `結果数を指定すると上限超過を表示する`() {
        val source = FakeSource(AnalyticsSessionResult.Success(session()))
        val messages = mutableListOf<String>()

        SearchSubcommand(source).execute(
            sender(messages, setOf(Permissions.STATUS)),
            "sr",
            arrayOf("server.srr", "hello", "1"),
            environment(),
        )

        assertTrue(messages.any { it.contains("一致 1 件 / 上限超過 あり") })
        assertEquals(1, messages.count { it.contains("ms / #") })
    }

    @Test
    fun `一致がなければ日本語で通知する`() {
        val source = FakeSource(AnalyticsSessionResult.Success(session()))
        val messages = mutableListOf<String>()

        SearchSubcommand(source).execute(
            sender(messages, setOf(Permissions.STATUS)),
            "sr",
            arrayOf("server.srr", "missing"),
            environment(),
        )

        assertTrue(messages.any { it.contains("検索結果 [server.srr]") })
        assertTrue(messages.any { it.contains("一致したイベント: なし") })
    }

    @Test
    fun `表示行は最大5件で残りは省略件数を返す`() {
        val events = (0 until 10).map { index ->
            RecordingEvent(
                index.toLong(),
                index.toLong() * MILLIS,
                EventRecorder.TYPE_PLAYER_CHAT,
                "world",
                mapOf(
                    EventRecorder.FIELD_PLAYER to "Alice",
                    EventRecorder.FIELD_MESSAGE to "hello $index",
                ),
            )
        }
        val source = FakeSource(
            AnalyticsSessionResult.Success(
                ReplaySession(ReplayTimeline("session", 0L, events)),
            ),
        )
        val messages = mutableListOf<String>()

        SearchSubcommand(source).execute(
            sender(messages, setOf(Permissions.STATUS)),
            "sr",
            arrayOf("server.srr", "hello"),
            environment(),
        )

        assertEquals(5, messages.count { it.contains("ms / #") })
        assertTrue(messages.any { it.contains("表示を省略した一致: 5 件") })
    }

    @Test
    fun `不正な引数はファイルを読み込まずに拒否する`() {
        listOf(
            emptyArray<String>(),
            arrayOf("server.srr"),
            arrayOf("server.srr", "hello", "1", "extra"),
            arrayOf("server.srr", " "),
            arrayOf("server.srr", "bad\u0001text"),
            arrayOf("server.srr", "bad\u00A7text"),
            arrayOf("server.srr", "hello", "abc"),
            arrayOf("server.srr", "hello", "0"),
            arrayOf("server.srr", "hello", "129"),
        ).forEach { args ->
            val source = FakeSource(AnalyticsSessionResult.Success(session()))
            val messages = mutableListOf<String>()

            SearchSubcommand(source).execute(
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
        SearchSubcommand(FakeSource(AnalyticsSessionResult.PathRejected)).execute(
            sender(pathMessages, setOf(Permissions.STATUS)),
            "sr",
            arrayOf("../bad.srr", "hello"),
            environment(),
        )
        assertTrue(pathMessages.any { it.contains("ファイルを指定できません") })

        val readMessages = mutableListOf<String>()
        SearchSubcommand(FakeSource(AnalyticsSessionResult.ReadFailed)).execute(
            sender(readMessages, setOf(Permissions.STATUS)),
            "sr",
            arrayOf("broken.srr", "hello"),
            environment(),
        )
        assertTrue(readMessages.any { it.contains("読み込めませんでした") })
    }

    @Test
    fun `読み込み境界が無効なら利用不可を返す`() {
        val messages = mutableListOf<String>()

        SearchSubcommand(null).execute(
            sender(messages, setOf(Permissions.STATUS)),
            "sr",
            arrayOf("server.srr", "hello"),
            environment(),
        )

        assertEquals(listOf(Messages.searchUnavailable()), messages)
    }

    private fun session(): ReplaySession = ReplaySession(
        ReplayTimeline(
            "session",
            0L,
            listOf(
                RecordingEvent(
                    0L,
                    0L,
                    EventRecorder.TYPE_PLAYER_JOIN,
                    "world",
                    mapOf(EventRecorder.FIELD_PLAYER to "Alice"),
                ),
                chat(1L, "Bob", "Hello World", 1L * MILLIS),
                chat(2L, "Alice", "hello again", 2L * MILLIS),
                RecordingEvent(
                    3L,
                    3L * MILLIS,
                    EventRecorder.TYPE_BLOCK_BREAK,
                    "world",
                    mapOf(
                        EventRecorder.FIELD_PLAYER to "Alice",
                        EventRecorder.FIELD_BLOCK_TYPE to "STONE",
                        EventRecorder.FIELD_X to "0",
                        EventRecorder.FIELD_Y to "64",
                        EventRecorder.FIELD_Z to "0",
                    ),
                ),
            ),
        ),
    )

    private fun chat(sequence: Long, player: String, message: String, timestamp: Long): RecordingEvent =
        RecordingEvent(
            sequence,
            timestamp,
            EventRecorder.TYPE_PLAYER_CHAT,
            "world",
            mapOf(
                EventRecorder.FIELD_PLAYER to player,
                EventRecorder.FIELD_MESSAGE to message,
            ),
        )

    private fun environment(): CommandEnvironment {
        val logger = PluginLogger(Logger.getLogger("serverreplay-search-command-test-${System.nanoTime()}"))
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
        const val MILLIS = 1_000_000L
    }

    private class FakeSource(private val result: AnalyticsSessionResult) : AnalyticsSessionSource {
        var calls = 0
        var lastFileName: String? = null

        override fun load(fileName: String): AnalyticsSessionResult {
            calls++
            lastFileName = fileName
            return result
        }
    }
}
