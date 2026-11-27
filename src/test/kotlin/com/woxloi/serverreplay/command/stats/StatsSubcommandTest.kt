package com.woxloi.serverreplay.command.stats

import com.woxloi.serverreplay.command.CommandEnvironment
import com.woxloi.serverreplay.command.Permissions
import com.woxloi.serverreplay.analytics.AnalyticsLimits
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

/** `/sr stats` の権限、引数検証、解析結果表示を確認する。 */
class StatsSubcommandTest {

    @Test
    fun `status 権限がなければファイルを読み込まない`() {
        val source = FakeSource(AnalyticsSessionResult.Success(session()))
        val messages = mutableListOf<String>()

        StatsSubcommand(source).execute(
            sender(messages, emptySet()),
            "sr",
            arrayOf("server.srr"),
            environment(),
        )

        assertEquals(listOf(Messages.noPermission()), messages)
        assertEquals(0, source.calls)
    }

    @Test
    fun `ファイル名から参加者ブロックヒートマップを表示する`() {
        val source = FakeSource(AnalyticsSessionResult.Success(session()))
        val messages = mutableListOf<String>()

        StatsSubcommand(source).execute(
            sender(messages, setOf(Permissions.STATUS)),
            "sr",
            arrayOf("server.srr"),
            environment(),
        )

        assertEquals("server.srr", source.lastFileName)
        assertTrue(messages.any { it.contains("解析結果 [server.srr] / セル 16 / 全イベント 5 件 / 認識 5 件") })
        assertTrue(messages.any { it.contains("参加者: 表示 2 件") })
        assertTrue(messages.any { it.contains("Alice: 合計 4 / 参加 1 / 退出 1 / チャット 1 / 破壊 1 / 設置 0 / コンテナ 0") })
        assertTrue(messages.any { it.contains("Bob: 合計 1 / 参加 0 / 退出 0 / チャット 0 / 破壊 0 / 設置 1 / コンテナ 0") })
        assertTrue(messages.any { it.contains("STONE: 破壊 1 / 設置 0") })
        assertTrue(messages.any { it.contains("world (0, 4, 0): 破壊 1 / 設置 0") })
        assertTrue(messages.any { it.contains("world (-1, 4, -1): 破壊 0 / 設置 1") })
        assertTrue(messages.any { it.contains("不正なフィールド: 0 件") })
        assertTrue(messages.any { it.contains("コンバット記録: なし") })
    }

    @Test
    fun `セルサイズを指定してヒートマップを集計する`() {
        val source = FakeSource(AnalyticsSessionResult.Success(session()))
        val messages = mutableListOf<String>()

        StatsSubcommand(source).execute(
            sender(messages, setOf(Permissions.STATUS)),
            "sr",
            arrayOf("server.srr", "8"),
            environment(),
        )

        assertTrue(messages.any { it.contains("セル 8") })
        assertTrue(messages.any { it.contains("world (1, 8, 1): 破壊 1 / 設置 0") })
    }

    @Test
    fun `表示件数は上限までの項目と追加件数を返す`() {
        val events = (0..AnalyticsLimits.MAX_PARTICIPANTS).map { index ->
            RecordingEvent(
                index.toLong(),
                index.toLong(),
                EventRecorder.TYPE_PLAYER_JOIN,
                "world",
                mapOf(EventRecorder.FIELD_PLAYER to "p%03d".format(index)),
            )
        }
        val source = FakeSource(
            AnalyticsSessionResult.Success(
                ReplaySession(ReplayTimeline("session", 0L, events)),
            ),
        )
        val messages = mutableListOf<String>()

        StatsSubcommand(source).execute(
            sender(messages, setOf(Permissions.STATUS)),
            "sr",
            arrayOf("server.srr"),
            environment(),
        )

        assertTrue(messages.any { it.contains("参加者: 表示 5 件 / 追加 1 件") })
        assertEquals(5, messages.count { it.contains(": 合計 1 / 参加 1") })
    }

    @Test
    fun `不正な引数はファイルを読み込まずに拒否する`() {
        listOf(
            emptyArray<String>(),
            arrayOf("server.srr", "8", "extra"),
            arrayOf("server.srr", "abc"),
            arrayOf("server.srr", "0"),
            arrayOf("server.srr", "-1"),
            arrayOf("server.srr", "257"),
        ).forEach { args ->
            val source = FakeSource(AnalyticsSessionResult.Success(session()))
            val messages = mutableListOf<String>()

            StatsSubcommand(source).execute(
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
        StatsSubcommand(FakeSource(AnalyticsSessionResult.PathRejected)).execute(
            sender(pathMessages, setOf(Permissions.STATUS)),
            "sr",
            arrayOf("../bad.srr"),
            environment(),
        )
        assertTrue(pathMessages.any { it.contains("ファイルを指定できません") })

        val readMessages = mutableListOf<String>()
        StatsSubcommand(FakeSource(AnalyticsSessionResult.ReadFailed)).execute(
            sender(readMessages, setOf(Permissions.STATUS)),
            "sr",
            arrayOf("broken.srr"),
            environment(),
        )
        assertTrue(readMessages.any { it.contains("読み込めませんでした") })
    }

    @Test
    fun `読み込み境界が無効なら利用不可を返す`() {
        val messages = mutableListOf<String>()

        StatsSubcommand(null).execute(
            sender(messages, setOf(Permissions.STATUS)),
            "sr",
            arrayOf("server.srr"),
            environment(),
        )

        assertEquals(listOf(Messages.statsUnavailable()), messages)
    }

    private fun session(): ReplaySession = ReplaySession(
        ReplayTimeline(
            "session",
            0L,
            listOf(
                playerEvent(0L, EventRecorder.TYPE_PLAYER_JOIN, "Alice"),
                chatEvent(1L, "Alice", "hello"),
                blockEvent(2L, EventRecorder.TYPE_BLOCK_BREAK, "Alice", "STONE", 15, 64, 15),
                blockEvent(3L, EventRecorder.TYPE_BLOCK_PLACE, "Bob", "DIRT", -16, 64, -1),
                playerEvent(4L, EventRecorder.TYPE_PLAYER_QUIT, "Alice"),
            ),
        ),
    )

    private fun playerEvent(sequence: Long, type: String, player: String): RecordingEvent =
        RecordingEvent(
            sequence,
            sequence,
            type,
            "world",
            mapOf(EventRecorder.FIELD_PLAYER to player),
        )

    private fun chatEvent(sequence: Long, player: String, message: String): RecordingEvent =
        RecordingEvent(
            sequence,
            sequence,
            EventRecorder.TYPE_PLAYER_CHAT,
            "world",
            mapOf(
                EventRecorder.FIELD_PLAYER to player,
                EventRecorder.FIELD_MESSAGE to message,
            ),
        )

    private fun blockEvent(
        sequence: Long,
        type: String,
        player: String,
        blockType: String,
        x: Int,
        y: Int,
        z: Int,
    ): RecordingEvent = RecordingEvent(
        sequence,
        sequence,
        type,
        "world",
        mapOf(
            EventRecorder.FIELD_PLAYER to player,
            EventRecorder.FIELD_BLOCK_TYPE to blockType,
            EventRecorder.FIELD_X to x.toString(),
            EventRecorder.FIELD_Y to y.toString(),
            EventRecorder.FIELD_Z to z.toString(),
        ),
    )

    private fun environment(): CommandEnvironment {
        val logger = PluginLogger(Logger.getLogger("serverreplay-stats-command-test-${System.nanoTime()}"))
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
