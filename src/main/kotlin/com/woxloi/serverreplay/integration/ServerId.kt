package com.woxloi.serverreplay.integration

/** サーバー ID の固定値。パス区切りを許さない。 */
object ServerIdentityLimits {

    /** 最大長。 */
    const val MAX_LENGTH = 64

    /** 許容する ID 形式。 */
    val ID_PATTERN = Regex("[A-Za-z0-9_-]{1,$MAX_LENGTH}")
}

/** 検証済みのサーバー ID。生成時に固定形式だけを受け付ける。 */
data class ServerId private constructor(val value: String) {

    companion object {

        /** 生文字列を検証し、理由コードで結果を返す。 */
        fun parse(raw: String): ServerIdResult = if (ServerIdentityLimits.ID_PATTERN.matches(raw)) {
            ServerIdResult.Valid(ServerId(raw))
        } else {
            ServerIdResult.Invalid
        }
    }
}

/** サーバー ID の検証結果。 */
sealed class ServerIdResult {

    /** 固定形式に適合した ID。 */
    data class Valid(val id: ServerId) : ServerIdResult()

    /** 固定形式に適合しない ID。 */
    object Invalid : ServerIdResult()
}
