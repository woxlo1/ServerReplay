package com.woxloi.serverreplay.replay.runtime

import com.woxloi.serverreplay.replay.model.ReplayBlockChange
import com.woxloi.serverreplay.replay.model.ReplayChatMessage
import com.woxloi.serverreplay.replay.model.ReplayContainerState
import com.woxloi.serverreplay.replay.model.ReplayEntityPose
import com.woxloi.serverreplay.replay.model.ReplayFrame
import com.woxloi.serverreplay.replay.model.ReplayPlayerPose
import com.woxloi.serverreplay.replay.model.ReplaySignState
import com.woxloi.serverreplay.replay.model.ReplayWorldId
import com.woxloi.serverreplay.replay.playback.NoOpReplayPlaybackTarget
import com.woxloi.serverreplay.replay.playback.ReplayPlaybackResult
import com.woxloi.serverreplay.replay.playback.ReplayPlaybackTarget
import com.woxloi.serverreplay.core.config.ServerReplayConfig
import com.woxloi.serverreplay.core.module.PluginLogger
import com.woxloi.serverreplay.recording.format.RecordingFileWriter
import com.woxloi.serverreplay.recording.session.EventRecorder
import com.woxloi.serverreplay.recording.session.RecordingEvent
import com.woxloi.serverreplay.recording.session.RecordingSnapshot
import com.woxloi.serverreplay.recording.snapshot.ContainerItemSnapshot
import com.woxloi.serverreplay.recording.snapshot.ContainerSnapshot
import com.woxloi.serverreplay.recording.snapshot.EntitySnapshot
import com.woxloi.serverreplay.recording.snapshot.PlayerSnapshot
import com.woxloi.serverreplay.recording.snapshot.SignSnapshot
import com.woxloi.serverreplay.recording.snapshot.SnapshotRecorder
import java.io.File
import java.util.UUID
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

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

    @Test
    fun `ワールド無効なら gateway を呼ばずに再生する`() {
        var now = 100L
        val scheduler = FakeScheduler()
        val gateway = FakeWorldGateway()
        writeReplay("server.srr")
        val service = newService(scheduler, config(), clock = { now }, gateway = gateway)

        startAndLoad(scheduler, service, ReplayInitiator(UUID.randomUUID()))

        assertTrue(service.statusMessage().contains("再生中"))
        assertTrue(gateway.calls.isEmpty())
    }

    @Test
    fun `読み込み成功後に専用ワールドを作成し参加者を移動する`() {
        var now = 100L
        val scheduler = FakeScheduler()
        val gateway = FakeWorldGateway()
        val notifier = RecordingNotifier()
        writeReplay("server.srr")
        val service = newService(
            scheduler,
            config(worldEnabled = true),
            clock = { now },
            gateway = gateway,
            notifier = notifier,
        )
        val playerId = UUID.randomUUID()

        assertTrue(startAndLoad(scheduler, service, ReplayInitiator(playerId)) is ReplayActionResult.Success)

        assertTrue(service.statusMessage().contains("再生中"))
        assertEquals(listOf("isAvailable", "create:replay_server_world", "enter:1"), gateway.calls)
        assertEquals(listOf(playerId), gateway.enteredParticipants)
        assertTrue(notifier.messages.any { it.contains("replay_server_world") })
    }

    @Test
    fun `Multiverse が利用できなければ開始を失敗閉じする`() {
        val scheduler = FakeScheduler()
        val gateway = FakeWorldGateway(available = false)
        val service = newService(scheduler, config(worldEnabled = true), gateway = gateway)

        val result = service.start("server.srr", ReplayInitiator(UUID.randomUUID()))

        assertTrue(result is ReplayActionResult.Failure)
        assertTrue(result.message.contains("利用できません"))
        assertEquals(0, scheduler.asyncTasks.size)
        assertEquals(listOf("isAvailable"), gateway.calls)
    }

    @Test
    fun `ワールド作成失敗時は再生を開始しない`() {
        val scheduler = FakeScheduler()
        val gateway = FakeWorldGateway(createResult = ReplayWorldResult.Failure("作成拒否"))
        val notifier = RecordingNotifier()
        writeReplay("server.srr")
        val service = newService(
            scheduler,
            config(worldEnabled = true),
            gateway = gateway,
            notifier = notifier,
        )

        startAndLoad(scheduler, service, ReplayInitiator(UUID.randomUUID()))

        assertTrue(service.statusMessage().contains("失敗"))
        assertEquals(0, scheduler.activeRepeatingCount())
        assertEquals(listOf("isAvailable", "create:replay_server_world"), gateway.calls)
        assertTrue(notifier.messages.any { it.contains("作成できませんでした") })
    }

    @Test
    fun `参加者の移動に失敗したらワールドを削除して再生を開始しない`() {
        val scheduler = FakeScheduler()
        val gateway = FakeWorldGateway(enterResult = ReplayWorldResult.Failure("移動拒否"))
        val notifier = RecordingNotifier()
        writeReplay("server.srr")
        val service = newService(
            scheduler,
            config(worldEnabled = true),
            gateway = gateway,
            notifier = notifier,
        )

        startAndLoad(scheduler, service, ReplayInitiator(UUID.randomUUID()))

        assertTrue(service.statusMessage().contains("失敗"))
        assertEquals(0, scheduler.activeRepeatingCount())
        assertEquals(listOf("isAvailable", "create:replay_server_world", "enter:1", "delete"), gateway.calls)
        assertTrue(notifier.messages.any { it.contains("移動できませんでした") })
    }

    @Test
    fun `停止時は参加者を元へ戻してワールドを削除する`() {
        val scheduler = FakeScheduler()
        val gateway = FakeWorldGateway()
        writeReplay("server.srr")
        val service = newService(scheduler, config(worldEnabled = true), gateway = gateway)
        startAndLoad(scheduler, service, ReplayInitiator(UUID.randomUUID()))

        val stopped = service.stop()

        assertTrue(stopped is ReplayActionResult.Success)
        assertEquals(listOf("exit", "delete"), gateway.calls.takeLast(2))
        assertEquals(0, scheduler.activeRepeatingCount())
        assertTrue(service.statusMessage().contains("未再生"))
    }

    @Test
    fun `削除失敗時は成功を返さず失敗状態にする`() {
        val scheduler = FakeScheduler()
        val gateway = FakeWorldGateway(deleteResult = ReplayWorldResult.Failure("削除拒否"))
        val notifier = RecordingNotifier()
        writeReplay("server.srr")
        val service = newService(
            scheduler,
            config(worldEnabled = true),
            gateway = gateway,
            notifier = notifier,
        )
        startAndLoad(scheduler, service, ReplayInitiator(UUID.randomUUID()))

        val stopped = service.stop()

        assertTrue(stopped is ReplayActionResult.Failure)
        assertTrue(stopped.message.contains("削除できませんでした"))
        assertTrue(service.statusMessage().contains("失敗"))
        assertTrue(notifier.messages.any { it.contains("削除できませんでした") })
    }

    @Test
    fun `設定再読み込みとプラグイン停止でもワールドを削除する`() {
        val reloadScheduler = FakeScheduler()
        val reloadGateway = FakeWorldGateway()
        writeReplay("server.srr")
        val reloadService = newService(reloadScheduler, config(worldEnabled = true), gateway = reloadGateway)
        startAndLoad(reloadScheduler, reloadService, ReplayInitiator(UUID.randomUUID()))

        reloadService.onConfigReloaded()

        assertEquals(listOf("exit", "delete"), reloadGateway.calls.takeLast(2))
        assertTrue(reloadService.statusMessage().contains("未再生"))

        val shutdownScheduler = FakeScheduler()
        val shutdownGateway = FakeWorldGateway()
        val shutdownService = newService(shutdownScheduler, config(worldEnabled = true), gateway = shutdownGateway)
        startAndLoad(shutdownScheduler, shutdownService, ReplayInitiator(UUID.randomUUID()))

        shutdownService.shutdown()

        assertEquals(listOf("exit", "delete"), shutdownGateway.calls.takeLast(2))
        assertTrue(shutdownService.statusMessage().contains("無効"))
    }

    @Test
    fun `再生の自然終了でワールドを削除する`() {
        var now = 100L
        val scheduler = FakeScheduler()
        val gateway = FakeWorldGateway()
        writeReplay("server.srr")
        val service = newService(
            scheduler,
            config(worldEnabled = true),
            clock = { now },
            gateway = gateway,
        )
        startAndLoad(scheduler, service, ReplayInitiator(UUID.randomUUID()))

        now = 200L
        scheduler.runRepeatingOnce()

        assertTrue(service.statusMessage().contains("終了"))
        assertEquals(listOf("exit", "delete"), gateway.calls.takeLast(2))
    }

    @Test
    fun `再生中の致命的エラーでワールドを削除する`() {
        var now = 100L
        val scheduler = FakeScheduler()
        val gateway = FakeWorldGateway()
        writeReplay("server.srr")
        val service = newService(
            scheduler,
            config(worldEnabled = true),
            clock = { now },
            gateway = gateway,
            sink = { _, _ -> throw IllegalStateException("描画失敗") },
        )
        startAndLoad(scheduler, service, ReplayInitiator(UUID.randomUUID()))

        now = 120L
        scheduler.runRepeatingOnce()

        assertTrue(service.statusMessage().contains("失敗"))
        assertEquals(listOf("exit", "delete"), gateway.calls.takeLast(2))
    }

    @Test
    fun `更新タスク開始失敗時は成功通知を出さずワールドを削除する`() {
        val scheduler = FakeScheduler().apply { failRepeating = true }
        val gateway = FakeWorldGateway()
        val notifier = RecordingNotifier()
        writeReplay("server.srr")
        val service = newService(
            scheduler,
            config(worldEnabled = true),
            gateway = gateway,
            notifier = notifier,
        )

        startAndLoad(scheduler, service, ReplayInitiator(UUID.randomUUID()))

        assertTrue(service.statusMessage().contains("失敗"))
        assertFalse(notifier.messages.any { it.contains("replay_server_world") })
        assertTrue(notifier.messages.any { it.contains("開始に失敗しました") })
        assertEquals(listOf("exit", "delete"), gateway.calls.takeLast(2))
    }

    @Test
    fun `専用ワールドが有効ならブロック変更を適用する`() {
        var now = 100L
        val scheduler = FakeScheduler()
        val target = FakePlaybackTarget()
        val frames = mutableListOf<ReplayFrame>()
        val gateway = FakeWorldGateway()
        writeReplayWithBlocks("server.srr")
        val service = newService(
            scheduler,
            config(worldEnabled = true),
            clock = { now },
            gateway = gateway,
            playbackTarget = target,
            sink = { frame, _ -> frames += frame },
        )

        startAndLoad(scheduler, service, ReplayInitiator(UUID.randomUUID()))
        now = 110L
        scheduler.runRepeatingOnce()

        assertEquals(listOf("apply:replay_server_world:1"), target.calls)
        assertEquals(1, frames.size)
        assertTrue(service.statusMessage().contains("再生中"))
    }

    @Test
    fun `記録されたチャットを専用ワールドの target へ渡す`() {
        var now = 100L
        val scheduler = FakeScheduler()
        val target = FakePlaybackTarget()
        writeReplayWithChat("server.srr")
        val service = newService(
            scheduler,
            config(worldEnabled = true),
            clock = { now },
            playbackTarget = target,
        )

        startAndLoad(scheduler, service, ReplayInitiator(UUID.randomUUID()))
        now = 110L
        scheduler.runRepeatingOnce()

        assertEquals(listOf("applyChat:replay_server_world:2"), target.chatCalls)
        assertTrue(service.statusMessage().contains("再生中"))
    }

    @Test
    fun `チャット target の適用失敗で停止しワールドを削除する`() {
        var now = 100L
        val scheduler = FakeScheduler()
        val gateway = FakeWorldGateway()
        val target = FakePlaybackTarget(
            applyChatResult = ReplayPlaybackResult.Failure("表示拒否"),
        )
        writeReplayWithChat("server.srr")
        val service = newService(
            scheduler,
            config(worldEnabled = true),
            clock = { now },
            gateway = gateway,
            playbackTarget = target,
        )

        startAndLoad(scheduler, service, ReplayInitiator(UUID.randomUUID()))
        now = 110L
        scheduler.runRepeatingOnce()

        assertTrue(service.statusMessage().contains("失敗"))
        assertEquals(listOf("exit", "delete"), gateway.calls.takeLast(2))
    }

    @Test
    fun `記録されたコンテナを専用ワールドの target へ渡す`() {
        var now = 100L
        val scheduler = FakeScheduler()
        val target = FakePlaybackTarget()
        writeReplayWithContainer("server.srr")
        val service = newService(
            scheduler,
            config(worldEnabled = true),
            clock = { now },
            playbackTarget = target,
        )

        startAndLoad(scheduler, service, ReplayInitiator(UUID.randomUUID()))
        now = 110L
        scheduler.runRepeatingOnce()

        assertEquals(listOf("applyContainers:replay_server_world:1"), target.containerCalls)
        assertTrue(service.statusMessage().contains("再生中"))
    }

    @Test
    fun `コンテナ target の適用失敗で停止しワールドを削除する`() {
        var now = 100L
        val scheduler = FakeScheduler()
        val gateway = FakeWorldGateway()
        val target = FakePlaybackTarget(
            applyContainersResult = ReplayPlaybackResult.Failure("書き込み拒否"),
        )
        writeReplayWithContainer("server.srr")
        val service = newService(
            scheduler,
            config(worldEnabled = true),
            clock = { now },
            gateway = gateway,
            playbackTarget = target,
        )

        startAndLoad(scheduler, service, ReplayInitiator(UUID.randomUUID()))
        now = 110L
        scheduler.runRepeatingOnce()

        assertTrue(service.statusMessage().contains("失敗"))
        assertEquals(listOf("exit", "delete"), gateway.calls.takeLast(2))
    }

    @Test
    fun `記録されたコンテナ変更を専用ワールドの target へ渡す`() {
        var now = 100L
        val scheduler = FakeScheduler()
        val target = FakePlaybackTarget()
        writeReplayWithContainerChange("server.srr")
        val service = newService(
            scheduler,
            config(worldEnabled = true),
            clock = { now },
            playbackTarget = target,
        )

        startAndLoad(scheduler, service, ReplayInitiator(UUID.randomUUID()))
        now = 110L
        scheduler.runRepeatingOnce()

        assertEquals(listOf("applyContainers:replay_server_world:0"), target.containerCalls)
        assertEquals(listOf("applyContainerChanges:replay_server_world:1"), target.containerChangeCalls)
        assertTrue(service.statusMessage().contains("再生中"))
    }

    @Test
    fun `コンテナ変更 target の適用失敗で停止しワールドを削除する`() {
        var now = 100L
        val scheduler = FakeScheduler()
        val gateway = FakeWorldGateway()
        val target = FakePlaybackTarget(
            applyContainerChangesResult = ReplayPlaybackResult.Failure("書き込み拒否"),
        )
        writeReplayWithContainerChange("server.srr")
        val service = newService(
            scheduler,
            config(worldEnabled = true),
            clock = { now },
            gateway = gateway,
            playbackTarget = target,
        )

        startAndLoad(scheduler, service, ReplayInitiator(UUID.randomUUID()))
        now = 110L
        scheduler.runRepeatingOnce()

        assertTrue(service.statusMessage().contains("失敗"))
        assertEquals(listOf("exit", "delete"), gateway.calls.takeLast(2))
    }

    @Test
    fun `記録された看板を専用ワールドの target へ渡す`() {
        var now = 100L
        val scheduler = FakeScheduler()
        val target = FakePlaybackTarget()
        writeReplayWithSign("server.srr")
        val service = newService(
            scheduler,
            config(worldEnabled = true),
            clock = { now },
            playbackTarget = target,
        )

        startAndLoad(scheduler, service, ReplayInitiator(UUID.randomUUID()))
        now = 110L
        scheduler.runRepeatingOnce()

        assertEquals(listOf("applySigns:replay_server_world:1"), target.signCalls)
        assertTrue(service.statusMessage().contains("再生中"))
    }

    @Test
    fun `看板 target の適用失敗で停止しワールドを削除する`() {
        var now = 100L
        val scheduler = FakeScheduler()
        val gateway = FakeWorldGateway()
        val target = FakePlaybackTarget(
            applySignsResult = ReplayPlaybackResult.Failure("書き込み拒否"),
        )
        writeReplayWithSign("server.srr")
        val service = newService(
            scheduler,
            config(worldEnabled = true),
            clock = { now },
            gateway = gateway,
            playbackTarget = target,
        )

        startAndLoad(scheduler, service, ReplayInitiator(UUID.randomUUID()))
        now = 110L
        scheduler.runRepeatingOnce()

        assertTrue(service.statusMessage().contains("失敗"))
        assertEquals(listOf("exit", "delete"), gateway.calls.takeLast(2))
    }

    @Test
    fun `参加者のスナップショット姿勢をプレイヤー target へ渡す`() {
        var now = 100L
        val scheduler = FakeScheduler()
        val target = FakePlaybackTarget()
        val participant = UUID.randomUUID()
        writeReplayWithPlayerPose("server.srr", participant)
        val service = newService(
            scheduler,
            config(worldEnabled = true),
            clock = { now },
            playbackTarget = target,
        )

        startAndLoad(scheduler, service, ReplayInitiator(participant))
        now = 110L
        scheduler.runRepeatingOnce()

        assertEquals(listOf("apply:replay_server_world:0"), target.calls)
        assertEquals(
            listOf("applyPlayers:replay_server_world:1"),
            target.playerCalls,
        )
        assertTrue(service.statusMessage().contains("再生中"))
    }

    @Test
    fun `プレイヤー target の適用失敗で停止しワールドを削除する`() {
        var now = 100L
        val scheduler = FakeScheduler()
        val gateway = FakeWorldGateway()
        val notifier = RecordingNotifier()
        val target = FakePlaybackTarget(
            applyPlayersResult = ReplayPlaybackResult.Failure("移動拒否"),
        )
        val participant = UUID.randomUUID()
        writeReplayWithPlayerPose("server.srr", participant)
        val service = newService(
            scheduler,
            config(worldEnabled = true),
            clock = { now },
            gateway = gateway,
            notifier = notifier,
            playbackTarget = target,
        )

        startAndLoad(scheduler, service, ReplayInitiator(participant))
        now = 110L
        scheduler.runRepeatingOnce()

        assertTrue(service.statusMessage().contains("失敗"))
        assertEquals(0, scheduler.activeRepeatingCount())
        assertEquals(listOf("exit", "delete"), gateway.calls.takeLast(2))
        assertTrue(notifier.messages.any { it.contains("リプレイの再生に失敗しました") })
    }

    @Test
    fun `スナップショットのエンティティ姿勢を entity target へ渡す`() {
        var now = 100L
        val scheduler = FakeScheduler()
        val target = FakePlaybackTarget()
        val entityUuid = UUID.randomUUID()
        writeReplayWithEntity("server.srr", entityUuid)
        val service = newService(
            scheduler,
            config(worldEnabled = true),
            clock = { now },
            playbackTarget = target,
        )

        startAndLoad(scheduler, service, ReplayInitiator(UUID.randomUUID()))
        now = 110L
        scheduler.runRepeatingOnce()

        assertEquals(listOf("apply:replay_server_world:0"), target.calls)
        assertEquals(
            listOf("applyPlayers:replay_server_world:0"),
            target.playerCalls,
        )
        assertEquals(
            listOf("applyEntities:replay_server_world:1"),
            target.entityCalls,
        )
        assertTrue(service.statusMessage().contains("再生中"))
    }

    @Test
    fun `エンティティ target の適用失敗で停止しワールドを削除する`() {
        var now = 100L
        val scheduler = FakeScheduler()
        val gateway = FakeWorldGateway()
        val notifier = RecordingNotifier()
        val target = FakePlaybackTarget(
            applyEntitiesResult = ReplayPlaybackResult.Failure("生成拒否"),
        )
        writeReplayWithEntity("server.srr", UUID.randomUUID())
        val service = newService(
            scheduler,
            config(worldEnabled = true),
            clock = { now },
            gateway = gateway,
            notifier = notifier,
            playbackTarget = target,
        )

        startAndLoad(scheduler, service, ReplayInitiator(UUID.randomUUID()))
        now = 110L
        scheduler.runRepeatingOnce()

        assertTrue(service.statusMessage().contains("失敗"))
        assertEquals(0, scheduler.activeRepeatingCount())
        assertEquals(listOf("exit", "delete"), gateway.calls.takeLast(2))
        assertTrue(notifier.messages.any { it.contains("リプレイの再生に失敗しました") })
    }

    @Test
    fun `ワールド無効と投影状態なしでは block target を呼ばない`() {
        var now = 100L
        val scheduler = FakeScheduler()
        val disabledTarget = FakePlaybackTarget()
        writeReplayWithBlocks("server.srr")
        val disabledService = newService(
            scheduler,
            config(worldEnabled = false),
            clock = { now },
            playbackTarget = disabledTarget,
        )

        startAndLoad(scheduler, disabledService, ReplayInitiator(UUID.randomUUID()))
        now = 120L
        scheduler.runRepeatingOnce()

        assertTrue(disabledTarget.calls.isEmpty())

        val noSnapshotScheduler = FakeScheduler()
        val noSnapshotTarget = FakePlaybackTarget()
        writeReplay("server.srr")
        val noSnapshotService = newService(
            noSnapshotScheduler,
            config(worldEnabled = true),
            clock = { 100L },
            playbackTarget = noSnapshotTarget,
        )

        startAndLoad(noSnapshotScheduler, noSnapshotService, ReplayInitiator(UUID.randomUUID()))
        noSnapshotScheduler.runRepeatingOnce()

        assertTrue(noSnapshotTarget.calls.isEmpty())
    }

    @Test
    fun `target の適用失敗で停止しワールドを削除する`() {
        var now = 100L
        val scheduler = FakeScheduler()
        val gateway = FakeWorldGateway()
        val notifier = RecordingNotifier()
        val target = FakePlaybackTarget(applyResult = ReplayPlaybackResult.Failure("適用拒否"))
        writeReplayWithBlocks("server.srr")
        val service = newService(
            scheduler,
            config(worldEnabled = true),
            clock = { now },
            gateway = gateway,
            notifier = notifier,
            playbackTarget = target,
        )

        startAndLoad(scheduler, service, ReplayInitiator(UUID.randomUUID()))
        now = 110L
        scheduler.runRepeatingOnce()

        assertTrue(service.statusMessage().contains("失敗"))
        assertEquals(0, scheduler.activeRepeatingCount())
        assertEquals(
            listOf("apply:replay_server_world:1", "reset:replay_server_world"),
            target.calls,
        )
        assertEquals(listOf("exit", "delete"), gateway.calls.takeLast(2))
        assertTrue(notifier.messages.any { it.contains("リプレイの再生に失敗しました") })
    }

    @Test
    fun `プランナーが拒否した変更は target へ渡さない`() {
        var now = 100L
        val scheduler = FakeScheduler()
        val target = FakePlaybackTarget()
        writeReplayWithBlocks("server.srr", blockType = "X".repeat(129))
        val service = newService(
            scheduler,
            config(worldEnabled = true),
            clock = { now },
            playbackTarget = target,
        )

        startAndLoad(scheduler, service, ReplayInitiator(UUID.randomUUID()))
        now = 110L
        scheduler.runRepeatingOnce()

        assertTrue(service.statusMessage().contains("失敗"))
        assertEquals(listOf("reset:replay_server_world"), target.calls)
    }

    @Test
    fun `seek は reset してから移動先の状態を適用する`() {
        val scheduler = FakeScheduler()
        val target = FakePlaybackTarget()
        writeReplayWithBlocks("server.srr")
        val service = newService(
            scheduler,
            config(worldEnabled = true),
            playbackTarget = target,
        )

        startAndLoad(scheduler, service, ReplayInitiator(UUID.randomUUID()))
        val seeked = service.seek(0L)

        assertTrue(seeked is ReplayActionResult.Success)
        assertEquals(
            listOf("reset:replay_server_world", "apply:replay_server_world:0"),
            target.calls,
        )
    }

    @Test
    fun `全ての清掃経路で target を reset する`() {
        for (case in listOf("stop", "reload", "shutdown", "end", "fatal")) {
            var now = 100L
            val scheduler = FakeScheduler()
            val gateway = FakeWorldGateway()
            val target = FakePlaybackTarget()
            val sink: ReplayFrameSink = if (case == "fatal") {
                { _, _ -> throw IllegalStateException("描画失敗") }
            } else {
                { _, _ -> Unit }
            }
            writeReplayWithBlocks("server.srr")
            val service = newService(
                scheduler,
                config(worldEnabled = true),
                clock = { now },
                gateway = gateway,
                playbackTarget = target,
                sink = sink,
            )
            startAndLoad(scheduler, service, ReplayInitiator(UUID.randomUUID()))

            when (case) {
                "stop" -> service.stop()
                "reload" -> service.onConfigReloaded()
                "shutdown" -> service.shutdown()
                "end" -> {
                    now = 200L
                    scheduler.runRepeatingOnce()
                }
                "fatal" -> {
                    now = 110L
                    scheduler.runRepeatingOnce()
                }
            }

            assertEquals("reset:replay_server_world", target.calls.lastOrNull(), case)
            assertEquals(listOf("exit", "delete"), gateway.calls.takeLast(2), case)
        }
    }

    private fun startAndLoad(
        scheduler: FakeScheduler,
        service: ReplayService,
        initiator: ReplayInitiator = ReplayInitiator.CONSOLE,
    ): ReplayActionResult {
        val result = service.start("server.srr", initiator)
        scheduler.runPendingAsync()
        scheduler.runPendingMain()
        return result
    }

    private fun records(): File = File(tempDir, "records").apply { mkdirs() }

    private fun writeReplay(name: String) {
        val file = File(records(), name)
        RecordingFileWriter(file.outputStream(), "server", 100L).use { writer ->
            writer.write(RecordingEvent(0, 110L, "PLAYER_JOIN", "smoke", mapOf("player" to "Tester")))
            writer.write(RecordingEvent(1, 180L, "PLAYER_QUIT", "smoke", mapOf("player" to "Tester")))
        }
    }

    private fun writeReplayWithBlocks(name: String, blockType: String = "STONE") {
        val snapshot = RecordingSnapshot(100L, "smoke", 0L, false, false, emptyList())
        val file = File(records(), name)
        RecordingFileWriter(file.outputStream(), "server", 100L).use { writer ->
            writer.write(
                RecordingEvent(
                    sequence = 0L,
                    timestampNanos = 100L,
                    type = SnapshotRecorder.TYPE_SNAPSHOT,
                    world = snapshot.world,
                    fields = snapshot.toFields(),
                ),
            )
            writer.write(
                RecordingEvent(
                    sequence = 1L,
                    timestampNanos = 110L,
                    type = EventRecorder.TYPE_BLOCK_PLACE,
                    world = "smoke",
                    fields = mapOf(
                        "player" to "Tester",
                        "block_type" to blockType,
                        "x" to "1",
                        "y" to "2",
                        "z" to "3",
                    ),
                ),
            )
            writer.write(
                RecordingEvent(
                    sequence = 2L,
                    timestampNanos = 120L,
                    type = "PLAYER_JOIN",
                    world = "smoke",
                    fields = mapOf("player" to "Tester"),
                ),
            )
        }
    }

    private fun writeReplayWithPlayerPose(name: String, participant: UUID) {
        val snapshot = RecordingSnapshot(
            100L,
            "smoke",
            0L,
            false,
            false,
            listOf(
                PlayerSnapshot(
                    uuid = participant.toString(),
                    name = "Tester",
                    x = 1.0,
                    y = 2.0,
                    z = 3.0,
                    yaw = 90f,
                    pitch = 0f,
                ),
            ),
        )
        File(records(), name).outputStream().use { output ->
            RecordingFileWriter(output, "server", 100L).use { writer ->
                writer.write(
                    RecordingEvent(
                        sequence = 0L,
                        timestampNanos = 100L,
                        type = SnapshotRecorder.TYPE_SNAPSHOT,
                        world = snapshot.world,
                        fields = snapshot.toFields(),
                    ),
                )
                writer.write(
                    RecordingEvent(
                        sequence = 1L,
                        timestampNanos = 120L,
                        type = "PLAYER_JOIN",
                        world = snapshot.world,
                        fields = mapOf("player" to "Tester"),
                    ),
                )
            }
        }
    }

    private fun writeReplayWithChat(name: String) {
        val snapshot = RecordingSnapshot(100L, "smoke", 0L, false, false, emptyList())
        File(records(), name).outputStream().use { output ->
            RecordingFileWriter(output, "server", 100L).use { writer ->
                writer.write(
                    RecordingEvent(
                        sequence = 0L,
                        timestampNanos = 100L,
                        type = SnapshotRecorder.TYPE_SNAPSHOT,
                        world = snapshot.world,
                        fields = snapshot.toFields(),
                    ),
                )
                listOf("最初", "次").forEachIndexed { index, message ->
                    writer.write(
                        RecordingEvent(
                            sequence = (index + 1).toLong(),
                            timestampNanos = 105L + index,
                            type = EventRecorder.TYPE_PLAYER_CHAT,
                            world = snapshot.world,
                            fields = mapOf(
                                EventRecorder.FIELD_PLAYER to "Alice",
                                EventRecorder.FIELD_MESSAGE to message,
                            ),
                        ),
                    )
                }
                // チャット時刻より後のイベントを置き、検証時点で再生中を維持する。
                writer.write(
                    RecordingEvent(
                        sequence = 3L,
                        timestampNanos = 200L,
                        type = EventRecorder.TYPE_PLAYER_JOIN,
                        world = snapshot.world,
                        fields = mapOf(EventRecorder.FIELD_PLAYER to "Later"),
                    ),
                )
            }
        }
    }

    private fun writeReplayWithEntity(name: String, entityUuid: UUID) {
        val snapshot = RecordingSnapshot(
            100L,
            "smoke",
            0L,
            false,
            false,
            emptyList(),
            listOf(
                EntitySnapshot(
                    uuid = entityUuid.toString(),
                    type = "COW",
                    x = 4.0,
                    y = 5.0,
                    z = 6.0,
                    yaw = 45f,
                    pitch = 0f,
                ),
            ),
        )
        File(records(), name).outputStream().use { output ->
            RecordingFileWriter(output, "server", 100L).use { writer ->
                writer.write(
                    RecordingEvent(
                        sequence = 0L,
                        timestampNanos = 100L,
                        type = SnapshotRecorder.TYPE_SNAPSHOT,
                        world = snapshot.world,
                        fields = snapshot.toFields(),
                    ),
                )
                writer.write(
                    RecordingEvent(
                        sequence = 1L,
                        timestampNanos = 120L,
                        type = "PLAYER_JOIN",
                        world = snapshot.world,
                        fields = mapOf("player" to "Tester"),
                    ),
                )
            }
        }
    }

    private fun writeReplayWithContainer(name: String) {
        val snapshot = RecordingSnapshot(
            100L,
            "smoke",
            0L,
            false,
            false,
            emptyList(),
            emptyList(),
            emptyList(),
            listOf(
                ContainerSnapshot(
                    1, 63, 2, "CHEST",
                    listOf(ContainerItemSnapshot(0, "DIRT", 4)),
                ),
            ),
        )
        File(records(), name).outputStream().use { output ->
            RecordingFileWriter(output, "server", 100L).use { writer ->
                writer.write(
                    RecordingEvent(
                        sequence = 0L,
                        timestampNanos = 100L,
                        type = SnapshotRecorder.TYPE_SNAPSHOT,
                        world = snapshot.world,
                        fields = snapshot.toFields(),
                    ),
                )
                writer.write(
                    RecordingEvent(
                        sequence = 1L,
                        timestampNanos = 200L,
                        type = EventRecorder.TYPE_PLAYER_JOIN,
                        world = snapshot.world,
                        fields = mapOf(EventRecorder.FIELD_PLAYER to "Later"),
                    ),
                )
            }
        }
    }

    private fun writeReplayWithContainerChange(name: String) {
        val snapshot = RecordingSnapshot(
            100L,
            "smoke",
            0L,
            false,
            false,
            emptyList(),
            emptyList(),
            emptyList(),
            emptyList(),
            emptyList(),
        )
        File(records(), name).outputStream().use { output ->
            RecordingFileWriter(output, "server", 100L).use { writer ->
                writer.write(
                    RecordingEvent(
                        sequence = 0L,
                        timestampNanos = 100L,
                        type = SnapshotRecorder.TYPE_SNAPSHOT,
                        world = snapshot.world,
                        fields = snapshot.toFields(),
                    ),
                )
                writer.write(
                    RecordingEvent(
                        sequence = 1L,
                        timestampNanos = 100L,
                        type = EventRecorder.TYPE_CONTAINER_CHANGE,
                        world = snapshot.world,
                        fields = EventRecorder.containerChangeFields(
                            "Alice",
                            "CHEST",
                            1,
                            63,
                            2,
                            listOf(ContainerItemSnapshot(0, "DIRT", 4)),
                        ),
                    ),
                )
                writer.write(
                    RecordingEvent(
                        sequence = 2L,
                        timestampNanos = 200L,
                        type = EventRecorder.TYPE_PLAYER_JOIN,
                        world = snapshot.world,
                        fields = mapOf(EventRecorder.FIELD_PLAYER to "Later"),
                    ),
                )
            }
        }
    }

    private fun writeReplayWithSign(name: String) {
        val snapshot = RecordingSnapshot(
            100L,
            "smoke",
            0L,
            false,
            false,
            emptyList(),
            emptyList(),
            emptyList(),
            emptyList(),
            listOf(SignSnapshot(1, 64, 2, "OAK_SIGN", listOf("hello", "world"))),
        )
        File(records(), name).outputStream().use { output ->
            RecordingFileWriter(output, "server", 100L).use { writer ->
                writer.write(
                    RecordingEvent(
                        sequence = 0L,
                        timestampNanos = 100L,
                        type = SnapshotRecorder.TYPE_SNAPSHOT,
                        world = snapshot.world,
                        fields = snapshot.toFields(),
                    ),
                )
                writer.write(
                    RecordingEvent(
                        sequence = 1L,
                        timestampNanos = 200L,
                        type = EventRecorder.TYPE_PLAYER_JOIN,
                        world = snapshot.world,
                        fields = mapOf(EventRecorder.FIELD_PLAYER to "Later"),
                    ),
                )
            }
        }
    }

    private fun testLogger(): PluginLogger =
        PluginLogger(Logger.getLogger("serverreplay-service-test-${System.nanoTime()}"))

    private fun newService(
        scheduler: FakeScheduler,
        config: ServerReplayConfig,
        clock: () -> Long = { 100L },
        sink: ReplayFrameSink = { _, _ -> },
        gateway: ReplayWorldGateway = FakeWorldGateway(),
        notifier: ReplayNotifier = ReplayNotifier.NO_OP,
        playbackTarget: ReplayPlaybackTarget = NoOpReplayPlaybackTarget,
    ): ReplayService = ReplayService(
        scheduler = scheduler,
        configProvider = { config },
        recordsDirectory = records(),
        clock = clock,
        logger = testLogger(),
        sink = sink,
        worldGateway = gateway,
        notifier = notifier,
        playbackTarget = playbackTarget,
    )

    private fun config(
        enabled: Boolean = true,
        intervalTicks: Int = 1,
        maxFileSizeMib: Int = 64,
        defaultFile: String? = null,
        worldEnabled: Boolean = false,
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
        replayWorldEnabled = worldEnabled,
    )

    private class FakeScheduler : ReplayScheduler {
        val asyncTasks = mutableListOf<FakeTask>()
        val mainTasks = mutableListOf<FakeTask>()
        val repeatingTasks = mutableListOf<FakeTask>()
        var failRepeating = false

        override fun runAsync(runnable: Runnable): ReplayTask = FakeTask(runnable).also { asyncTasks += it }

        override fun runOnMain(runnable: Runnable): ReplayTask = FakeTask(runnable).also { mainTasks += it }

        override fun runRepeatingOnMain(runnable: Runnable, intervalTicks: Long): ReplayTask {
            if (failRepeating) throw IllegalStateException("タスク登録拒否")
            return FakeTask(runnable).also { repeatingTasks += it }
        }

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

    private class FakeWorldGateway(
        private val available: Boolean = true,
        private val createResult: ReplayWorldResult = ReplayWorldResult.Success,
        private val enterResult: ReplayWorldResult = ReplayWorldResult.Success,
        private val exitResult: ReplayWorldResult = ReplayWorldResult.Success,
        private val deleteResult: ReplayWorldResult = ReplayWorldResult.Success,
    ) : ReplayWorldGateway {
        val calls = mutableListOf<String>()
        var enteredParticipants: List<UUID> = emptyList()
            private set

        override fun isAvailable(): Boolean {
            calls += "isAvailable"
            return available
        }

        override fun create(id: ReplayWorldId): ReplayWorldResult {
            calls += "create:${id.worldName}"
            return createResult
        }

        override fun enter(id: ReplayWorldId, participants: List<UUID>): ReplayWorldResult {
            calls += "enter:${participants.size}"
            enteredParticipants = participants
            return enterResult
        }

        override fun exit(id: ReplayWorldId): ReplayWorldResult {
            calls += "exit"
            return exitResult
        }

        override fun delete(id: ReplayWorldId): ReplayWorldResult {
            calls += "delete"
            return deleteResult
        }
    }

    private class FakePlaybackTarget(
        private val applyResult: ReplayPlaybackResult = ReplayPlaybackResult.Success(0),
        private val applyPlayersResult: ReplayPlaybackResult = ReplayPlaybackResult.Success(0),
        private val applyEntitiesResult: ReplayPlaybackResult = ReplayPlaybackResult.Success(0),
        private val applyContainersResult: ReplayPlaybackResult = ReplayPlaybackResult.Success(0),
        private val applyContainerChangesResult: ReplayPlaybackResult = ReplayPlaybackResult.Success(0),
        private val applySignsResult: ReplayPlaybackResult = ReplayPlaybackResult.Success(0),
        private val applyChatResult: ReplayPlaybackResult = ReplayPlaybackResult.Success(0),
        private val resetResult: ReplayPlaybackResult = ReplayPlaybackResult.Success(0),
    ) : ReplayPlaybackTarget {
        val calls = mutableListOf<String>()
        val playerCalls = mutableListOf<String>()
        val entityCalls = mutableListOf<String>()
        val containerCalls = mutableListOf<String>()
        val containerChangeCalls = mutableListOf<String>()
        val signCalls = mutableListOf<String>()
        val chatCalls = mutableListOf<String>()

        override fun apply(world: ReplayWorldId, changes: List<ReplayBlockChange>): ReplayPlaybackResult {
            calls += "apply:${world.worldName}:${changes.size}"
            return if (applyResult is ReplayPlaybackResult.Success) {
                ReplayPlaybackResult.Success(changes.size)
            } else {
                applyResult
            }
        }

        override fun applyPlayers(
            world: ReplayWorldId,
            poses: List<ReplayPlayerPose>,
        ): ReplayPlaybackResult {
            playerCalls += "applyPlayers:${world.worldName}:${poses.size}"
            return if (applyPlayersResult is ReplayPlaybackResult.Success) {
                ReplayPlaybackResult.Success(poses.size)
            } else {
                applyPlayersResult
            }
        }

        override fun applyEntities(
            world: ReplayWorldId,
            poses: List<ReplayEntityPose>,
        ): ReplayPlaybackResult {
            entityCalls += "applyEntities:${world.worldName}:${poses.size}"
            return if (applyEntitiesResult is ReplayPlaybackResult.Success) {
                ReplayPlaybackResult.Success(poses.size)
            } else {
                applyEntitiesResult
            }
        }

        override fun applyContainers(
            world: ReplayWorldId,
            containers: List<ReplayContainerState>,
        ): ReplayPlaybackResult {
            containerCalls += "applyContainers:${world.worldName}:${containers.size}"
            return if (applyContainersResult is ReplayPlaybackResult.Success) {
                ReplayPlaybackResult.Success(containers.size)
            } else {
                applyContainersResult
            }
        }

        override fun applyContainerChanges(
            world: ReplayWorldId,
            changes: List<ReplayContainerState>,
        ): ReplayPlaybackResult {
            containerChangeCalls += "applyContainerChanges:${world.worldName}:${changes.size}"
            return if (applyContainerChangesResult is ReplayPlaybackResult.Success) {
                ReplayPlaybackResult.Success(changes.size)
            } else {
                applyContainerChangesResult
            }
        }

        override fun applySigns(
            world: ReplayWorldId,
            signs: List<ReplaySignState>,
        ): ReplayPlaybackResult {
            signCalls += "applySigns:${world.worldName}:${signs.size}"
            return if (applySignsResult is ReplayPlaybackResult.Success) {
                ReplayPlaybackResult.Success(signs.size)
            } else {
                applySignsResult
            }
        }

        override fun applyChat(
            world: ReplayWorldId,
            messages: List<ReplayChatMessage>,
        ): ReplayPlaybackResult {
            chatCalls += "applyChat:${world.worldName}:${messages.size}"
            return if (applyChatResult is ReplayPlaybackResult.Success) {
                ReplayPlaybackResult.Success(messages.size)
            } else {
                applyChatResult
            }
        }

        override fun reset(world: ReplayWorldId): ReplayPlaybackResult {
            calls += "reset:${world.worldName}"
            return resetResult
        }
    }

    private class RecordingNotifier : ReplayNotifier {
        val messages = mutableListOf<String>()

        override fun notify(initiator: ReplayInitiator, message: String) {
            messages += message
        }
    }
}
