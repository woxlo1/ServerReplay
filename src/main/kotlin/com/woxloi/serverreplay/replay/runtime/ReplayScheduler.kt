package com.woxloi.serverreplay.replay.runtime

import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.scheduler.BukkitTask

/** キャンセル可能なタスク。service は BukkitTask を直接保持しない。 */
interface ReplayTask {
    fun cancel()
}

/**
 * 再生 service が使うスケジューラの境界。
 *
 * ファイル読み込みは非同期、完了反映と再生更新はメインスレッドで行う。
 * 実装は Bukkit 側に置き、service はスケジューラの詳細を知らない。
 */
interface ReplayScheduler {
    fun runAsync(runnable: Runnable): ReplayTask

    fun runOnMain(runnable: Runnable): ReplayTask

    fun runRepeatingOnMain(runnable: Runnable, intervalTicks: Long): ReplayTask
}

/** Bukkit スケジューラを [ReplayScheduler] へ変換する。 */
class BukkitReplayScheduler(private val plugin: JavaPlugin) : ReplayScheduler {

    override fun runAsync(runnable: Runnable): ReplayTask =
        BukkitReplayTask(plugin.server.scheduler.runTaskAsynchronously(plugin, runnable))

    override fun runOnMain(runnable: Runnable): ReplayTask =
        BukkitReplayTask(plugin.server.scheduler.runTask(plugin, runnable))

    override fun runRepeatingOnMain(runnable: Runnable, intervalTicks: Long): ReplayTask =
        BukkitReplayTask(plugin.server.scheduler.runTaskTimer(plugin, runnable, intervalTicks, intervalTicks))

    private class BukkitReplayTask(private val task: BukkitTask) : ReplayTask {
        override fun cancel() {
            if (!task.isCancelled) {
                task.cancel()
            }
        }
    }
}
