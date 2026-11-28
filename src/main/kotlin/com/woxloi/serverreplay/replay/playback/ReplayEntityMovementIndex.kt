package com.woxloi.serverreplay.replay.playback

import com.woxloi.serverreplay.recording.movement.EntityMovementLimits
import com.woxloi.serverreplay.recording.session.EventRecorder
import com.woxloi.serverreplay.recording.session.RecordingEvent
import com.woxloi.serverreplay.replay.file.ReplayTimeline
import com.woxloi.serverreplay.replay.model.ReplayEntityMovementSample
import com.woxloi.serverreplay.replay.model.ReplayEntityPose

/**
 * タイムラインから検証済みのエンティティ移動サンプルだけを集めた server-free な索引。
 *
 * 不正なサンプルは再生全体を失敗させず、索引へ入れない。生成・削除イベントは扱わないため、
 * 補間対象はスナップショット由来の姿勢に既に存在する UUID だけとする。
 * 補間は直前サンプルと直後サンプルのみを使い、保持数は個体単位と全体の両方で上限を設ける。
 */
class ReplayEntityMovementIndex private constructor(
    private val samplesByUuid: Map<String, List<ReplayEntityMovementSample>>,
    val validEventCount: Int,
    val rejectedEventCount: Int,
    val trimmedEventCount: Int,
) {

    val sampleCount: Int
        get() = samplesByUuid.values.sumOf { it.size }

    /**
     * [elapsedNanos] 時点の姿勢を返す。
     *
     * [minimumElapsedNanos] より前のサンプルは直近スナップショットより古いため使わない。
     * [fallback] に無い UUID は生成イベントが記録されていないため追加しない。
     */
    fun posesAt(
        elapsedNanos: Long,
        minimumElapsedNanos: Long,
        world: String,
        fallback: Map<String, ReplayEntityPose>,
    ): Map<String, ReplayEntityPose> {
        require(elapsedNanos >= 0) { "再生時刻は 0 以上でなければなりません。" }
        require(minimumElapsedNanos >= 0) { "スナップショット時刻は 0 以上でなければなりません。" }

        val result = LinkedHashMap<String, ReplayEntityPose>()
        fallback.forEach { (uuid, previous) ->
            val samples = samplesFor(uuid, world, minimumElapsedNanos)
            val interpolated = interpolatedOrNull(samples, elapsedNanos)
            result[uuid] = interpolated?.copy(uuid = uuid, type = previous.type) ?: previous
        }
        return result.toMap()
    }

    private fun samplesFor(
        uuid: String,
        world: String,
        minimumElapsedNanos: Long,
    ): List<ReplayEntityMovementSample> =
        samplesByUuid[uuid].orEmpty().filter { sample ->
            (sample.world == null || sample.world == world) && sample.elapsedNanos >= minimumElapsedNanos
        }

    private fun interpolatedOrNull(
        samples: List<ReplayEntityMovementSample>,
        elapsedNanos: Long,
    ): ReplayEntityPose? {
        val before = samples.lastOrNull { it.elapsedNanos <= elapsedNanos } ?: return null
        val after = samples.firstOrNull { it.elapsedNanos > elapsedNanos }
            ?: return poseOf(before)
        val span = after.elapsedNanos - before.elapsedNanos
        if (span <= 0L) return poseOf(before)
        val ratio = (elapsedNanos - before.elapsedNanos).toFloat() / span.toFloat()
        val pose = ReplayEntityPose(
            uuid = before.uuid,
            type = before.type,
            x = lerp(before.x, after.x, ratio),
            y = lerp(before.y, after.y, ratio),
            z = lerp(before.z, after.z, ratio),
            yaw = EntityMovementLimits.interpolateYaw(before.yaw, after.yaw, ratio),
            pitch = lerp(before.pitch, after.pitch, ratio),
        )
        return if (isValidPose(pose)) pose else poseOf(before)
    }

    private fun poseOf(sample: ReplayEntityMovementSample): ReplayEntityPose = ReplayEntityPose(
        uuid = sample.uuid,
        type = sample.type,
        x = sample.x,
        y = sample.y,
        z = sample.z,
        yaw = sample.yaw,
        pitch = sample.pitch,
    )

    private fun isValidPose(pose: ReplayEntityPose): Boolean =
        EntityMovementLimits.isValidCoordinate(pose.x, pose.y, pose.z) &&
            EntityMovementLimits.isValidRotation(pose.yaw, pose.pitch)

    private fun lerp(from: Double, to: Double, ratio: Float): Double =
        from + (to - from) * ratio.toDouble()

    private fun lerp(from: Float, to: Float, ratio: Float): Float =
        from + (to - from) * ratio

    companion object {

        const val MAX_SAMPLES_PER_ENTITY = 1024
        const val MAX_TOTAL_SAMPLES = 8192

        /** タイムラインを走査してエンティティ移動索引を構築する。 */
        fun from(timeline: ReplayTimeline): ReplayEntityMovementIndex {
            val valid = ArrayList<ReplayEntityMovementSample>()
            var rejected = 0
            timeline.events.forEach { event ->
                if (event.type != EventRecorder.TYPE_ENTITY_MOVE) return@forEach
                val sample = parse(event, timeline)
                if (sample == null) rejected++ else valid += sample
            }

            val sorted = valid.sortedWith(
                compareBy<ReplayEntityMovementSample> { it.elapsedNanos }.thenBy { it.sequence },
            )
            val grouped = LinkedHashMap<String, MutableList<ReplayEntityMovementSample>>()
            sorted.forEach { sample ->
                grouped.getOrPut(sample.uuid) { ArrayList() } += sample
            }
            var keptByUuid = LinkedHashMap<String, List<ReplayEntityMovementSample>>()
            grouped.forEach { (uuid, samples) ->
                keptByUuid[uuid] = samples.takeLast(MAX_SAMPLES_PER_ENTITY)
            }

            if (keptByUuid.values.sumOf { it.size } > MAX_TOTAL_SAMPLES) {
                val latest = keptByUuid.values
                    .flatten()
                    .sortedWith(compareBy<ReplayEntityMovementSample> { it.elapsedNanos }.thenBy { it.sequence })
                    .takeLast(MAX_TOTAL_SAMPLES)
                val regrouped = LinkedHashMap<String, MutableList<ReplayEntityMovementSample>>()
                latest.forEach { sample ->
                    regrouped.getOrPut(sample.uuid) { ArrayList() } += sample
                }
                keptByUuid = LinkedHashMap()
                regrouped.forEach { (uuid, samples) -> keptByUuid[uuid] = samples.toList() }
            }

            val keptCount = keptByUuid.values.sumOf { it.size }
            return ReplayEntityMovementIndex(
                samplesByUuid = keptByUuid.mapValues { it.value.toList() },
                validEventCount = valid.size,
                rejectedEventCount = rejected,
                trimmedEventCount = valid.size - keptCount,
            )
        }

        private fun parse(
            event: RecordingEvent,
            timeline: ReplayTimeline,
        ): ReplayEntityMovementSample? {
            val fields = event.fields
            val uuid = fields[EventRecorder.FIELD_UUID]?.let(EntityMovementLimits::canonicalUuid) ?: return null
            val type = fields[EventRecorder.FIELD_ENTITY_TYPE]
                ?.takeIf(EntityMovementLimits::isValidType)
                ?: return null
            val x = fields[EventRecorder.FIELD_X]?.toDoubleOrNull() ?: return null
            val y = fields[EventRecorder.FIELD_Y]?.toDoubleOrNull() ?: return null
            val z = fields[EventRecorder.FIELD_Z]?.toDoubleOrNull() ?: return null
            val rawYaw = fields[EventRecorder.FIELD_YAW]?.toFloatOrNull() ?: return null
            val pitch = fields[EventRecorder.FIELD_PITCH]?.toFloatOrNull() ?: return null
            if (!EntityMovementLimits.isValidCoordinate(x, y, z)) return null
            if (!EntityMovementLimits.isValidRotation(rawYaw, pitch)) return null

            val elapsed = try {
                timeline.relativeNanos(event)
            } catch (_: ArithmeticException) {
                return null
            }
            return ReplayEntityMovementSample(
                uuid = uuid,
                type = type,
                world = event.world,
                elapsedNanos = elapsed,
                sequence = event.sequence,
                x = x,
                y = y,
                z = z,
                yaw = EntityMovementLimits.normalizeYaw(rawYaw),
                pitch = pitch,
            )
        }
    }
}
