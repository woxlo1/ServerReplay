package com.woxloi.serverreplay.api

/** カスタムイベント記録の結果。内部例外の本文は含めない。 */
enum class CustomEventStatus {
    /** 記録へ受け入れられた。 */
    ACCEPTED,

    /** 容量超過などで破棄された。 */
    DROPPED,

    /** 記録セッションが利用できない。 */
    UNAVAILABLE,

    /** 入力が検証に失敗した。 */
    REJECTED,
}

/** 拒否理由の公開コード。 */
enum class CustomEventRejection {
    INVALID_PLUGIN_ID,
    INVALID_EVENT_TYPE,
    INVALID_WORLD,
    INVALID_FIELDS,
}

/** 記録結果の不変な確認応答。 */
data class CustomEventAck(
    val status: CustomEventStatus,
    val rejection: CustomEventRejection? = null,
    val sequence: Long? = null,
) {

    init {
        require(status != CustomEventStatus.REJECTED || rejection != null) {
            "拒否には理由が必要です。"
        }
        require(status == CustomEventStatus.REJECTED || rejection == null) {
            "拒否以外に理由は付けられません。"
        }
        require(status == CustomEventStatus.ACCEPTED || sequence == null) {
            "受け入れた場合以外に連番は付けられません。"
        }
    }

    companion object {
        @JvmStatic
        fun accepted(sequence: Long): CustomEventAck =
            CustomEventAck(CustomEventStatus.ACCEPTED, sequence = sequence)

        @JvmStatic
        fun rejected(rejection: CustomEventRejection): CustomEventAck =
            CustomEventAck(CustomEventStatus.REJECTED, rejection = rejection)

        @JvmStatic
        fun unavailable(): CustomEventAck = CustomEventAck(CustomEventStatus.UNAVAILABLE)

        @JvmStatic
        fun dropped(): CustomEventAck = CustomEventAck(CustomEventStatus.DROPPED)
    }
}
