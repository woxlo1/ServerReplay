package com.woxloi.serverreplay.command.export

import com.woxloi.serverreplay.camera.export.ReplayCinematicScript
import com.woxloi.serverreplay.camera.export.ReplayExportResult

/** シネマティック文書の書き込み先を表す境界。 */
interface CinematicExportTarget {

    /** 指定ファイル名へ文書を書き出す。理由は結果型で返す。 */
    fun export(script: ReplayCinematicScript, fileName: String): ReplayExportResult
}
