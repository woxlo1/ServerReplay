package com.woxloi.serverreplay.replay.runtime

import com.woxloi.serverreplay.replay.file.ReplayFileLoader
import com.woxloi.serverreplay.replay.file.ReplayPathResult
import com.woxloi.serverreplay.replay.file.ReplayPaths
import com.woxloi.serverreplay.replay.file.ReplaySession
import com.woxloi.serverreplay.replay.file.ReplayTimeline
import com.woxloi.serverreplay.replay.model.ReplayFrame
import com.woxloi.serverreplay.replay.model.ReplayProjectedState
import com.woxloi.serverreplay.replay.model.ReplayState
import com.woxloi.serverreplay.replay.model.ReplayWorldId
import com.woxloi.serverreplay.replay.model.ReplayWorldIdResult
import com.woxloi.serverreplay.replay.playback.NoOpReplayPlaybackTarget
import com.woxloi.serverreplay.replay.playback.ReplayBlockPlaybackPlanResult
import com.woxloi.serverreplay.replay.playback.ReplayBlockPlaybackPlanner
import com.woxloi.serverreplay.replay.playback.ReplayChatPlaybackPlanResult
import com.woxloi.serverreplay.replay.playback.ReplayChatPlaybackPlanner
import com.woxloi.serverreplay.replay.playback.ReplayContainerChangePlaybackPlanResult
import com.woxloi.serverreplay.replay.playback.ReplayContainerChangePlaybackPlanner
import com.woxloi.serverreplay.replay.playback.ReplayContainerPlaybackPlanResult
import com.woxloi.serverreplay.replay.playback.ReplayContainerPlaybackPlanner
import com.woxloi.serverreplay.replay.playback.ReplayEntityPlaybackPlanResult
import com.woxloi.serverreplay.replay.playback.ReplayEntityPlaybackPlanner
import com.woxloi.serverreplay.replay.playback.ReplayPlaybackResult
import com.woxloi.serverreplay.replay.playback.ReplayPlaybackTarget
import com.woxloi.serverreplay.replay.playback.ReplayPlayerPlaybackPlanResult
import com.woxloi.serverreplay.replay.playback.ReplayPlayerPlaybackPlanner
import com.woxloi.serverreplay.replay.playback.ReplaySignPlaybackPlanResult
import com.woxloi.serverreplay.replay.playback.ReplaySignPlaybackPlanner
import com.woxloi.serverreplay.core.config.ServerReplayConfig
import com.woxloi.serverreplay.core.message.ConsoleMessages
import com.woxloi.serverreplay.core.message.Messages
import com.woxloi.serverreplay.core.module.PluginLogger
import com.woxloi.serverreplay.recording.format.RecordingFormatException
import com.woxloi.serverreplay.recording.session.RecordingEvent
import java.io.File
import java.nio.file.Files
import java.util.UUID
import java.util.concurrent.TimeUnit

/** コマンドから使う再生操作の境界。テストでは fake を注入できる。 */
interface ReplayOperations {
    fun statusMessage(): String

    fun start(requestedFile: String?): ReplayActionResult

    /** 発行者を保持する開始。既定実装は旧 API へ委譲するため、既存 adapter も動く。 */
    fun start(requestedFile: String?, initiator: ReplayInitiator): ReplayActionResult = start(requestedFile)

    fun pause(): ReplayActionResult

    fun stop(): ReplayActionResult

    fun seek(millis: Long): ReplayActionResult

    fun onConfigReloaded()
}

/** 再生操作の結果。メッセージは日本語カタログから取得済みである。 */
sealed class ReplayActionResult {
    abstract val message: String

    data class Success(override val message: String) : ReplayActionResult()

    data class Failure(override val message: String) : ReplayActionResult()
}

/** サービス全体の状態。コアの [ReplayState] よりも読み込みと失敗を含む。 */
enum class ReplayServiceStatus {
    DISABLED,
    IDLE,
    LOADING,
    PLAYING,
    PAUSED,
    ENDED,
    FAILED,
}

private sealed class ReplayLoadOutcome {
    data class Success(val timeline: ReplayTimeline) : ReplayLoadOutcome()

