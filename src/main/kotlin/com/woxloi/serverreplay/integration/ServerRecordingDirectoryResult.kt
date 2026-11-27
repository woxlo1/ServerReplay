package com.woxloi.serverreplay.integration

import java.nio.file.Path

/** サーバー別記録ディレクトリの解決結果。 */
sealed class ServerRecordingDirectoryResult {

    /** 検証済みのサーバーディレクトリ。 */
    data class Success(val directory: Path) : ServerRecordingDirectoryResult()

    /** サーバー ID が固定形式ではない。 */
    object InvalidServerId : ServerRecordingDirectoryResult()

    /** 解決先が記録ルート配下ではない。 */
    object OutsideRoot : ServerRecordingDirectoryResult()

    /** ファイルシステムの解決に失敗した。内部例外の内容は保持しない。 */
    object IoError : ServerRecordingDirectoryResult()
}
