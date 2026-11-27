package com.woxloi.serverreplay.replay.file

import com.woxloi.serverreplay.recording.format.RecordingFormatException
import com.woxloi.serverreplay.recording.format.RecordingFileReader
import java.io.InputStream

/**
 * バイナリ形式 v1 の記録ファイルから再生タイムラインを読み込む。
 *
 * パスやファイル名は受け取らず、呼び出し側が開いたストリームだけを扱う。
 * 形式不正や破損は [RecordingFileReader] の `RecordingFormatException` として伝播する。
 */
object ReplayFileLoader {

    /** ストリームを末尾まで読み込み、再生タイムラインを返す。 */
    fun load(input: InputStream): ReplayTimeline =
        ReplayTimeline.from(RecordingFileReader.read(input))
}
