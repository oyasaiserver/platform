package com.github.srain3.sociallikes.command

import com.github.srain3.sociallikes.stats.SLDataStatsService.Period

internal fun parseDialogRequest(args: List<String>): DialogRequest {
  var period = Period.WEEK
  args.forEach { arg ->
    dialogPeriod(arg)?.let {
      period = it
      return@forEach
    }
  }
  return DialogRequest(period)
}

private fun dialogPeriod(raw: String?): Period? =
    when (raw?.lowercase()) {
      "week",
      "weekly",
      "w" -> Period.WEEK
      "month",
      "monthly",
      "m" -> Period.MONTH
      "year",
      "yearly",
      "y" -> Period.YEAR
      else -> null
    }

internal data class DialogRequest(
    val period: Period,
)
