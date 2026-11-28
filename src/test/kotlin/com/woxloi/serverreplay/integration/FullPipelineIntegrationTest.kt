package com.woxloi.serverreplay.integration

import com.woxloi.serverreplay.core.config.ServerReplayConfig
import com.woxloi.serverreplay.core.module.PluginLogger
import com.woxloi.serverreplay.replay.file.ReplayFileLoader
import com.woxloi.serverreplay.replay.file.ReplaySession
import com.woxloi.serverreplay.replay.model.ReplayBlockChange
import com.woxloi.serverreplay.replay.model.ReplayBlockPosition
import com.woxloi.serverreplay.replay.model.ReplayChatMessage
import com.woxloi.serverreplay.replay.model.ReplayContainerState
import com.woxloi.serverreplay.replay.model.ReplayEntityPose
import com.woxloi.serverreplay.replay.model.ReplayFrame
import com.woxloi.serverreplay.replay.model.ReplayPlayerPose
import com.woxloi.serverreplay.replay.model.ReplayProjectedState
import com.woxloi.serverreplay.replay.model.ReplaySignState
import com.woxloi.serverreplay.replay.model.ReplayWorldId
import com.woxloi.serverreplay.replay.playback.ReplayPlaybackResult
import com.woxloi.serverreplay.replay.playback.ReplayPlaybackTarget
import com.woxloi.serverreplay.replay.runtime.ReplayActionResult
import com.woxloi.serverreplay.replay.runtime.ReplayInitiator
import com.woxloi.serverreplay.replay.runtime.ReplayScheduler
import com.woxloi.serverreplay.replay.runtime.ReplayService
import com.woxloi.serverreplay.replay.runtime.ReplayTask
import com.woxloi.serverreplay.replay.runtime.ReplayWorldGateway
import com.woxloi.serverreplay.replay.runtime.ReplayWorldResult
import com.woxloi.serverreplay.recording.session.EventRecorder
import com.woxloi.serverreplay.recording.session.RecordingBuffer
import com.woxloi.serverreplay.recording.session.RecordingSession
import com.woxloi.serverreplay.recording.snapshot.ContainerItemSnapshot
import com.woxloi.serverreplay.recording.snapshot.SnapshotRecorder
import com.woxloi.serverreplay.recording.storage.RecordingStorage
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

/**
 * 記録境界から再生適用 port までを、サーバー不要の実コンポーネントだけで通す統合テスト。
 *
 * Bukkit mock、実 Paper、他プラグイン、ブラウザ、in-game コマンドは使わない。
 */
class FullPipelineIntegrationTest {

    @TempDir
    lateinit var tempDir: File

    @Test
    fun `fixture は固定時刻で形式 v1 ファイルへ決定的に書き出される`() {
        val file = writeFixtureRecording()

        assertEquals(FullPipelineFixture.EXPECTED_SHA256, sha256(file.readBytes()))
        val timeline = file.inputStream().use { input ->
            ReplaySession(ReplayFileLoader.load(input)).timeline
        }
        assertEquals(FullPipelineFixture.SESSION_ID, timeline.sessionId)
        assertEquals(FullPipelineFixture.CREATED_AT_NANOS, timeline.createdAtNanos)
        assertEquals(50L, timeline.durationNanos)
        assertEquals(FullPipelineFixture.EXPECTED_EVENT_TYPES, timeline.events.map { it.type })
        assertEquals(
            (0 until FullPipelineFixture.EXPECTED_EVENT_TYPES.size).map { it.toLong() },
            timeline.events.map { it.sequence },
        )
    }

