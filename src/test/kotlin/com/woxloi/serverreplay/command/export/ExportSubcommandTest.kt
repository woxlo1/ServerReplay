package com.woxloi.serverreplay.command.export

import com.woxloi.serverreplay.command.CommandEnvironment
import com.woxloi.serverreplay.command.Permissions
import com.woxloi.serverreplay.camera.export.ReplayCinematicScript
import com.woxloi.serverreplay.camera.export.ReplayExportResult
import com.woxloi.serverreplay.camera.plan.ReplayCameraPlanner
import com.woxloi.serverreplay.core.config.ConfigManager
import com.woxloi.serverreplay.core.message.Messages
import com.woxloi.serverreplay.core.module.ModuleManager
import com.woxloi.serverreplay.core.module.PluginLogger
import com.woxloi.serverreplay.recording.session.RecordingEvent
import com.woxloi.serverreplay.recording.session.RecordingSnapshot
import com.woxloi.serverreplay.recording.snapshot.PlayerSnapshot
import com.woxloi.serverreplay.recording.snapshot.SnapshotRecorder
import com.woxloi.serverreplay.replay.file.ReplaySession
import com.woxloi.serverreplay.replay.file.ReplayTimeline
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy
import java.nio.file.Paths
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.bukkit.command.CommandSender
import sun.misc.Unsafe

/** `/sr export` の権限、引数検証、経路生成と書き出し結果表示を確認する。 */
class ExportSubcommandTest {

    @Test
    fun `status 権限がなければセッションを読み込まない`() {
        val source = FakeSource(CameraSessionResult.Success(session()))
        val target = FakeTarget(exportSuccess())
        val messages = mutableListOf<String>()

        ExportSubcommand(source, target).execute(
            sender(messages, emptySet()),
            "sr",
            arrayOf("server.srr"),
            environment(),
        )

        assertEquals(listOf(Messages.noPermission()), messages)
        assertEquals(0, source.calls)
        assertEquals(0, target.calls)
    }

    @Test
    fun `ファイル名からカメラ経路を生成してエクスポートする`() {
        val source = FakeSource(
            CameraSessionResult.Success(session(0L, SAMPLE_NANOS, 2 * SAMPLE_NANOS)),
        )
        val target = FakeTarget(exportSuccess())
        val messages = mutableListOf<String>()

        ExportSubcommand(source, target).execute(
            sender(messages, setOf(Permissions.STATUS)),
            "sr",
            arrayOf("server.srr"),
            environment(),
        )

        assertEquals("server.srr", source.lastFileName)
        assertEquals("server.camera.txt", target.lastFileName)
        assertEquals("server", target.lastScript?.sessionId)
        assertEquals(3, target.lastScript?.path?.frames?.size)
        assertEquals(3, target.lastScript?.markers?.size)
        assertTrue(messages.any { it.contains("server.srr -> server.camera.txt") })
        assertTrue(messages.any { it.contains("フレーム 3 件 / マーカー 3 件") })
    }

    @Test
    fun `追跡対象と間隔を指定して経路を絞る`() {
        val source = FakeSource(
            CameraSessionResult.Success(session(0L, SAMPLE_NANOS / 2, SAMPLE_NANOS)),
        )
        val target = FakeTarget(exportSuccess())
        val messages = mutableListOf<String>()

        ExportSubcommand(source, target).execute(
            sender(messages, setOf(Permissions.STATUS)),
            "sr",
            arrayOf("server.srr", "Bob", "500"),
            environment(),
        )

        assertEquals(3, target.lastScript?.path?.frames?.size)
        assertTrue(target.lastScript!!.path.frames.all { it.targetName == "Bob" })
        assertTrue(messages.any { it.contains("フレーム 3 件") })
    }

    @Test
    fun `不正な引数はファイルを読み込まずに拒否する`() {
        listOf(
            emptyArray<String>(),
            arrayOf("server.srr", "Bob", "500", "extra"),
            arrayOf("server.srr", " "),
            arrayOf("server.srr", "Bob", "abc"),
            arrayOf("server.srr", "Bob", "0"),
            arrayOf("server.srr", "Bob", "-1"),
        ).forEach { args ->
            val source = FakeSource(CameraSessionResult.Success(session()))
            val target = FakeTarget(exportSuccess())
            val messages = mutableListOf<String>()

            ExportSubcommand(source, target).execute(
                sender(messages, setOf(Permissions.STATUS)),
                "sr",
                args,
                environment(),
            )

            assertEquals(0, source.calls, "引数: ${args.joinToString()}")
            assertEquals(0, target.calls, "引数: ${args.joinToString()}")
            assertTrue(messages.isNotEmpty(), "引数: ${args.joinToString()}")
        }
    }

