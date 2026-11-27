package com.woxloi.serverreplay.command.list

import com.woxloi.serverreplay.recording.catalog.RecordingCatalogResult

/** `/sr list` が参照する記録一覧の境界。Bukkit 非依存。 */
interface RecordingCatalogSource {
    fun list(serverId: String?): RecordingCatalogResult
}
