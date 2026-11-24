package com.woxloi.serverreplay.recording.format

import java.io.IOException

/** 記録ファイルの形式不正、破損、バージョン不一致を表す。 */
class RecordingFormatException(message: String, cause: Throwable? = null) : IOException(message, cause)
