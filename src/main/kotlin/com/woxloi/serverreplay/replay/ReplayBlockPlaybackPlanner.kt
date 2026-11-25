package com.woxloi.serverreplay.replay

import com.woxloi.serverreplay.core.ConsoleMessages

/**
 * 投影済みのブロック変更を、Bukkit へ渡す前に検証・順序付けする server-free 処理。
 *
 * 1 件でも不正なら変更一覧全体を失敗とし、部分的な適用を許さない。
 */
object ReplayBlockPlaybackPlanner {

    const val MAX_CHANGES_PER_FRAME = 4096
    const val MAX_BLOCK_TYPE_LENGTH = 128
    const val MIN_COORDINATE = -30_000_000
    const val MAX_COORDINATE = 30_000_000
    const val MIN_BLOCK_Y = -64
    const val MAX_BLOCK_Y = 319

    /** [state] を変更せず、適用可能な変更の不変一覧を返す。 */
    fun plan(state: ReplayProjectedState): ReplayBlockPlaybackPlanResult {
        if (state.blockChanges.size > MAX_CHANGES_PER_FRAME) {
            return ReplayBlockPlaybackPlanResult.Failure(
                ConsoleMessages.replayBlockChangesTooMany(
                    state.blockChanges.size,
                    MAX_CHANGES_PER_FRAME,
                ),
            )
        }

        val changes = ArrayList<ReplayBlockChange>(state.blockChanges.size)
        for ((position, blockType) in state.blockChanges) {
            if (!isValidPosition(position)) {
                return ReplayBlockPlaybackPlanResult.Failure(
                    ConsoleMessages.replayBlockPositionInvalid(position.x, position.y, position.z),
                )
            }
            if (blockType != null) {
                if (blockType.isBlank()) {
                    return ReplayBlockPlaybackPlanResult.Failure(
                        ConsoleMessages.replayBlockTypeBlank(),
                    )
                }
                if (blockType.length > MAX_BLOCK_TYPE_LENGTH) {
                    return ReplayBlockPlaybackPlanResult.Failure(
                        ConsoleMessages.replayBlockTypeTooLong(MAX_BLOCK_TYPE_LENGTH),
                    )
                }
            }
            changes.add(ReplayBlockChange(position, blockType))
        }

        changes.sortWith(
            compareBy<ReplayBlockChange> { it.position.y }
                .thenBy { it.position.x }
                .thenBy { it.position.z },
        )
        return ReplayBlockPlaybackPlanResult.Success(changes.toList())
    }

    private fun isValidPosition(position: ReplayBlockPosition): Boolean =
        position.x in MIN_COORDINATE..MAX_COORDINATE &&
            position.z in MIN_COORDINATE..MAX_COORDINATE &&
            position.y in MIN_BLOCK_Y..MAX_BLOCK_Y
}
