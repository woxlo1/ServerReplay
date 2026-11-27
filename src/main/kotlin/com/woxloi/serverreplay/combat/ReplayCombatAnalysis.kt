package com.woxloi.serverreplay.combat

import com.woxloi.serverreplay.replay.file.ReplaySession

/**
 * 将来のコンバット記録契約。
 *
 * 現在の recorder はこれらの種別を発行しない。よって、この契約は将来の拡張用であり、
 * 既存の `.srr` にコンバット記録が存在するとは主張しない。
 */
object ReplayCombatEventContract {
    const val TYPE_DAMAGE = "COMBAT_DAMAGE"
    const val TYPE_DEATH = "COMBAT_DEATH"
    const val FIELD_ATTACKER = "attacker"
    const val FIELD_VICTIM = "victim"
    const val FIELD_AMOUNT = "amount"
}

/** 契約上のコンバットイベントから導いた参加者統計。 */
data class ReplayCombatParticipant(
    val player: String,
    val damageDealt: Long,
    val damageTaken: Long,
    val kills: Int,
    val deaths: Int,
) {
    init {
        require(player.isNotBlank() && player.length <= 64) {
            "コンバット参加者名が不正です。"
        }
        require(damageDealt >= 0 && damageTaken >= 0 && kills >= 0 && deaths >= 0) {
            "コンバット統計に負の値は使用できません。"
        }
    }
}

/** 契約上のコンバット統計。現在の recorder からは生成されない。 */
data class ReplayCombatSummary(
    val damageEvents: Int,
    val deathEvents: Int,
    val participants: List<ReplayCombatParticipant>,
    val invalidFields: Int,
)

/** コンバット解析結果。記録が無い場合は必ず [Unavailable] を返す。 */
sealed class ReplayCombatResult {
    data class Available(val summary: ReplayCombatSummary) : ReplayCombatResult()
    data class Unavailable(val reason: String) : ReplayCombatResult()
}

/**
 * 将来のコンバット契約だけを解釈する解析器。
 *
 * 現行の記録には対象イベントが存在しないため、通常は [ReplayCombatResult.Unavailable] となる。
 * 存在した場合も、NMS やサーバー内部ではなく記録済みの文字列フィールドだけを根拠にする。
 */
class ReplayCombatAnalyzer {

    fun analyze(session: ReplaySession): ReplayCombatResult {
        val participants = LinkedHashMap<String, MutableCombatParticipant>()
        var damageEvents = 0
        var deathEvents = 0
        var invalidFields = 0

        session.timeline.events.forEach { event ->
            when (event.type) {
                ReplayCombatEventContract.TYPE_DAMAGE -> {
                    val attacker = event.fields[ReplayCombatEventContract.FIELD_ATTACKER]
                    val victim = event.fields[ReplayCombatEventContract.FIELD_VICTIM]
                    val amount = event.fields[ReplayCombatEventContract.FIELD_AMOUNT]?.toDoubleOrNull()
                    if (isSafePlayer(attacker) && isSafePlayer(victim) &&
                        amount != null && amount.isFinite() && amount > 0.0 && amount <= MAX_DAMAGE
                    ) {
                        damageEvents++
                        val value = amount.toLong()
                        participants.getOrPut(attacker!!) { MutableCombatParticipant(attacker) }
                            .damageDealt += value
                        participants.getOrPut(victim!!) { MutableCombatParticipant(victim) }
                            .damageTaken += value
                    } else {
                        invalidFields++
                    }
                }

                ReplayCombatEventContract.TYPE_DEATH -> {
                    val attacker = event.fields[ReplayCombatEventContract.FIELD_ATTACKER]
                    val victim = event.fields[ReplayCombatEventContract.FIELD_VICTIM]
                    if (isSafePlayer(attacker) && isSafePlayer(victim)) {
                        deathEvents++
                        participants.getOrPut(attacker!!) { MutableCombatParticipant(attacker) }.kills++
                        participants.getOrPut(victim!!) { MutableCombatParticipant(victim) }.deaths++
                    } else {
                        invalidFields++
                    }
                }

                else -> Unit
            }
        }

        if (damageEvents == 0 && deathEvents == 0) {
            return ReplayCombatResult.Unavailable(NO_COMBAT_RECORDING)
        }

        val stats = participants.values
            .sortedWith(
                compareByDescending<MutableCombatParticipant> { it.damageDealt + it.damageTaken }
                    .thenByDescending { it.kills + it.deaths }
                    .thenBy { it.player },
            )
            .take(MAX_PARTICIPANTS)
            .map {
                ReplayCombatParticipant(
                    it.player,
                    it.damageDealt,
                    it.damageTaken,
                    it.kills,
                    it.deaths,
                )
            }
        return ReplayCombatResult.Available(
            ReplayCombatSummary(
                damageEvents,
                deathEvents,
                stats,
                invalidFields,
            ),
        )
    }

    private fun isSafePlayer(value: String?): Boolean =
        !value.isNullOrBlank() && value.length <= MAX_PLAYER_LENGTH &&
            value.none { Character.isISOControl(it) }

    private fun Double.isFinite(): Boolean =
        !java.lang.Double.isNaN(this) && !java.lang.Double.isInfinite(this)

    private class MutableCombatParticipant(val player: String) {
        var damageDealt = 0L
        var damageTaken = 0L
        var kills = 0
        var deaths = 0
    }

    companion object {
        const val NO_COMBAT_RECORDING = "この記録にはコンバットイベントが含まれません。"
        const val MAX_PLAYER_LENGTH = 64
        const val MAX_DAMAGE = 10_000.0
        const val MAX_PARTICIPANTS = 256
    }
}