    @Test
    fun `ファイルの失敗種別ごとに日本語メッセージを返す`() {
        val pathMessages = mutableListOf<String>()
        val pathTarget = FakeTarget(exportSuccess())
        ExportSubcommand(FakeSource(CameraSessionResult.PathRejected), pathTarget).execute(
            sender(pathMessages, setOf(Permissions.STATUS)),
            "sr",
            arrayOf("../bad.srr"),
            environment(),
        )
        assertTrue(pathMessages.any { it.contains("ファイルを指定できません") })
        assertEquals(0, pathTarget.calls)

        val readMessages = mutableListOf<String>()
        ExportSubcommand(FakeSource(CameraSessionResult.ReadFailed), FakeTarget(exportSuccess())).execute(
            sender(readMessages, setOf(Permissions.STATUS)),
            "sr",
            arrayOf("broken.srr"),
            environment(),
        )
        assertTrue(readMessages.any { it.contains("読み込めませんでした") })
    }

    @Test
    fun `読み込み境界または書き込み先が無効なら利用不可を返す`() {
        val noSource = mutableListOf<String>()
        ExportSubcommand(null, FakeTarget(exportSuccess())).execute(
            sender(noSource, setOf(Permissions.STATUS)),
            "sr",
            arrayOf("server.srr"),
            environment(),
        )
        assertEquals(listOf(Messages.exportUnavailable()), noSource)

        val noTarget = mutableListOf<String>()
        ExportSubcommand(FakeSource(CameraSessionResult.Success(session())), null).execute(
            sender(noTarget, setOf(Permissions.STATUS)),
            "sr",
            arrayOf("server.srr"),
            environment(),
        )
        assertEquals(listOf(Messages.exportUnavailable()), noTarget)
    }

    @Test
    fun `カメラ経路を作れなければエクスポートしない`() {
        val target = FakeTarget(exportSuccess())
        val messages = mutableListOf<String>()
        val session = ReplaySession(
            ReplayTimeline("session", 0L, listOf(RecordingEvent(0L, 0L, "PLAYER_JOIN", "world"))),
        )

        ExportSubcommand(FakeSource(CameraSessionResult.Success(session)), target).execute(
            sender(messages, setOf(Permissions.STATUS)),
            "sr",
            arrayOf("server.srr"),
            environment(),
        )

        assertEquals(listOf(Messages.exportFailed()), messages)
        assertEquals(0, target.calls)
    }

    @Test
    fun `書き込み失敗は例外本文を返さず失敗メッセージを返す`() {
        val messages = mutableListOf<String>()
        val reason = "Secret filesystem detail"

        ExportSubcommand(
            FakeSource(CameraSessionResult.Success(session())),
            FakeTarget(ReplayExportResult.Failure(reason)),
        ).execute(
            sender(messages, setOf(Permissions.STATUS)),
            "sr",
            arrayOf("server.srr"),
            environment(),
        )

        assertEquals(listOf(Messages.exportFailed()), messages)
    }

    private fun exportSuccess(): ReplayExportResult =
        ReplayExportResult.Success(Paths.get("records", "server.camera.txt"))

    private fun session(vararg timestamps: Long): ReplaySession {
        val times = if (timestamps.isEmpty()) longArrayOf(0L) else timestamps
        return ReplaySession(
            ReplayTimeline(
                "session",
                0L,
                times.mapIndexed { index, timestamp ->
                    val snapshot = RecordingSnapshot(
                        timestamp,
                        "world",
                        timestamp / MILLIS,
                        false,
                        false,
                        listOf(
                            PlayerSnapshot("uuid-alice", "Alice", index.toDouble(), 64.0, 0.0, 0f, 0f),
                            PlayerSnapshot("uuid-bob", "Bob", -index.toDouble(), 64.0, 1.0, 0f, 0f),
                        ),
                    )
                    RecordingEvent(
                        index.toLong(),
                        timestamp,
                        SnapshotRecorder.TYPE_SNAPSHOT,
                        "world",
                        snapshot.toFields(),
                    )
                },
            ),
        )
    }

    private fun environment(): CommandEnvironment {
        val logger = PluginLogger(Logger.getLogger("serverreplay-export-command-test-${System.nanoTime()}"))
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
        const val SAMPLE_NANOS = ReplayCameraPlanner.DEFAULT_INTERVAL_MILLIS * MILLIS
    }

    private class FakeSource(private val result: CameraSessionResult) : CameraSessionSource {
        var calls = 0
        var lastFileName: String? = null

        override fun load(fileName: String): CameraSessionResult {
            calls++
            lastFileName = fileName
            return result
        }
    }

    private class FakeTarget(private val result: ReplayExportResult) : CinematicExportTarget {
        var calls = 0
        var lastFileName: String? = null
        var lastScript: ReplayCinematicScript? = null

        override fun export(script: ReplayCinematicScript, fileName: String): ReplayExportResult {
            calls++
            lastFileName = fileName
            lastScript = script
            return result
        }
    }
}