    @Test
    fun `fixture の記録が再生 service から fake target へ適用される`() {
        writeFixtureRecording()
        var now = 10_000L
        val scheduler = FakeScheduler()
        val frames = mutableListOf<ReplayFrame>()
        val states = mutableListOf<ReplayProjectedState?>()
        val target = CapturingTarget()
        val gateway = CapturingWorldGateway()
        val service = newService(
            scheduler = scheduler,
            config = config(),
            clock = { now },
            sink = { frame, state ->
                frames += frame
                states += state
            },
            gateway = gateway,
            target = target,
        )

        val start = service.start(
            FullPipelineFixture.FILE_NAME,
            ReplayInitiator(FullPipelineFixture.PARTICIPANT_UUID),
        )
        assertTrue(start is ReplayActionResult.Success)
        scheduler.runPendingAsync()
        scheduler.runPendingMain()
        assertTrue(service.statusMessage().contains("再生中"))

        now = 10_010L
        scheduler.runRepeatingOnce()
        now = 10_020L
        scheduler.runRepeatingOnce()
        now = 10_030L
        scheduler.runRepeatingOnce()
        now = 10_040L
        scheduler.runRepeatingOnce()
        now = 10_050L
        scheduler.runRepeatingOnce()

        assertEquals(5, frames.size)
        assertEquals(
            listOf("SNAPSHOT", "PLAYER_JOIN"),
            frames[0].events.map { it.type },
        )
        assertEquals(listOf("BLOCK_PLACE"), frames[1].events.map { it.type })
        assertEquals(listOf("CONTAINER_CHANGE"), frames[2].events.map { it.type })
        assertEquals(listOf("PLAYER_CHAT"), frames[3].events.map { it.type })
        assertEquals(listOf("BLOCK_BREAK"), frames[4].events.map { it.type })
        assertTrue(service.statusMessage().contains("終了"))
        assertEquals(0, scheduler.activeRepeatingCount())

        assertEquals(
            listOf(
                "isAvailable",
                "create:${FullPipelineFixture.WORLD_NAME_REPLAY}",
                "enter:1",
                "exit",
                "delete",
            ),
            gateway.calls,
        )
        assertEquals(listOf(FullPipelineFixture.WORLD_NAME_REPLAY), target.resets)

        assertEquals(listOf(2, 3, 3, 3, 3), target.blocks.map { it.size })
        finalBlocks(target.blocks.last()).let { blocks ->
            assertEquals(3, blocks.size)
            assertEquals("DIAMOND_BLOCK", blocks[ReplayBlockPosition(-1, 64, -1)])
            assertTrue(blocks.containsKey(ReplayBlockPosition(0, 63, 0)))
            assertEquals(null, blocks[ReplayBlockPosition(0, 63, 0)])
            assertEquals("STONE", blocks[ReplayBlockPosition(1, 64, 1)])
        }

        assertEquals(1, target.containers.last().size)
        assertEquals(
            ReplayBlockPosition(3, 65, 3),
            target.containers.last().single().position,
        )
        assertEquals("DIAMOND", target.containers.last().single().items.single().material)
        assertEquals(2, target.containers.last().single().items.single().amount)

        assertEquals(1, target.containerChanges.last().size)
        assertEquals(
            ReplayBlockPosition(2, 64, 2),
            target.containerChanges.last().single().position,
        )
        assertEquals(2, target.containerChanges.last().single().items.size)

        assertEquals(1, target.signs.last().size)
        assertEquals(listOf("first", "second"), target.signs.last().single().lines)

        assertEquals(1, target.players.last().size)
        assertEquals(FullPipelineFixture.PARTICIPANT_UUID.toString(), target.players.last().single().uuid)
        assertEquals("Alice", target.players.last().single().name)

        assertEquals(1, target.entities.last().size)
        assertEquals("COW", target.entities.last().single().type)
        assertEquals(FullPipelineFixture.ENTITY_UUID.toString(), target.entities.last().single().uuid)

        assertEquals(1, target.chats.size)
        assertEquals(ReplayChatMessage("Alice", "clear"), target.chats.single())

        val finalState = states.last()
        assertTrue(finalState != null)
        assertEquals(setOf("Alice"), finalState.playerNames)
        assertEquals(4, finalState.appliedEventCount)
        assertEquals(2, finalState.ignoredEventCount)
    }

