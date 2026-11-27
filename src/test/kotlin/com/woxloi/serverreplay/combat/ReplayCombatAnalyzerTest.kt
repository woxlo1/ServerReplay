package com.woxloi.serverreplay.combat

import com.woxloi.serverreplay.recording.session.EventRecorder
import com.woxloi.serverreplay.recording.session.RecordingEvent
import com.woxloi.serverreplay.replay.file.ReplaySession
import com.woxloi.serverreplay.replay.file.ReplayTimeline
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 現行記録ではコンバットなしを返し、将来契約だけを解釈することを確認する。 */
class ReplayCombatAnalyzerTest {

    @Test
    fun `現行の記録イベントはコンバット記録なしを返す`() {
        val session = session(
            RecordingEvent(0L, 0L, EventRecorder.TYPE_PLAYER_JOIN, "world"),
            RecordingEvent(1L, 1L, EventRecorder.TYPE_PLAYER_CHAT, "world"),
            RecordingEvent(2L, 2L, EventRecorder.TYPE_BLOCK_BREAK, "world"),
        )

        val result = ReplayCombatAnalyzer().analyze(session)

        assertTrue(result is ReplayCombatResult.Unavailable)
        assertEquals(ReplayCombatAnalyzer.NO_COMBAT_RECORDING, result.reason)
    }

    @Test
    fun `将来契約のダメージと死亡イベントを集計する`() {
        val session = session(
            damage(0L, 0L, "Alice", "Bob", 5.5),
            damage(1L, 1L, "Bob", "Alice", 3.0),
            death(2L, 2L, "Alice", "Bob"),
        )

        val result = ReplayCombatAnalyzer().analyze(session)

        assertTrue(result is ReplayCombatResult.Available, result.toString())
        val summary = result.summary
        assertEquals(2, summary.damageEvents)
        assertEquals(1, summary.deathEvents)
        assertEquals(0, summary.invalidFields)
        val alice = summary.participants.single { it.player == "Alice" }
        assertEquals(5L, alice.damageDealt)
        assertEquals(3L, alice.damageTaken)
        assertEquals(1, alice.kills)
        assertEquals(0, alice.deaths)
        val bob = summary.participants.single { it.player == "Bob" }
        assertEquals(3L, bob.damageDealt)
        assertEquals(5L, bob.damageTaken)
        assertEquals(1, bob.deaths)
    }

    @Test
    fun `不正な契約イベントは無効フィールドとして数える`() {
        val session = session(
            damage(0L, 0L, "Alice", "Bob", -1.0),
            damage(1L, 1L, "Alice", "Bob", 8.0),
            death(2L, 2L, "Alice", ""),
        )

        val result = ReplayCombatAnalyzer().analyze(session)

        assertTrue(result is ReplayCombatResult.Available)
        assertEquals(1, result.summary.damageEvents)
        assertEquals(0, result.summary.deathEvents)
        assertEquals(2, result.summary.invalidFields)
    }

    private fun session(vararg events: RecordingEvent): ReplaySession =
        ReplaySession(ReplayTimeline("session", 0L, events.toList()))

    private fun damage(
        sequence: Long,
        timestamp: Long,
        attacker: String,
        victim: String,
        amount: Double,
    ): RecordingEvent = RecordingEvent(
        sequence,
        timestamp,
        ReplayCombatEventContract.TYPE_DAMAGE,
        "world",
        mapOf(
            ReplayCombatEventContract.FIELD_ATTACKER to attacker,
            ReplayCombatEventContract.FIELD_VICTIM to victim,
            ReplayCombatEventContract.FIELD_AMOUNT to amount.toString(),
        ),
    )

    private fun death(
        sequence: Long,
        timestamp: Long,
        attacker: String,
        victim: String,
    ): RecordingEvent = RecordingEvent(
        sequence,
        timestamp,
        ReplayCombatEventContract.TYPE_DEATH,
        "world",
        mapOf(
            ReplayCombatEventContract.FIELD_ATTACKER to attacker,
            ReplayCombatEventContract.FIELD_VICTIM to victim,
        ),
    )
}
