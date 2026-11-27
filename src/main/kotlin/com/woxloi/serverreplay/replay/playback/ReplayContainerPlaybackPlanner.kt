package com.woxloi.serverreplay.replay.playback

import com.woxloi.serverreplay.replay.model.ReplayBlockPosition
import com.woxloi.serverreplay.replay.model.ReplayContainerState
import com.woxloi.serverreplay.replay.model.ReplayProjectedState
import com.woxloi.serverreplay.core.message.ConsoleMessages
import com.woxloi.serverreplay.recording.snapshot.ContainerSnapshot
import com.woxloi.serverreplay.recording.snapshot.TerrainBlockSnapshot

/** コンテナ再生計画の結果。1 件でも不正なら Failure になり、1 件も適用しない。 */
sealed class ReplayContainerPlaybackPlanResult {
    data class Success(val containers: List<ReplayContainerState>) : ReplayContainerPlaybackPlanResult()
    data class Failure(val reason: String) : ReplayContainerPlaybackPlanResult()
}

/**
 * 投影状態の初期コンテナを Bukkit へ渡す前に検証する server-free 処理。
 *
 * 座標、種別、スロット、個数、重複、総数をすべて検証し、
 * 1 件でも不正ならコンテナ一覧全体を失敗とする。
 */
object ReplayContainerPlaybackPlanner {

    fun plan(state: ReplayProjectedState): ReplayContainerPlaybackPlanResult =
        validate(state.initialContainers)

    /**
     * 初期コンテナと操作イベントで共通の検証を行う。
     * 1 件でも不正なら一覧全体を失敗とし、呼び出し側は 1 件も適用しない。
     */
    fun validate(
        containers: List<ReplayContainerState>,
        maxContainers: Int = ContainerSnapshot.MAX_PER_SNAPSHOT,
        maxItems: Int = ContainerSnapshot.MAX_ITEMS_PER_SNAPSHOT,
    ): ReplayContainerPlaybackPlanResult {
        if (containers.size > maxContainers) {
            return ReplayContainerPlaybackPlanResult.Failure(
                ConsoleMessages.replayContainerTooMany(containers.size, maxContainers),
            )
        }

        val positions = HashSet<ReplayBlockPosition>()
        var totalItems = 0
        for (container in containers) {
            if (!isValidCoordinate(container.position)) {
                return ReplayContainerPlaybackPlanResult.Failure(
                    ConsoleMessages.replayContainerPositionInvalid(
                        container.position.x,
                        container.position.y,
                        container.position.z,
                    ),
                )
            }
            if (!isValidType(container.type)) {
                return ReplayContainerPlaybackPlanResult.Failure(
                    ConsoleMessages.replayContainerTypeInvalid(container.type),
                )
            }
            if (!positions.add(container.position)) {
                return ReplayContainerPlaybackPlanResult.Failure(
                    ConsoleMessages.replayContainerPositionInvalid(
                        container.position.x,
                        container.position.y,
                        container.position.z,
                    ),
                )
            }

            val slots = HashSet<Int>()
            for (item in container.items) {
                if (!isValidType(item.material)) {
                    return ReplayContainerPlaybackPlanResult.Failure(
                        ConsoleMessages.replayContainerItemInvalid(item.material),
                    )
                }
                if (!slots.add(item.slot)) {
                    return ReplayContainerPlaybackPlanResult.Failure(
                        ConsoleMessages.replayContainerItemInvalid(item.material),
                    )
                }
            }
            totalItems += container.items.size
            if (totalItems > maxItems) {
                return ReplayContainerPlaybackPlanResult.Failure(
                    ConsoleMessages.replayContainerItemsTooMany(totalItems, maxItems),
                )
            }
        }
        return ReplayContainerPlaybackPlanResult.Success(
            containers.map { it.copy(items = it.items.toList()) },
        )
    }

    fun isValidCoordinate(position: ReplayBlockPosition): Boolean =
        position.x in ReplayBlockPlaybackPlanner.MIN_COORDINATE..ReplayBlockPlaybackPlanner.MAX_COORDINATE &&
            position.z in ReplayBlockPlaybackPlanner.MIN_COORDINATE..ReplayBlockPlaybackPlanner.MAX_COORDINATE &&
            position.y in ReplayBlockPlaybackPlanner.MIN_BLOCK_Y..ReplayBlockPlaybackPlanner.MAX_BLOCK_Y

    fun isValidType(value: String): Boolean =
        value.length in 1..TerrainBlockSnapshot.MAX_TYPE_LENGTH && TYPE_PATTERN.matches(value)

    private val TYPE_PATTERN = Regex("^[A-Z][A-Z0-9_]*$")
}
