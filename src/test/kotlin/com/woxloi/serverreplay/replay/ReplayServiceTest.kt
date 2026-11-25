package com.woxloi.serverreplay.replay

import com.woxloi.serverreplay.core.PluginLogger
import com.woxloi.serverreplay.core.ServerReplayConfig
import com.woxloi.serverreplay.recording.RecordingEvent
import com.woxloi.serverreplay.recording.format.RecordingFileWriter
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** ReplayService の読み込み、状態遷移、タスクキャンセルを確認する。 */
class ReplayServiceTest {

    @TempDir
    lateinit var tempDir: File

    @Test
    fun `再生が無効なら何もスケジュールせず拒否する`() {
        val scheduler = FakeScheduler()
        val service = newService(scheduler, config(enabled = false))

        val result = service.start("server.srr")

        assertTrue(result is ReplayActionResult.Failure)
        assertTrue(result.message.contains("無効"))
        assertTrue(service.statusMessage().contains("無効"))
        assertEquals(0, scheduler.asyncTasks.size)
        assertEquals(0, scheduler.mainTasks.size)
        assertEquals(0, scheduler.repeatingTasks.size)
    }

    @Test
    fun `モジュール初期化で有効設定なら未再生状態として報告する`() {
        val config = config(enabled = true)
        val service = newService(FakeScheduler(), config)

        ReplayModule(service, { config }, testLogger()).initialize()

        assertTrue(service.statusMessage().contains("未再生"))
    }

    @Test
    fun `モジュール初期化で無効設定なら無効状態を保つ`() {
        val config = config(enabled = false)
        val service = newService(FakeScheduler(), config)

        ReplayModule(service, { config }, testLogger()).initialize()

        assertTrue(service.statusMessage().contains("無効"))
    }

    @Test
    fun `非同期読み込みの完了をメインスレッドへ反映して再生する`() {
        var now = 100L
        val scheduler = FakeScheduler()
        val frames = mutableListOf<ReplayFrame>()
        writeReplay("server.srr")
        val service = newService(scheduler, config(), clock = { now }, sink = { frame, _ -> frames += frame })

        val start = service.start("server.srr")
        assertTrue(start is ReplayActionResult.Success)
        scheduler.runPendingAsync()
        scheduler.runPendingMain()

        assertTrue(service.statusMessage().contains("再生中"))
        assertEquals(1, scheduler.activeRepeatingCount())
        now = 120L
        scheduler.runRepeatingOnce()
        assertEquals(listOf(0L), frames.flatMap { it.events.map { event -> event.sequence } })
    }

    @Test
    fun `一時停止は更新タスクを止め再開で新しいタスクを張る`() {
        var now = 100L
        val scheduler = FakeScheduler()
        val frames = mutableListOf<ReplayFrame>()
        writeReplay("server.srr")
        val service = newService(scheduler, config(), clock = { now }, sink = { frame, _ -> frames += frame })

        service.start("server.srr")
        scheduler.runPendingAsync()
        scheduler.runPendingMain()

        now = 120L
        scheduler.runRepeatingOnce()
        val paused = service.pause()

        assertTrue(paused is ReplayActionResult.Success)
        assertEquals(0, scheduler.activeRepeatingCount())
        assertTrue(service.statusMessage().contains("一時停止"))

        now = 200L
        scheduler.runRepeatingOnce()
        assertEquals(1, frames.size)

        val resumed = service.resume()
        assertTrue(resumed is ReplayActionResult.Success)
        assertEquals(1, scheduler.activeRepeatingCount())
        now = 210L
        scheduler.runRepeatingOnce()
        assertEquals(2, frames.size)
    }

    @Test
    fun `停止は読み込みと更新のタスクをキャンセルして状態を消す`() {
        val scheduler = FakeScheduler()
        val frames = mutableListOf<ReplayFrame>()
        writeReplay("server.srr")
        val service = newService(scheduler, config(), sink = { frame, _ -> frames += frame })

        service.start("server.srr")
        val stopped = service.stop()

        assertTrue(stopped is ReplayActionResult.Success)
        assertTrue(service.statusMessage().contains("未再生"))
        scheduler.runPendingAsync()
        scheduler.runPendingMain()
        scheduler.runRepeatingOnce()
        assertTrue(frames.isEmpty())
        assertEquals(0, scheduler.activeRepeatingCount())

        service.start("server.srr")
        scheduler.runPendingAsync()
        scheduler.runPendingMain()
        service.stop()
        assertEquals(0, scheduler.activeRepeatingCount())
    }

    @Test
    fun `シークは不正値を拒否し正値では再生を続ける`() {
        var now = 100L
        val scheduler = FakeScheduler()
        writeReplay("server.srr")
        val service = newService(scheduler, config(), clock = { now })

        service.start("server.srr")
        scheduler.runPendingAsync()
        scheduler.runPendingMain()

        val negative = service.seek(-1L)
        assertTrue(negative is ReplayActionResult.Failure)
        assertTrue(negative.message.contains("ミリ秒"))

        val overflow = service.seek(Long.MAX_VALUE)
        assertTrue(overflow is ReplayActionResult.Failure)
        assertTrue(overflow.message.contains("大きすぎ"))

        val seeked = service.seek(80L)
        assertTrue(seeked is ReplayActionResult.Success)
        assertTrue(seeked.message.contains("80ms"))
        assertEquals(1, scheduler.activeRepeatingCount())
    }

