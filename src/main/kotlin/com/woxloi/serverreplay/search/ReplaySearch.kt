package com.woxloi.serverreplay.search

import com.woxloi.serverreplay.recording.session.RecordingEvent
import com.woxloi.serverreplay.recording.session.EventRecorder
import com.woxloi.serverreplay.replay.file.ReplaySession
import java.util.Locale

/** 記録検索の上限と既定値。Bukkit に依存しない。 */
object SearchLimits {
    const val MAX_TEXT_LENGTH = 128
    const val MAX_NAME_LENGTH = 64
    const val DEFAULT_LIMIT = 32
    const val MAX_RESULTS = 128

    private val CONTROL_CHARACTERS = Regex("[\\u0000-\\u001F\\u007F]")

    fun isValidText(value: String?, maxLength: Int): Boolean =
        !value.isNullOrBlank() && value.length <= maxLength &&
            !CONTROL_CHARACTERS.containsMatchIn(value)
}

/** 経過時刻、種別、参加者、ワールド、全文の組み合わせで絞る検索条件。 */
data class ReplaySearchQuery(
    val text: String? = null,
    val type: String? = null,
    val player: String? = null,
    val world: String? = null,
    val fromNanos: Long = 0L,
    val toNanos: Long? = null,
    val limit: Int = SearchLimits.DEFAULT_LIMIT,
) {
    init {
        require(text == null || SearchLimits.isValidText(text, SearchLimits.MAX_TEXT_LENGTH)) {
            "検索文字列は空でなく、${SearchLimits.MAX_TEXT_LENGTH} 文字以内の安全な文字列でなければなりません。"
        }
        require(type == null || SearchLimits.isValidText(type, SearchLimits.MAX_NAME_LENGTH)) {
            "検索種別が不正です。"
        }
        require(player == null || SearchLimits.isValidText(player, SearchLimits.MAX_NAME_LENGTH)) {
            "検索参加者名が不正です。"
        }
        require(world == null || SearchLimits.isValidText(world, SearchLimits.MAX_NAME_LENGTH)) {
            "検索ワールド名が不正です。"
        }
        require(fromNanos >= 0L) { "検索開始時刻は 0 以上でなければなりません。" }
        require(toNanos == null || toNanos >= fromNanos) {
            "検索終了時刻は開始時刻以上でなければなりません。"
        }
        require(limit in 1..SearchLimits.MAX_RESULTS) {
            "検索結果数は 1 以上 ${SearchLimits.MAX_RESULTS} 以下でなければなりません。"
        }
    }
}

/** タイムライン開始からの経過時刻を持つ検索結果 1 件。 */
data class ReplaySearchHit(
    val elapsedNanos: Long,
    val sequence: Long,
    val type: String,
    val world: String?,
    val player: String?,
    val fields: Map<String, String>,
)

/** 検索結果。時刻順かつ連番順で、上限を超えた一致は [truncated] で明示する。 */
class ReplaySearchResult(
    hits: List<ReplaySearchHit>,
    val scanned: Int,
    val truncated: Boolean,
) {
    val hits: List<ReplaySearchHit> = hits.toList()

    init {
        require(scanned >= 0) { "走査数に負の値は使用できません。" }
    }
}

/**
 * サーバー不要のタイムライン検索。
 *
 * 再生カーソルを変更せず、一致件数が上限に達した後も走査を続けて [truncated] を判定する。
 */
class ReplaySearchEngine {

    fun search(session: ReplaySession, query: ReplaySearchQuery): ReplaySearchResult {
        val hits = ArrayList<ReplaySearchHit>()
        var scanned = 0
        var truncated = false

        session.timeline.events.forEach { event ->
            val elapsed = session.timeline.relativeNanos(event)
            if (elapsed < query.fromNanos) return@forEach
            if (query.toNanos != null && elapsed > query.toNanos) return@forEach
            scanned++
            if (!matches(event, query)) return@forEach
            if (hits.size >= query.limit) {
                truncated = true
                return@forEach
            }
            val fields = event.fields.toMap()
            hits.add(
                ReplaySearchHit(
                    elapsed,
                    event.sequence,
                    event.type,
                    event.world,
                    fields[EventRecorder.FIELD_PLAYER],
                    fields,
                ),
            )
        }

        return ReplaySearchResult(hits, scanned, truncated)
    }

    private fun matches(event: com.woxloi.serverreplay.recording.session.RecordingEvent, query: ReplaySearchQuery): Boolean {
        if (query.type != null && !event.type.equals(query.type, ignoreCase = true)) return false
        if (query.world != null &&
            (event.world == null || !event.world.equals(query.world, ignoreCase = true))
        ) return false
        if (query.player != null &&
            !event.fields[EventRecorder.FIELD_PLAYER].equals(query.player, ignoreCase = true)
        ) return false
        if (query.text == null) return true

        val needle = query.text.lowercase(Locale.ROOT)
        val candidates = ArrayList<String>(event.fields.size + 2)
        candidates.add(event.type)
        event.world?.let { candidates.add(it) }
        candidates.addAll(event.fields.values)
        return candidates.any { it.lowercase(Locale.ROOT).contains(needle) }
    }
}
