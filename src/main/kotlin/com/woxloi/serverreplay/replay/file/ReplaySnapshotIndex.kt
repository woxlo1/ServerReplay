package com.woxloi.serverreplay.replay.file

import com.woxloi.serverreplay.replay.model.ReplaySnapshotEntry
import com.woxloi.serverreplay.recording.session.RecordingSnapshot
import com.woxloi.serverreplay.recording.snapshot.SnapshotRecorder

/**
 * タイムライン上のスナップショットを時刻順に保持する不変な索引。
 *
 * 指定時刻以前で最後に記録されたスナップショットを二分探索で返す。
 * スケジューラや Bukkit API に依存しない。
 */
class ReplaySnapshotIndex(entries: List<ReplaySnapshotEntry>) {

    /** 時刻順に並んだスナップショット 1 件ごとのエントリ。 */
    val entries: List<ReplaySnapshotEntry> = entries.toList()

    /** 索引に含まれるスナップショット数。 */
    val size: Int
        get() = entries.size

    init {
        for (index in 1 until this.entries.size) {
            val previous = this.entries[index - 1]
            val current = this.entries[index]
            val ordered = current.elapsedNanos > previous.elapsedNanos ||
                (current.elapsedNanos == previous.elapsedNanos && current.sequence > previous.sequence)
            require(ordered) {
                "スナップショットの順序が不正です: ${previous.sequence} -> ${current.sequence}"
            }
        }
    }

    /**
     * 指定時刻以前で最後のスナップショットを返す。
     *
     * 先頭スナップショットより前、または索引が空の場合は null。
     */
    fun snapshotAt(elapsedNanos: Long): RecordingSnapshot? {
        require(elapsedNanos >= 0) { "再生時刻は 0 以上でなければなりません。" }

        var low = 0
        var high = entries.lastIndex
        var found = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (entries[mid].elapsedNanos <= elapsedNanos) {
                found = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return if (found < 0) null else entries[found].snapshot
    }

    companion object {

        /** タイムラインから `SNAPSHOT` イベントだけを抽出して索引を生成する。 */
        fun from(timeline: ReplayTimeline): ReplaySnapshotIndex {
            val entries = ArrayList<ReplaySnapshotEntry>()
            timeline.events.forEach { event ->
                if (event.type != SnapshotRecorder.TYPE_SNAPSHOT) return@forEach

                val decoded = try {
                    RecordingSnapshot.fromFields(event.world, event.fields)
                } catch (e: IllegalArgumentException) {
                    throw IllegalArgumentException(
                        "スナップショットを復元できません: 連番 ${event.sequence}, ${e.message}",
                        e,
                    )
                }
                val snapshot = decoded
                    ?: throw IllegalArgumentException(
                        "スナップショットの必須情報が不足しています: 連番 ${event.sequence}",
                    )
                entries.add(ReplaySnapshotEntry(timeline.relativeNanos(event), event.sequence, snapshot))
            }
            return ReplaySnapshotIndex(entries)
        }
    }
}
