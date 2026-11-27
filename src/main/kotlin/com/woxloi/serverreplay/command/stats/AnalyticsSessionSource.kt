package com.woxloi.serverreplay.command.stats

import com.woxloi.serverreplay.replay.file.ReplaySession

/** 解析・検索対象の再生セッションを読み込む境界。理由は生の例外ではなく結果型で返す。 */
interface AnalyticsSessionSource {

    /** 指定ファイル名から解析用セッションを読み込む。 */
    fun load(fileName: String): AnalyticsSessionResult
}

/** [AnalyticsSessionSource.load] の結果。 */
sealed class AnalyticsSessionResult {

    data class Success(val session: ReplaySession) : AnalyticsSessionResult()

    /** ファイル名または解決先が不正。 */
    object PathRejected : AnalyticsSessionResult()

    /** ファイルが存在しない、破損している、または形式が不正。 */
    object ReadFailed : AnalyticsSessionResult()
}