    @Test
    fun `不正なファイル名と上限超過は読み込み前に拒否する`() {
        val scheduler = FakeScheduler()
        writeReplay("server.srr")
        val invalid = newService(scheduler, config())
        val invalidResult = invalid.start("../server.srr")

        assertTrue(invalidResult is ReplayActionResult.Failure)
        assertTrue(invalidResult.message.contains("指定できません"))
        assertEquals(0, scheduler.asyncTasks.size)

        val oversized = newService(FakeScheduler(), config(maxFileSizeMib = 0))
        val oversizedResult = oversized.start("server.srr")

        assertTrue(oversizedResult is ReplayActionResult.Failure)
        assertTrue(oversizedResult.message.contains("大きすぎます"))
    }

    @Test
    fun `破損ファイルは失敗状態で停止する`() {
        val scheduler = FakeScheduler()
        writeReplay("server.srr")
        val file = File(records(), "server.srr")
        val bytes = file.readBytes()
        bytes[0] = 'X'.code.toByte()
        file.writeBytes(bytes)

        val service = newService(scheduler, config())
        service.start("server.srr")
        scheduler.runPendingAsync()
        scheduler.runPendingMain()

        assertTrue(service.statusMessage().contains("失敗"))
        assertEquals(0, scheduler.activeRepeatingCount())
    }

    @Test
    fun `設定再読み込みで再生を停止し未再生状態へ戻す`() {
        val scheduler = FakeScheduler()
        writeReplay("server.srr")
        val service = newService(scheduler, config())

        service.start("server.srr")
        scheduler.runPendingAsync()
        scheduler.runPendingMain()
        assertTrue(service.statusMessage().contains("再生中"))

        service.onConfigReloaded()

        assertTrue(service.statusMessage().contains("未再生"))
        assertEquals(0, scheduler.activeRepeatingCount())
    }

    private fun records(): File = File(tempDir, "records").apply { mkdirs() }

    private fun writeReplay(name: String) {
        val file = File(records(), name)
        RecordingFileWriter(file.outputStream(), "server", 100L).use { writer ->
            writer.write(RecordingEvent(0, 110L, "PLAYER_JOIN", "smoke", mapOf("player" to "Tester")))
            writer.write(RecordingEvent(1, 180L, "PLAYER_QUIT", "smoke", mapOf("player" to "Tester")))
        }
    }

    private fun testLogger(): PluginLogger =
        PluginLogger(Logger.getLogger("serverreplay-service-test-${System.nanoTime()}"))

    private fun newService(
        scheduler: FakeScheduler,
        config: ServerReplayConfig,
        clock: () -> Long = { 100L },
        sink: ReplayFrameSink = { _, _ -> },
    ): ReplayService = ReplayService(
        scheduler = scheduler,
        configProvider = { config },
        recordsDirectory = records(),
        clock = clock,
        logger = testLogger(),
        sink = sink,
    )

    private fun config(
        enabled: Boolean = true,
        intervalTicks: Int = 1,
        maxFileSizeMib: Int = 64,
        defaultFile: String? = null,
    ): ServerReplayConfig = ServerReplayConfig(
        debug = false,
        recordingEnabled = false,
        recordingBufferCapacity = 16,
        snapshotIntervalTicks = 20,
        storageEnabled = false,
        replayEnabled = enabled,
        replayTickIntervalTicks = intervalTicks,
        replayDefaultFile = defaultFile,
        replayMaxFileSizeMib = maxFileSizeMib,
        replayWorldEnabled = false,
    )

    private class FakeScheduler : ReplayScheduler {
        val asyncTasks = mutableListOf<FakeTask>()
        val mainTasks = mutableListOf<FakeTask>()
        val repeatingTasks = mutableListOf<FakeTask>()

        override fun runAsync(runnable: Runnable): ReplayTask = FakeTask(runnable).also { asyncTasks += it }

        override fun runOnMain(runnable: Runnable): ReplayTask = FakeTask(runnable).also { mainTasks += it }

        override fun runRepeatingOnMain(runnable: Runnable, intervalTicks: Long): ReplayTask =
            FakeTask(runnable).also { repeatingTasks += it }

        fun runPendingAsync() = drain(asyncTasks)

        fun runPendingMain() = drain(mainTasks)

        fun runRepeatingOnce() {
            repeatingTasks.filter { !it.cancelled }.forEach { it.run() }
        }

        fun activeRepeatingCount(): Int = repeatingTasks.count { !it.cancelled }

        private fun drain(tasks: MutableList<FakeTask>) {
            val pending = tasks.filter { !it.cancelled }
            tasks.clear()
            pending.forEach { it.run() }
        }
    }

    private class FakeTask(private val runnable: Runnable) : ReplayTask {
        var cancelled = false
            private set

        override fun cancel() {
            cancelled = true
        }

        fun run() {
            if (!cancelled) runnable.run()
        }
    }
}