    @Test
    fun `破損した fixture は再生開始時に失敗し target を一切呼ばない`() {
        val file = writeFixtureRecording()
        val bytes = file.readBytes()
        bytes[0] = 'X'.code.toByte()
        file.writeBytes(bytes)

        val scheduler = FakeScheduler()
        val target = CapturingTarget()
        val gateway = CapturingWorldGateway()
        val service = newService(
            scheduler = scheduler,
            config = config(),
            clock = { 10_000L },
            gateway = gateway,
            target = target,
        )

        val start = service.start(FullPipelineFixture.FILE_NAME)
        assertTrue(start is ReplayActionResult.Success)
        scheduler.runPendingAsync()
        scheduler.runPendingMain()

        assertTrue(service.statusMessage().contains("失敗"))
        assertEquals(0, scheduler.activeRepeatingCount())
        assertEquals(listOf("isAvailable"), gateway.calls)
        assertTrue(target.blocks.isEmpty())
        assertTrue(target.containers.isEmpty())
        assertTrue(target.containerChanges.isEmpty())
        assertTrue(target.signs.isEmpty())
        assertTrue(target.players.isEmpty())
        assertTrue(target.entities.isEmpty())
        assertTrue(target.chats.isEmpty())
        assertTrue(target.resets.isEmpty())
    }

    @Test
    fun `記録境界は不正なチャットとコンテナ座標をファイルへ渡さない`() {
        val directory = File(tempDir, "records-boundary")
        val storage = RecordingStorage(directory, FullPipelineFixture.SESSION_ID)
        storage.start(FullPipelineFixture.CREATED_AT_NANOS)

        val times = longArrayOf(
            FullPipelineFixture.CREATED_AT_NANOS,
            FullPipelineFixture.CREATED_AT_NANOS + 10L,
        ).iterator()
        val session = RecordingSession(FullPipelineFixture.SESSION_ID, RecordingBuffer(16)) { times.next() }
        val events = EventRecorder(session)
        val snapshots = SnapshotRecorder(session)

        session.start()
        snapshots.capture(FullPipelineFixture.snapshot())
        assertFailsWith<IllegalArgumentException> {
            events.playerChat("Alice", FullPipelineFixture.WORLD_NAME, "bad\nline")
        }
        assertFailsWith<IllegalArgumentException> {
            events.containerChange(
                playerName = "Alice",
                world = FullPipelineFixture.WORLD_NAME,
                blockType = "CHEST",
                x = 30_000_001,
                y = 64,
                z = 2,
                items = listOf(ContainerItemSnapshot(0, "DIAMOND", 1)),
            )
        }
        events.playerJoin("Alice", FullPipelineFixture.WORLD_NAME)
        session.stop()
        storage.append(session.drain(16))
        storage.close()

        val timeline = storage.completedFile().toFile().inputStream().use { input ->
            ReplayFileLoader.load(input)
        }
        assertEquals(
            listOf("SNAPSHOT", EventRecorder.TYPE_PLAYER_JOIN),
            timeline.events.map { it.type },
        )
        assertEquals(0L, session.droppedEvents())
    }

    private fun writeFixtureRecording(): File {
        val directory = File(tempDir, "records")
        val storage = RecordingStorage(directory, FullPipelineFixture.SESSION_ID)
        storage.start(FullPipelineFixture.CREATED_AT_NANOS)

        val times = FullPipelineFixture.RECORDING_TIMES.iterator()
        val session = RecordingSession(FullPipelineFixture.SESSION_ID, RecordingBuffer(64)) { times.next() }
        val events = EventRecorder(session)
        val snapshots = SnapshotRecorder(session)

        session.start()
        FullPipelineFixture.recordAll(events, snapshots)
        session.stop()
        storage.append(session.drain(64))
        storage.close()

        assertEquals(0L, session.droppedEvents())
        return storage.completedFile().toFile()
    }

    private fun newService(
        scheduler: FakeScheduler,
        config: ServerReplayConfig,
        clock: () -> Long = { 10_000L },
        sink: (ReplayFrame, ReplayProjectedState?) -> Unit = { _, _ -> },
        gateway: ReplayWorldGateway = CapturingWorldGateway(),
        target: ReplayPlaybackTarget = CapturingTarget(),
    ): ReplayService = ReplayService(
        scheduler = scheduler,
        configProvider = { config },
        recordsDirectory = File(tempDir, "records"),
        clock = clock,
        logger = PluginLogger(Logger.getLogger("full-pipeline-test-${System.nanoTime()}")),
        sink = sink,
        worldGateway = gateway,
        playbackTarget = target,
    )

