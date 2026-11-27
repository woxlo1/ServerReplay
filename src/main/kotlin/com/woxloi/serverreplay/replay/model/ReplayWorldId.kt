package com.woxloi.serverreplay.replay.model

import com.woxloi.serverreplay.recording.format.RecordingFormat
import java.util.Locale

/** ワールド ID の生成結果。失敗時には日本語の理由を保持する。 */
sealed class ReplayWorldIdResult {
    data class Success(val id: ReplayWorldId) : ReplayWorldIdResult()

    data class Failure(val reason: String) : ReplayWorldIdResult()
}

/**
 * リプレイファイル名から導出する専用ワールド ID。
 *
 * 利用者入力をそのままワールド名に使わず、安全な識別子だけを許可する。
 * 大文字は小文字へ正規化するが、長すぎる名前は黙って切り詰めず拒否する。
 */
class ReplayWorldId private constructor(val value: String) {

    /** Multiverse-Core へ渡すワールド名。 */
    val worldName: String get() = "replay_${value}_world"

    override fun equals(other: Any?): Boolean = other is ReplayWorldId && value == other.value

    override fun hashCode(): Int = value.hashCode()

    override fun toString(): String = worldName

    companion object {
        private val FILE_NAME_PATTERN = Regex(
            "^([A-Za-z0-9_-]+)" + Regex.escape(RecordingFormat.EXTENSION) + "$",
        )
        private val ID_PATTERN = Regex("[a-z0-9_-]{1,32}")
        private const val INVALID_REASON =
            "ワールド名は英数字、'-'、'_' のみ使用でき、32 文字以内でなければなりません。"

        fun fromFileName(fileName: String): ReplayWorldIdResult {
            val raw = FILE_NAME_PATTERN.matchEntire(fileName)?.groupValues?.get(1)
                ?: return ReplayWorldIdResult.Failure(INVALID_REASON)
            val normalized = raw.lowercase(Locale.ROOT)
            if (!ID_PATTERN.matches(normalized)) {
                return ReplayWorldIdResult.Failure(INVALID_REASON)
            }
            return ReplayWorldIdResult.Success(ReplayWorldId(normalized))
        }
    }
}
