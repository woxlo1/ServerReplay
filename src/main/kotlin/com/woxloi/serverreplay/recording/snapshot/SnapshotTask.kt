package com.woxloi.serverreplay.recording.snapshot

import org.bukkit.scheduler.BukkitRunnable

/** 定期実行されるスナップショット取得タスク。main スレッドで動作する。 */
class SnapshotTask(
    private val source: SnapshotSource,
    private val recorder: SnapshotRecorder,
) : BukkitRunnable() {

    override fun run() {
        val snapshot = source.capture() ?: return
        recorder.capture(snapshot)
    }
}