    private fun config(): ServerReplayConfig = ServerReplayConfig(
        debug = false,
        recordingEnabled = false,
        recordingBufferCapacity = 16,
        snapshotIntervalTicks = 20,
        storageEnabled = false,
        replayEnabled = true,
        replayTickIntervalTicks = 1,
        replayDefaultFile = null,
        replayMaxFileSizeMib = 64,
        replayWorldEnabled = true,
    )

    private fun finalBlocks(changes: List<ReplayBlockChange>): Map<ReplayBlockPosition, String?> =
        changes.associate { it.position to it.blockType }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { byte ->
            (byte.toInt() and 0xff).toString(16).padStart(2, '0')
        }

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

    private class CapturingWorldGateway : ReplayWorldGateway {
        val calls = mutableListOf<String>()

        override fun isAvailable(): Boolean {
            calls += "isAvailable"
            return true
        }

        override fun create(id: ReplayWorldId): ReplayWorldResult {
            calls += "create:${id.worldName}"
            return ReplayWorldResult.Success
        }

        override fun enter(id: ReplayWorldId, participants: List<UUID>): ReplayWorldResult {
            calls += "enter:${participants.size}"
            return ReplayWorldResult.Success
        }

        override fun exit(id: ReplayWorldId): ReplayWorldResult {
            calls += "exit"
            return ReplayWorldResult.Success
        }

        override fun delete(id: ReplayWorldId): ReplayWorldResult {
            calls += "delete"
            return ReplayWorldResult.Success
        }
    }

    private class CapturingTarget : ReplayPlaybackTarget {
        val blocks = mutableListOf<List<ReplayBlockChange>>()
        val containers = mutableListOf<List<ReplayContainerState>>()
        val containerChanges = mutableListOf<List<ReplayContainerState>>()
        val signs = mutableListOf<List<ReplaySignState>>()
        val players = mutableListOf<List<ReplayPlayerPose>>()
        val entities = mutableListOf<List<ReplayEntityPose>>()
        val chats = mutableListOf<ReplayChatMessage>()
        val resets = mutableListOf<String>()

        override fun apply(world: ReplayWorldId, changes: List<ReplayBlockChange>): ReplayPlaybackResult {
            blocks += changes.toList()
            return ReplayPlaybackResult.Success(changes.size)
        }

        override fun applyContainers(
            world: ReplayWorldId,
            containers: List<ReplayContainerState>,
        ): ReplayPlaybackResult {
            this.containers += containers.toList()
            return ReplayPlaybackResult.Success(containers.size)
        }

        override fun applyContainerChanges(
            world: ReplayWorldId,
            changes: List<ReplayContainerState>,
        ): ReplayPlaybackResult {
            containerChanges += changes.toList()
            return ReplayPlaybackResult.Success(changes.size)
        }

        override fun applySigns(world: ReplayWorldId, signs: List<ReplaySignState>): ReplayPlaybackResult {
            this.signs += signs.toList()
            return ReplayPlaybackResult.Success(signs.size)
        }

        override fun applyPlayers(world: ReplayWorldId, poses: List<ReplayPlayerPose>): ReplayPlaybackResult {
            players += poses.toList()
            return ReplayPlaybackResult.Success(poses.size)
        }

        override fun applyEntities(world: ReplayWorldId, poses: List<ReplayEntityPose>): ReplayPlaybackResult {
            entities += poses.toList()
            return ReplayPlaybackResult.Success(poses.size)
        }

        override fun applyChat(world: ReplayWorldId, messages: List<ReplayChatMessage>): ReplayPlaybackResult {
            chats += messages.toList()
            return ReplayPlaybackResult.Success(messages.size)
        }

        override fun reset(world: ReplayWorldId): ReplayPlaybackResult {
            resets += world.worldName
            return ReplayPlaybackResult.Success(0)
        }
    }
}
