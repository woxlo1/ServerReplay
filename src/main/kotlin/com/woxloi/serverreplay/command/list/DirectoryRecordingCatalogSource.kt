package com.woxloi.serverreplay.command.list

import com.woxloi.serverreplay.recording.catalog.RecordingCatalog
import com.woxloi.serverreplay.recording.catalog.RecordingCatalogResult
import java.nio.file.Path

/** プラグインが管理する記録ディレクトリを一覧する境界。 */
class DirectoryRecordingCatalogSource(private val recordsDirectory: Path) : RecordingCatalogSource {

    override fun list(serverId: String?): RecordingCatalogResult = RecordingCatalog.list(recordsDirectory, serverId)
}