    data class Failure(val playerMessage: String, val consoleReason: String) : ReplayLoadOutcome()
}

/** 現在のセッションが使用中の専用ワールド。 */
private data class ReplayWorldState(
    val id: ReplayWorldId,
    val participants: List<UUID>,
)

/**
 * ファイル読み込み、再生状態、スケジューラタスクを管理するサーバー側 service。
 *
 * Bukkit スケジューラは [ReplayScheduler] の境界越しに使い、service 自身は
 * コアの決定論的な時間計算だけに依存する。状態変更はメインスレッドで行う。
 * 専用ワールドは [ReplayWorldGateway]、ブロック変更は [ReplayPlaybackTarget] 越しにのみ操作する。
 */
class ReplayService(
    private val scheduler: ReplayScheduler,
    private val configProvider: () -> ServerReplayConfig?,
    private val recordsDirectory: File,
    private val clock: () -> Long,
    private val logger: PluginLogger,
    private val sink: ReplayFrameSink = { _, _ -> },
    private val worldGateway: ReplayWorldGateway = NoOpReplayWorldGateway,
    private val notifier: ReplayNotifier = ReplayNotifier.NO_OP,
    private val playbackTarget: ReplayPlaybackTarget = NoOpReplayPlaybackTarget,
) : ReplayOperations {

    @Volatile
    private var status: ReplayServiceStatus = ReplayServiceStatus.DISABLED

    @Volatile
    private var generation = 0

    private var runner: ReplayRunner? = null
    private var fileName: String? = null
    private var loadTask: ReplayTask? = null
    private var completionTask: ReplayTask? = null
    private var tickTask: ReplayTask? = null
    private var activeWorld: ReplayWorldState? = null
    private var pendingInitiator: ReplayInitiator = ReplayInitiator.CONSOLE

    /** 現在の状態を日本語で返す。 */
    override fun statusMessage(): String = when (status) {
        ReplayServiceStatus.DISABLED -> Messages.replayDisabled()
        ReplayServiceStatus.LOADING -> Messages.replayLoadingStatus(fileName.orEmpty())
        ReplayServiceStatus.FAILED -> Messages.replayFailedStatus()
        else -> Messages.replayStatus(
            runner?.state ?: ReplayState.IDLE,
            elapsedMillis(),
            fileName,
        )
    }

    /** 指定ファイルを読み込んで再生する。一時停止中にファイル省略なら再開する。 */
    override fun start(requestedFile: String?): ReplayActionResult =
        start(requestedFile, ReplayInitiator.CONSOLE)

    /** 指定ファイルを読み込み、発行者がプレイヤーなら専用ワールドへ移動させる。 */
    override fun start(requestedFile: String?, initiator: ReplayInitiator): ReplayActionResult {
        if (activeWorld != null) {
            return ReplayActionResult.Failure(Messages.replayWorldCleanupFailed())
        }

        val config = enabledConfig() ?: return ReplayActionResult.Failure(Messages.replayDisabled())
        if (status == ReplayServiceStatus.LOADING) {
            return ReplayActionResult.Failure(Messages.replayLoadingInProgress())
        }
        if (status == ReplayServiceStatus.PLAYING) {
            return ReplayActionResult.Failure(Messages.replayAlreadyPlaying())
        }
        if (status == ReplayServiceStatus.PAUSED && requestedFile == null) {
            return resume(config)
        }

        val name = requestedFile ?: config.replayDefaultFile
        if (name == null) {
            return ReplayActionResult.Failure(Messages.replayNoDefaultFile())
        }

        val worldId = when (config.replayWorldEnabled) {
            false -> null
            true -> {
                if (!worldGateway.isAvailable()) {
                    return failImmediately(
                        Messages.replayWorldUnavailable(),
                        ConsoleMessages.replayWorldUnavailable(),
                        name,
                    )
                }
                when (val idResult = ReplayWorldId.fromFileName(name)) {
                    is ReplayWorldIdResult.Success -> idResult.id
                    is ReplayWorldIdResult.Failure -> return failImmediately(
                        Messages.replayInvalidArgument(idResult.reason),
                        ConsoleMessages.replayPathReason(idResult.reason),
                        name,
                    )
                }
            }
        }

        return beginLoad(name, config, initiator, worldId)
    }

    /** 再生中なら一時停止し、経過時刻を保持する。 */
    override fun pause(): ReplayActionResult {
        if (!enabled()) return ReplayActionResult.Failure(Messages.replayDisabled())
        val active = runner ?: return ReplayActionResult.Failure(Messages.replayNotPlaying())
        if (status != ReplayServiceStatus.PLAYING || active.state != ReplayState.PLAYING) {
            return ReplayActionResult.Failure(Messages.replayNotPlaying())
        }

        active.pause()
        cancelTickTask()
        status = ReplayServiceStatus.PAUSED
        logger.info(ConsoleMessages.replayPaused())
        return ReplayActionResult.Success(Messages.replayPaused())
    }

    /** 一時停止中の再生を再開する。 */
    fun resume(): ReplayActionResult {
        val config = enabledConfig() ?: return ReplayActionResult.Failure(Messages.replayDisabled())
        return resume(config)
    }

    /** 専用ワールドを掃除してから、タスクと再生状態を初期化する。 */
    override fun stop(): ReplayActionResult {
        val cleaned = stopInternal()
        if (!cleaned) {
            return ReplayActionResult.Failure(Messages.replayWorldCleanupFailed())
        }
        logger.info(ConsoleMessages.replayStopped())
        return ReplayActionResult.Success(Messages.replayStopped())
    }

    /** ミリ秒位置へ移動する。再生中なら続行し、一時停止中は停止を保つ。 */
    override fun seek(millis: Long): ReplayActionResult {
        val config = enabledConfig() ?: return ReplayActionResult.Failure(Messages.replayDisabled())
        if (millis < 0) return ReplayActionResult.Failure(Messages.replaySeekArgument())
        if (status == ReplayServiceStatus.LOADING) {
            return ReplayActionResult.Failure(Messages.replayLoadingInProgress())
        }

        val active = runner ?: return ReplayActionResult.Failure(Messages.replayNotLoaded())
        val nanos = try {
            Math.multiplyExact(millis, MILLIS_TO_NANOS)
        } catch (e: ArithmeticException) {
            return ReplayActionResult.Failure(Messages.replaySeekOverflow())
        }

        try {
            active.seekNanos(nanos)
        } catch (e: IllegalArgumentException) {
            return ReplayActionResult.Failure(Messages.replaySeekArgument())
        } catch (e: IllegalStateException) {
            return ReplayActionResult.Failure(Messages.replaySeekFailed())
        }

        val world = activeWorld?.id
        if (world != null && !resetAndApplyPlayback(world, active.session.stateAt(nanos))) {
            return failPlayback()
        }

        status = when (active.state) {
            ReplayState.IDLE -> ReplayServiceStatus.IDLE
            ReplayState.PLAYING -> ReplayServiceStatus.PLAYING
            ReplayState.PAUSED -> ReplayServiceStatus.PAUSED
            ReplayState.ENDED -> ReplayServiceStatus.ENDED
        }
        if (status == ReplayServiceStatus.PLAYING && tickTask == null) {
            val failure = scheduleTick(active, config)
            if (failure != null) {
                return ReplayActionResult.Failure(Messages.replayFailed(failure))
            }
        }
        logger.info(ConsoleMessages.replaySeeked(millis))
        return ReplayActionResult.Success(Messages.replaySeeked(millis))
    }

    /** 現在の設定を状態へ反映する。有効設定なら未再生、無効設定なら停止状態にする。 */
    fun applyConfiguration() {
        cancelTasks()
        generation++
        val cleaned = cleanupWorld()
        runner = null
        fileName = null
        pendingInitiator = ReplayInitiator.CONSOLE
        status = when {
            !cleaned -> ReplayServiceStatus.FAILED
            enabledConfig() != null -> ReplayServiceStatus.IDLE
            else -> ReplayServiceStatus.DISABLED
        }
    }

    /** 設定再読み込み後に状態を破棄する。有効設定なら未再生状態へ戻る。 */
    override fun onConfigReloaded() {
        val hadState = runner != null || activeWorld != null || status != ReplayServiceStatus.DISABLED
        applyConfiguration()
        if (hadState) {
            logger.info(ConsoleMessages.replayReloadStopped())
        }
    }

    /** プラグイン停止時にコールバックと専用ワールドを残さず状態を破棄する。 */
    fun shutdown() {
        cancelTasks()
        generation++
        val cleaned = cleanupWorld()
        runner = null
        fileName = null
        pendingInitiator = ReplayInitiator.CONSOLE
        status = if (cleaned) ReplayServiceStatus.DISABLED else ReplayServiceStatus.FAILED
    }

    private fun enabled(): Boolean = configProvider()?.replayEnabled == true

    private fun enabledConfig(): ServerReplayConfig? {
        val config = configProvider()
        return if (config?.replayEnabled == true) config else null
    }

    private fun beginLoad(
        name: String,
        config: ServerReplayConfig,
        initiator: ReplayInitiator,
        worldId: ReplayWorldId?,
    ): ReplayActionResult {
        cancelTasks()
        generation++
        val currentGeneration = generation
        runner = null
        fileName = name
        pendingInitiator = initiator
        status = ReplayServiceStatus.LOADING

        when (val resolved = ReplayPaths.resolve(recordsDirectory.toPath(), name)) {
            is ReplayPathResult.Failure -> return failImmediately(
                Messages.replayPathRejected(resolved.reason),
                ConsoleMessages.replayPathReason(resolved.reason),
                name,
            )

            is ReplayPathResult.Success -> {
                val size = try {
                    Files.size(resolved.path)
                } catch (e: Exception) {
                    return failImmediately(
                        Messages.replayReadFailed(),
                        ConsoleMessages.replayReadReason(),
                        name,
                    )
                }

                val maxBytes = Math.multiplyExact(config.replayMaxFileSizeMib.toLong(), MIB_BYTES)
                if (size > maxBytes) {
                    return failImmediately(
                        Messages.replayFileTooLarge(config.replayMaxFileSizeMib),
                        ConsoleMessages.replayFileTooLarge(name, config.replayMaxFileSizeMib),
                        name,
                    )
                }

                try {
                    loadTask = scheduler.runAsync(Runnable {
                        val outcome = readTimeline(resolved.path.toFile())
                        try {
                            completionTask = scheduler.runOnMain(Runnable {
                                applyLoad(outcome, config, name, currentGeneration, initiator, worldId)
                            })
                        } catch (e: Exception) {
                            if (currentGeneration == generation) {
                                status = ReplayServiceStatus.FAILED
                                logger.warning(ConsoleMessages.replayFailed(e.message ?: ConsoleMessages.replayReadReason()))
                            }
                        }
                    })
                } catch (e: Exception) {
                    return failImmediately(
                        Messages.replayReadFailed(),
                        ConsoleMessages.replayReadReason(),
                        name,
                    )
                }
            }
        }

        return ReplayActionResult.Success(Messages.replayLoading(name))
    }

    private fun readTimeline(file: File): ReplayLoadOutcome = try {
        file.inputStream().use { input -> ReplayLoadOutcome.Success(ReplayFileLoader.load(input)) }
    } catch (e: RecordingFormatException) {
        ReplayLoadOutcome.Failure(Messages.replayCorruptFile(), ConsoleMessages.replayCorruptReason())
    } catch (e: Exception) {
        ReplayLoadOutcome.Failure(Messages.replayReadFailed(), ConsoleMessages.replayReadReason())
    }

    private fun applyLoad(
        outcome: ReplayLoadOutcome,
        config: ServerReplayConfig,
        name: String,
        loadGeneration: Int,
        initiator: ReplayInitiator,
        worldId: ReplayWorldId?,
    ) {
        completionTask = null
        if (loadGeneration != generation) return

        when (outcome) {
            is ReplayLoadOutcome.Failure -> {
                status = ReplayServiceStatus.FAILED
                fileName = null
                        pendingInitiator = ReplayInitiator.CONSOLE
                logger.warning(ConsoleMessages.replayLoadFailed(name, outcome.consoleReason))
            }

            is ReplayLoadOutcome.Success -> {
                if (worldId != null && !prepareWorld(worldId, initiator)) return

                val newRunner = ReplayRunner(
                    ReplaySession(outcome.timeline),
                    clock,
                    sink = { frame, state -> handleFrame(frame, state) },
                )
                runner = newRunner
                fileName = name
                try {
                    newRunner.start()
                } catch (e: IllegalStateException) {
                    cleanupWorld()
                    status = ReplayServiceStatus.FAILED
                    logger.warning(ConsoleMessages.replayFailed(e.message ?: ConsoleMessages.replayReadReason()))
                    return
                }
                status = ReplayServiceStatus.PLAYING
                val scheduleFailure = scheduleTick(newRunner, config)
                if (scheduleFailure != null) {
                    if (worldId != null) {
                        notifier.notify(initiator, Messages.replayFailed(scheduleFailure))
                    }
                    return
                }
                logger.info(ConsoleMessages.replayLoaded(name, outcome.timeline.eventCount))
                if (worldId == null) {
                    logger.info(ConsoleMessages.replayStarted(name, config.replayTickIntervalTicks))
                } else {
                    notifier.notify(initiator, Messages.replayStartedInWorld(name, worldId.worldName))
                }
            }
        }
    }

    /** 読み込み成功後に専用ワールドを作成し、発行者を移動させる。 */
    private fun prepareWorld(id: ReplayWorldId, initiator: ReplayInitiator): Boolean {
        logger.info(ConsoleMessages.replayWorldCreating(id.worldName))
        when (val created = worldGateway.create(id)) {
            is ReplayWorldResult.Success -> Unit
            is ReplayWorldResult.Failure -> {
                // 作成失敗時に delete を呼ぶと、既に存在していた他人のワールドを削除する危険がある。
                logger.warning(ConsoleMessages.replayWorldCreateFailed(id.worldName, created.reason))
                notifier.notify(initiator, Messages.replayWorldCreationFailed())
                status = ReplayServiceStatus.FAILED
                fileName = null
                        pendingInitiator = ReplayInitiator.CONSOLE
                return false
            }
        }
        logger.info(ConsoleMessages.replayWorldCreated(id.worldName))

        val participants = initiator.playerId?.let(::listOf) ?: emptyList()
        when (val entered = worldGateway.enter(id, participants)) {
            is ReplayWorldResult.Success -> Unit
            is ReplayWorldResult.Failure -> {
                logger.warning(ConsoleMessages.replayWorldEnterFailed(id.worldName, entered.reason))
                notifier.notify(initiator, Messages.replayWorldEnterFailed())
                when (val deleted = worldGateway.delete(id)) {
                    is ReplayWorldResult.Success -> Unit
                    is ReplayWorldResult.Failure -> {
                        logger.warning(ConsoleMessages.replayWorldDeleteFailed(id.worldName, deleted.reason))
                        notifier.notify(initiator, Messages.replayWorldCleanupFailed())
                    }
                }
                status = ReplayServiceStatus.FAILED
                fileName = null
                        pendingInitiator = ReplayInitiator.CONSOLE
                return false
            }
        }

        activeWorld = ReplayWorldState(id, participants)
        logger.info(ConsoleMessages.replayWorldEntered(id.worldName, participants.size))
        return true
    }

    /** 現在の専用ワールドから退出し、削除する。失敗しても次の掃除は続行する。 */
    private fun cleanupWorld(): Boolean {
        val world = activeWorld ?: return true
        activeWorld = null
        var success = true

        when (val reset = playbackTarget.reset(world.id)) {
            is ReplayPlaybackResult.Success -> logger.info(
                ConsoleMessages.replayPlaybackReset(world.id.worldName, reset.appliedCount),
            )
            is ReplayPlaybackResult.Failure -> {
                logger.warning(ConsoleMessages.replayPlaybackResetFailed(reset.reason))
                success = false
            }
        }

        when (val exited = worldGateway.exit(world.id)) {
            is ReplayWorldResult.Success -> logger.info(ConsoleMessages.replayWorldExited(world.id.worldName))
            is ReplayWorldResult.Failure -> {
                logger.warning(ConsoleMessages.replayWorldExitFailed(world.id.worldName, exited.reason))
                success = false
            }
        }

        when (val deleted = worldGateway.delete(world.id)) {
            is ReplayWorldResult.Success -> logger.info(ConsoleMessages.replayWorldDeleted(world.id.worldName))
            is ReplayWorldResult.Failure -> {
                logger.warning(ConsoleMessages.replayWorldDeleteFailed(world.id.worldName, deleted.reason))
                success = false
            }
        }

        if (!success) {
            notifier.notify(pendingInitiator, Messages.replayWorldCleanupFailed())
            status = ReplayServiceStatus.FAILED
        }
        return success
    }

    private fun resume(config: ServerReplayConfig): ReplayActionResult {
        val active = runner ?: return ReplayActionResult.Failure(Messages.replayNotLoaded())
        if (status != ReplayServiceStatus.PAUSED || active.state != ReplayState.PAUSED) {
            return ReplayActionResult.Failure(Messages.replayNotPlaying())
        }

        try {
            active.start()
        } catch (e: IllegalStateException) {
            return ReplayActionResult.Failure(Messages.replayResumeFailed())
        }
        status = ReplayServiceStatus.PLAYING
        val scheduleFailure = scheduleTick(active, config)
        if (scheduleFailure != null) {
            notifier.notify(pendingInitiator, Messages.replayFailed(scheduleFailure))
            return ReplayActionResult.Failure(Messages.replayFailed(scheduleFailure))
        }
        logger.info(ConsoleMessages.replayResumed())
        return ReplayActionResult.Success(Messages.replayResumed())
    }

    /** タスク登録に成功すれば null、失敗すれば日本語の理由を返す。 */
    private fun scheduleTick(active: ReplayRunner, config: ServerReplayConfig): String? {
        val currentGeneration = generation
        return try {
            tickTask = scheduler.runRepeatingOnMain(Runnable {
                if (currentGeneration != generation) return@Runnable
                try {
                    active.tick()
                    if (active.state == ReplayState.ENDED && status != ReplayServiceStatus.FAILED) {
                        cancelTickTask()
                        val cleaned = cleanupWorld()
                        status = if (cleaned) ReplayServiceStatus.ENDED else ReplayServiceStatus.FAILED
                        logger.info(ConsoleMessages.replayTaskStopped())
                    }
                } catch (e: Exception) {
                    cancelTickTask()
                    cleanupWorld()
                    status = ReplayServiceStatus.FAILED
                    logger.warning(ConsoleMessages.replayFailed(e.message ?: ConsoleMessages.replayReadReason()))
                }
            }, config.replayTickIntervalTicks.toLong())
            logger.info(ConsoleMessages.replayTaskStarted(config.replayTickIntervalTicks))
            null
        } catch (e: Exception) {
            val reason = ConsoleMessages.replayTaskStartFailed(
                e.message ?: ConsoleMessages.replayReadReason(),
            )
            cleanupWorld()
            status = ReplayServiceStatus.FAILED
            logger.warning(reason)
            reason
        }
    }

    /** フレームを表示する前に、専用ワールドが有効ならブロック変更を適用する。 */
    private fun handleFrame(frame: ReplayFrame, state: ReplayProjectedState?) {
        val world = activeWorld?.id
        if (world != null && !applyPlayback(world, state, frame.events)) {
            failPlayback()
            return
        }
        sink(frame, state)
    }

    /** seek 時は古い適用状態を破棄してから、移動先の状態を適用する。 */
    private fun resetAndApplyPlayback(world: ReplayWorldId, state: ReplayProjectedState?): Boolean {
        when (val reset = playbackTarget.reset(world)) {
            is ReplayPlaybackResult.Success -> Unit
            is ReplayPlaybackResult.Failure -> {
                logger.warning(ConsoleMessages.replayPlaybackResetFailed(reset.reason))
                return false
            }
        }
        // seek は過去のチャットを再表示しないため events を渡さない。
        return applyPlayback(world, state, emptyList())
    }

    /** 投影状態とフレーム内のチャットを検証し、専用ワールドへ適用する。失敗時は 1 件も適用しない。 */
    private fun applyPlayback(
        world: ReplayWorldId,
        state: ReplayProjectedState?,
        events: List<RecordingEvent>,
    ): Boolean {
        if (state == null) return true

        val changes = when (val planned = ReplayBlockPlaybackPlanner.plan(state)) {
            is ReplayBlockPlaybackPlanResult.Success -> planned.changes
            is ReplayBlockPlaybackPlanResult.Failure -> {
                logger.warning(ConsoleMessages.replayPlaybackFailed(planned.reason))
                return false
            }
        }
        val participants = activeWorld?.participants?.map { it.toString() }?.toSet().orEmpty()
        val poses = when (val planned = ReplayPlayerPlaybackPlanner.plan(state, participants)) {
            is ReplayPlayerPlaybackPlanResult.Success -> planned.poses
            is ReplayPlayerPlaybackPlanResult.Failure -> {
                logger.warning(ConsoleMessages.replayPlayerPlaybackFailed(planned.reason))
                return false
            }
        }
        val entities = when (val planned = ReplayEntityPlaybackPlanner.plan(state)) {
            is ReplayEntityPlaybackPlanResult.Success -> planned.poses
            is ReplayEntityPlaybackPlanResult.Failure -> {
                logger.warning(ConsoleMessages.replayEntityPlaybackFailed(planned.reason))
                return false
            }
        }

        val containers = when (val planned = ReplayContainerPlaybackPlanner.plan(state)) {
            is ReplayContainerPlaybackPlanResult.Success -> planned.containers
            is ReplayContainerPlaybackPlanResult.Failure -> {
                logger.warning(ConsoleMessages.replayContainerPlaybackFailed(planned.reason))
                return false
            }
        }

        val containerChanges = when (val planned = ReplayContainerChangePlaybackPlanner.plan(state)) {
            is ReplayContainerChangePlaybackPlanResult.Success -> planned.changes
            is ReplayContainerChangePlaybackPlanResult.Failure -> {
                logger.warning(ConsoleMessages.replayContainerChangePlaybackFailed(planned.reason))
                return false
            }
        }

        val signs = when (val planned = ReplaySignPlaybackPlanner.plan(state)) {
            is ReplaySignPlaybackPlanResult.Success -> planned.signs
            is ReplaySignPlaybackPlanResult.Failure -> {
                logger.warning(ConsoleMessages.replaySignPlaybackFailed(planned.reason))
                return false
            }
        }

        val chats = when (val planned = ReplayChatPlaybackPlanner.plan(events, state.world)) {
            is ReplayChatPlaybackPlanResult.Success -> planned.messages
            is ReplayChatPlaybackPlanResult.Failure -> {
                logger.warning(ConsoleMessages.replayChatPlaybackFailed(planned.reason))
                return false
            }
        }

        when (val applied = playbackTarget.apply(world, changes)) {
            is ReplayPlaybackResult.Success -> {
                logger.info(
                    ConsoleMessages.replayPlaybackApplied(world.worldName, applied.appliedCount),
                )
            }
            is ReplayPlaybackResult.Failure -> {
                logger.warning(ConsoleMessages.replayPlaybackFailed(applied.reason))
                return false
            }
        }

        when (val applied = playbackTarget.applyContainers(world, containers)) {
            is ReplayPlaybackResult.Success -> {
                if (applied.appliedCount > 0) {
                    logger.info(
                        ConsoleMessages.replayContainerPlaybackApplied(world.worldName, applied.appliedCount),
                    )
                }
            }
            is ReplayPlaybackResult.Failure -> {
                logger.warning(ConsoleMessages.replayContainerPlaybackFailed(applied.reason))
                return false
            }
        }

        when (val applied = playbackTarget.applyContainerChanges(world, containerChanges)) {
            is ReplayPlaybackResult.Success -> {
                if (applied.appliedCount > 0) {
                    logger.info(
                        ConsoleMessages.replayContainerChangePlaybackApplied(
                            world.worldName,
                            applied.appliedCount,
                        ),
                    )
                }
            }
            is ReplayPlaybackResult.Failure -> {
                logger.warning(ConsoleMessages.replayContainerChangePlaybackFailed(applied.reason))
                return false
            }
        }

        when (val applied = playbackTarget.applySigns(world, signs)) {
            is ReplayPlaybackResult.Success -> {
                if (applied.appliedCount > 0) {
                    logger.info(
                        ConsoleMessages.replaySignPlaybackApplied(world.worldName, applied.appliedCount),
                    )
                }
            }
            is ReplayPlaybackResult.Failure -> {
                logger.warning(ConsoleMessages.replaySignPlaybackFailed(applied.reason))
                return false
            }
        }

        when (val applied = playbackTarget.applyPlayers(world, poses)) {
            is ReplayPlaybackResult.Success -> {
                logger.info(
                    ConsoleMessages.replayPlayerPlaybackApplied(world.worldName, applied.appliedCount),
                )
            }
            is ReplayPlaybackResult.Failure -> {
                logger.warning(ConsoleMessages.replayPlayerPlaybackFailed(applied.reason))
                return false
            }
        }

        when (val applied = playbackTarget.applyEntities(world, entities)) {
            is ReplayPlaybackResult.Success -> {
                logger.info(
                    ConsoleMessages.replayEntityPlaybackApplied(world.worldName, applied.appliedCount),
                )
            }
            is ReplayPlaybackResult.Failure -> {
                logger.warning(ConsoleMessages.replayEntityPlaybackFailed(applied.reason))
                return false
            }
        }

        when (val applied = playbackTarget.applyChat(world, chats)) {
            is ReplayPlaybackResult.Success -> {
                if (applied.appliedCount > 0) {
                    logger.info(
                        ConsoleMessages.replayChatPlaybackApplied(world.worldName, applied.appliedCount),
                    )
                }
                return true
            }
            is ReplayPlaybackResult.Failure -> {
                logger.warning(ConsoleMessages.replayChatPlaybackFailed(applied.reason))
                return false
            }
        }
    }

    /** ブロック再生の失敗を fail closed で処理する。 */
    private fun failPlayback(): ReplayActionResult {
        cancelTickTask()
        val cleaned = cleanupWorld()
        status = ReplayServiceStatus.FAILED
        if (cleaned) {
            notifier.notify(pendingInitiator, Messages.replayPlaybackFailed())
        }
        return ReplayActionResult.Failure(Messages.replayPlaybackFailed())
    }

    private fun failImmediately(playerMessage: String, consoleReason: String, name: String): ReplayActionResult {
        status = ReplayServiceStatus.FAILED
        fileName = null
        pendingInitiator = ReplayInitiator.CONSOLE
        logger.warning(ConsoleMessages.replayLoadFailed(name, consoleReason))
        return ReplayActionResult.Failure(playerMessage)
    }

    private fun cancelTickTask() {
        tickTask?.cancel()
        tickTask = null
    }

    private fun cancelTasks() {
        loadTask?.cancel()
        completionTask?.cancel()
        cancelTickTask()
        loadTask = null
        completionTask = null
    }

    private fun stopInternal(): Boolean {
        cancelTasks()
        generation++
        val cleaned = cleanupWorld()
        runner = null
        fileName = null
        pendingInitiator = ReplayInitiator.CONSOLE
        status = when {
            !cleaned -> ReplayServiceStatus.FAILED
            enabled() -> ReplayServiceStatus.IDLE
            else -> ReplayServiceStatus.DISABLED
        }
        return cleaned
    }

    private fun elapsedMillis(): Long =
        TimeUnit.NANOSECONDS.toMillis(runner?.elapsedNanos() ?: 0L)

    private companion object {
        const val MIB_BYTES = 1024L * 1024L
        const val MILLIS_TO_NANOS = 1_000_000L
    }
}
