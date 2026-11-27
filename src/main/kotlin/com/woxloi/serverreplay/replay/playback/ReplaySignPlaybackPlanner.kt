package com.woxloi.serverreplay.replay.playback

import com.woxloi.serverreplay.replay.model.ReplayBlockPosition
import com.woxloi.serverreplay.replay.model.ReplayProjectedState
import com.woxloi.serverreplay.replay.model.ReplaySignState
import com.woxloi.serverreplay.core.message.ConsoleMessages
import com.woxloi.serverreplay.recording.snapshot.SignSnapshot
import com.woxloi.serverreplay.recording.snapshot.TerrainBlockSnapshot

/** 看板再生計画の結果。1 件でも不正なら Failure になり、1 件も適用しない。 */
sealed class ReplaySignPlaybackPlanResult {
    data class Success(val signs: List<ReplaySignState>) : ReplaySignPlaybackPlanResult()
    data class Failure(val reason: String) : ReplaySignPlaybackPlanResult()
}

/**
 * 投影状態の初期看板を Bukkit へ渡す前に検証する server-free 処理。
 *
 * 座標、種別、行数、行テキスト、重複座標、総行数を検証し、
 * 1 件でも不正なら看板一覧全体を失敗とする。
 */
object ReplaySignPlaybackPlanner {

    fun plan(state: ReplayProjectedState): ReplaySignPlaybackPlanResult {
        val signs = state.initialSigns
        if (signs.size > SignSnapshot.MAX_PER_SNAPSHOT) {
            return ReplaySignPlaybackPlanResult.Failure(
                ConsoleMessages.replaySignTooMany(signs.size, SignSnapshot.MAX_PER_SNAPSHOT),
            )
        }

        val positions = HashSet<ReplayBlockPosition>()
        var totalLines = 0
        for (sign in signs) {
            if (!isValidCoordinate(sign.position)) {
                return ReplaySignPlaybackPlanResult.Failure(
                    ConsoleMessages.replaySignPositionInvalid(
                        sign.position.x,
                        sign.position.y,
                        sign.position.z,
                    ),
                )
            }
            if (!isValidType(sign.type)) {
                return ReplaySignPlaybackPlanResult.Failure(
                    ConsoleMessages.replaySignTypeInvalid(sign.type),
                )
            }
            if (!positions.add(sign.position)) {
                return ReplaySignPlaybackPlanResult.Failure(
                    ConsoleMessages.replaySignPositionInvalid(
                        sign.position.x,
                        sign.position.y,
                        sign.position.z,
                    ),
                )
            }
            sign.lines.forEachIndexed { index, line ->
                if (line.length > SignSnapshot.MAX_LINE_LENGTH || line.any { it.isISOControl() }) {
                    return ReplaySignPlaybackPlanResult.Failure(
                        ConsoleMessages.replaySignLineInvalid(index + 1),
                    )
                }
            }
            totalLines += sign.lines.size
            if (totalLines > SignSnapshot.MAX_TOTAL_LINES) {
                return ReplaySignPlaybackPlanResult.Failure(
                    ConsoleMessages.replaySignLinesTooMany(totalLines, SignSnapshot.MAX_TOTAL_LINES),
                )
            }
        }
        return ReplaySignPlaybackPlanResult.Success(signs.map { it.copy(lines = it.lines.toList()) })
    }

    fun isValidCoordinate(position: ReplayBlockPosition): Boolean =
        position.x in ReplayBlockPlaybackPlanner.MIN_COORDINATE..ReplayBlockPlaybackPlanner.MAX_COORDINATE &&
            position.z in ReplayBlockPlaybackPlanner.MIN_COORDINATE..ReplayBlockPlaybackPlanner.MAX_COORDINATE &&
            position.y in ReplayBlockPlaybackPlanner.MIN_BLOCK_Y..ReplayBlockPlaybackPlanner.MAX_BLOCK_Y

    fun isValidType(value: String): Boolean =
        value.length in 1..TerrainBlockSnapshot.MAX_TYPE_LENGTH && TYPE_PATTERN.matches(value)

    private val TYPE_PATTERN = Regex("^[A-Z][A-Z0-9_]*$")
}
