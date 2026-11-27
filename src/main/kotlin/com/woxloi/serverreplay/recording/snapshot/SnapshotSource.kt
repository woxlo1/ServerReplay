package com.woxloi.serverreplay.recording.snapshot

import com.woxloi.serverreplay.recording.session.RecordingSnapshot

/**
 * スナップショットの取得元。
 *
 * 実装は main スレッドから呼び出し、Bukkit のライブオブジェクトを
 * [RecordingSnapshot] へ変換して返す。取得できない場合は null を返す。
 */
fun interface SnapshotSource {
    fun capture(): RecordingSnapshot?
}
