package com.woxloi.serverreplay.camera.export

import java.nio.file.Path

/** エクスポートの完了結果。例外本文は利用者へ渡さない。 */
sealed class ReplayExportResult {
    data class Success(val path: Path) : ReplayExportResult()

    data class Failure(val reason: String) : ReplayExportResult()
}
