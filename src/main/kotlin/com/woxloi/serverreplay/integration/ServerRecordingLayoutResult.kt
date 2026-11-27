package com.woxloi.serverreplay.integration

import java.nio.file.Path

/** サーバー別記録パスの解決結果。 */
sealed class ServerRecordingLayoutResult {

    /** サーバーID配下のディレクトリと、解決済みの記録ファイル。 */
    data class Success(val directory: Path, val recording: Path) : ServerRecordingLayoutResult()

    /** サーバー ID が固定形式ではない。 */
    object InvalidServerId : ServerRecordingLayoutResult()

    /** 記録ファイル名が固定形式ではない。 */
    object InvalidFileName : ServerRecordingLayoutResult()

    /** 解決先が記録ルート配下ではない。 */
    object OutsideRoot : ServerRecordingLayoutResult()

    /** ファイルシステムの解決に失敗した。内部例外の内容は保持しない。 */
    object IoError : ServerRecordingLayoutResult()
}
