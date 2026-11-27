package com.woxloi.serverreplay.command.export

import com.woxloi.serverreplay.camera.export.ReplayCinematicExporter
import com.woxloi.serverreplay.camera.export.ReplayCinematicScript
import com.woxloi.serverreplay.camera.export.ReplayExportResult
import java.nio.file.Path

/** 記録ディレクトリ配下へシネマティック文書を書き出す [CinematicExportTarget]。 */
class ReplayFileCinematicExportTarget(private val recordsDirectory: Path) : CinematicExportTarget {

    override fun export(script: ReplayCinematicScript, fileName: String): ReplayExportResult =
        ReplayCinematicExporter.export(script, recordsDirectory, fileName)
}
