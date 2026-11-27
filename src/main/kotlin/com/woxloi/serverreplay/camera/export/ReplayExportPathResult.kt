package com.woxloi.serverreplay.camera.export

import java.nio.file.Path

/** エクスポート先パスの解決結果。 */
sealed class ReplayExportPathResult {
    data class Success(val path: Path) : ReplayExportPathResult()

    data class Failure(val reason: String) : ReplayExportPathResult()
}
