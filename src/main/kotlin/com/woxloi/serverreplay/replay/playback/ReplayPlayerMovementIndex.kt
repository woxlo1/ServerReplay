package com.woxloi.serverreplay.replay.playback

import com.woxloi.serverreplay.recording.movement.PlayerMovementLimits
import com.woxloi.serverreplay.recording.session.EventRecorder
import com.woxloi.serverreplay.recording.session.RecordingEvent
import com.woxloi.serverreplay.replay.file.ReplayTimeline
import com.woxloi.serverreplay.replay.model.ReplayPlayerMovementSample
import com.woxloi.serverreplay.replay.model.ReplayPlayerPose

/**
 * タイムラインから検証済みのプレイヤー移動サンプルだけを集めた server-free な索引。
 *
 * 不正なサンプルは再生全体を失敗させず、索引へ入れない。保持数はプレイヤー単位と全体の両方で上限を設け、
 * 古いサンプルから順に破棄する。補間は直前サンプルと直後サンプルのみを使い、
 * タイムライン開始からの経過時刻だけで決まる。
 */
class ReplayPlayerMovementIndex private constructor(
    private val samplesByUuid: Map<String, List<ReplayPlayerMovementSample>>,
    val validEventCount: Int,
    val rejectedEventCount: Int,
    val trimmedEventCount: Int,
) {

    val sampleCount: Int
        get() = samplesByUuid.values.sumOf { it.size }

    /**
     * [elapsedNanos] 時点の姿勢を返す。
     *
     * [minimumElapsedNanos] より前のサンプルは、直近スナップショットより古いため使わない。
     * [fallback] はスナップショットと通常イベントから導いた姿勢で、サンプルが無い場合の基点になる。
     */
    fun posesAt(
        elapsedNanos: Long,
        minimumElapsedNanos: Long,
        world: String,
        playerNames: Set<String>,
        fallback: Map<String, ReplayPlayerPose>,
    ): Map<String, ReplayPlayerPose> {
        require(elapsedNanos >= 0) { "再生時刻は 0 以上でなければなりません。" }
        require(minimumElapsedNanos >= 0) { "スナップショット時刻は 0 以上でなければなりません。" }

        val result = LinkedHashMap<String, ReplayPlayerPose>()
        fallback.forEach { (uuid, previous) ->
            val samples = samplesFor(uuid, world, minimumElapsedNanos)
            val pose = interpolatedOrNull(samples, elapsedNanos) ?: previous
            result[uuid] = if (pose.name == previous.name) pose else pose.copy(name = previous.name)
        }

        // スナップショット後に参加し、まだ姿勢が無いプレイヤーをサンプルから補う。
        samplesByUuid.keys.forEach { uuid ->
            if (uuid in result) return@forEach
            val samples = samplesFor(uuid, world, minimumElapsedNanos)
            val pose = interpolatedOrNull(samples, elapsedNanos) ?: return@forEach
            if (pose.name in playerNames) result[uuid] = pose
        }
        return result.toMap()
    }

    private fun samplesFor(
        uuid: String,
        world: String,
        minimumElapsedNanos: Long,
    ): List<ReplayPlayerMovementSample> =
        samplesByUuid[uuid].orEmpty().filter { sample ->
            (sample.world == null || sample.world == world) && sample.elapsedNanos >= minimumElapsedNanos
        }

    private fun interpolatedOrNull(
        samples: List<ReplayPlayerMovementSample>,
        elapsedNanos: Long,
    ): ReplayPlayerPose? {
        val before = samples.lastOrNull { it.elapsedNanos <= elapsedNanos } ?: return null
        val after = samples.firstOrNull { it.elapsedNanos > elapsedNanos }
            ?: return poseOf(before)
        val span = after.elapsedNanos - before.elapsedNanos
        if (span <= 0L) return poseOf(before)
        val ratio = (elapsedNanos - before.elapsedNanos).toFloat() / span.toFloat()
        val pose = ReplayPlayerPose(
            uuid = before.uuid,
            name = before.name,
            x = lerp(before.x, after.x, ratio),
            y = lerp(before.y, after.y, ratio),
            z = lerp(before.z, after.z, ratio),
            yaw = PlayerMovementLimits.interpolateYaw(before.yaw, after.yaw, ratio),
            pitch = lerp(before.pitch, after.pitch, ratio),
        )
        return if (isValidPose(pose)) pose else poseOf(before)
    }

    private fun poseOf(sample: ReplayPlayerMovementSample): ReplayPlayerPose = ReplayPlayerPose(
        uuid = sample.uuid,
        name = sample.name,
        x = sample.x,
        y = sample.y,
        z = sample.z,
        yaw = sample.yaw,
        pitch = sample.pitch,
    )

    private fun isValidPose(pose: ReplayPlayerPose): Boolean =
        PlayerMovementLimits.isValidCoordinate(pose.x, pose.y, pose.z) &&
            PlayerMovementLimits.isValidRotation(pose.yaw, pose.pitch)

    private fun lerp(from: Double, to: Double, ratio: Float): Double =
        from + (to - from) * ratio.toDouble()

    private fun lerp(from: Float, to: Float, ratio: Float): Float =
        from + (to - from) * ratio

    companion object {

        const val MAX_SAMPLES_PER_PLAYER = 2048
        const val MAX_TOTAL_SAMPLES = 16_384

        /** タイムラインを走査して移動索引を構築する。 */
        fun from(timeline: ReplayTimeline): ReplayPlayerMovementIndex {
            val valid = ArrayList<ReplayPlayerMovementSample>()
            var rejected = 0
            timeline.events.forEach { event ->
                if (event.type != EventRecorder.TYPE_PLAYER_MOVE) return@forEach
                val sample = parse(event, timeline)
                if (sample == null) rejected++ else valid += sample
            }

            val sorted = valid.sortedWith(
                compareBy<ReplayPlayerMovementSample> { it.elapsedNanos }.thenBy { it.sequence },
            )
            val grouped = LinkedHashMap<String, MutableList<ReplayPlayerMovementSample>>()
            sorted.forEach { sample ->
                grouped.getOrPut(sample.uuid) { ArrayList() } += sample
            }
            var keptByPlayer = LinkedHashMap<String, List<ReplayPlayerMovementSample>>()
            grouped.forEach { (uuid, samples) ->
                keptByPlayer[uuid] = samples.takeLast(MAX_SAMPLES_PER_PLAYER)
            }

            if (keptByPlayer.values.sumOf { it.size } > MAX_TOTAL_SAMPLES) {
                val latest = keptByPlayer.values
                    .flatten()
                    .sortedWith(compareBy<ReplayPlayerMovementSample> { it.elapsedNanos }.thenBy { it.sequence })
                    .takeLast(MAX_TOTAL_SAMPLES)
                val regrouped = LinkedHashMap<String, MutableList<ReplayPlayerMovementSample>>()
                latest.forEach { sample ->
                    regrouped.getOrPut(sample.uuid) { ArrayList() } += sample
                }
                keptByPlayer = LinkedHashMap()
                regrouped.forEach { (uuid, samples) -> keptByPlayer[uuid] = samples.toList() }
            }

            val keptCount = keptByPlayer.values.sumOf { it.size }
            return ReplayPlayerMovementIndex(
                samplesByUuid = keptByPlayer.mapValues { it.value.toList() },
                validEventCount = valid.size,
                rejectedEventCount = rejected,
                trimmedEventCount = valid.size - keptCount,
            )
        }

        private fun parse(
            event: RecordingEvent,
            timeline: ReplayTimeline,
        ): ReplayPlayerMovementSample? {
            val fields = event.fields
            val uuid = fields[EventRecorder.FIELD_UUID]?.let(PlayerMovementLimits::canonicalUuid) ?: return null
            val name = fields[EventRecorder.FIELD_PLAYER]
                ?.takeIf { EventRecorder.isSafeText(it, EventRecorder.MAX_NAME_LENGTH) }
                ?: return null
            val x = fields[EventRecorder.FIELD_X]?.toDoubleOrNull() ?: return null
            val y = fields[EventRecorder.FIELD_Y]?.toDoubleOrNull() ?: return null
            val z = fields[EventRecorder.FIELD_Z]?.toDoubleOrNull() ?: return null
            val rawYaw = fields[EventRecorder.FIELD_YAW]?.toFloatOrNull() ?: return null
            val pitch = fields[EventRecorder.FIELD_PITCH]?.toFloatOrNull() ?: return null
            if (!PlayerMovementLimits.isValidCoordinate(x, y, z)) return null
            if (!PlayerMovementLimits.isValidRotation(rawYaw, pitch)) return null

            val elapsed = try {
                timeline.relativeNanos(event)
            } catch (_: ArithmeticException) {
                return null
            }
            return ReplayPlayerMovementSample(
                uuid = uuid,
                name = name,
                world = event.world,
                elapsedNanos = elapsed,
                sequence = event.sequence,
                x = x,
                y = y,
                z = z,
                yaw = PlayerMovementLimits.normalizeYaw(rawYaw),
                pitch = pitch,
            )
        }
    }
}
