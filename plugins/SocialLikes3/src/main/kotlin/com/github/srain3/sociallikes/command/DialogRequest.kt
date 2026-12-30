package com.github.srain3.sociallikes.command

import com.github.srain3.sociallikes.stats.SLDataStatsService.RankingPeriod

/** 推移グラフの期間。読めない引数は無視し、最後に書かれた期間を使う。指定が無ければ今週。 */
internal fun parseTrendPeriod(args: List<String>): RankingPeriod =
    args.mapNotNull(::trendPeriod).lastOrNull() ?: RankingPeriod.WEEK

private fun trendPeriod(raw: String): RankingPeriod? =
    when (raw.lowercase()) {
      "week",
      "weekly",
      "w" -> RankingPeriod.WEEK
      "month",
      "monthly",
      "m" -> RankingPeriod.MONTH
      "year",
      "yearly",
      "y" -> RankingPeriod.YEAR
      else -> null
    }
