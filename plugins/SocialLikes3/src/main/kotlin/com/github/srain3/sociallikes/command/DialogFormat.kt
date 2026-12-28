package com.github.srain3.sociallikes.command

import com.github.srain3.sociallikes.stats.SLDataStatsService.LikeSeries
import com.github.srain3.sociallikes.stats.SLDataStatsService.Period
import kotlin.math.abs

internal fun dialogPercentValue(numerator: Int, denominator: Int): Double =
    if (denominator <= 0) 0.0 else numerator.toDouble() * 100.0 / denominator.toDouble()

internal fun formatSignedAverage(value: Double): String =
    (if (value >= 0.0) "+" else "") + formatAverageCount(value)

internal fun formatRatio(value: Double): String =
    if (value.isFinite()) String.format("%.2f", value) else "-"

internal fun formatDialogDuration(millis: Long): String {
  val nonNegativeMillis = millis.coerceAtLeast(0L)
  if (nonNegativeMillis < 60_000L) {
    val seconds = String.format(java.util.Locale.ROOT, "%.1f", nonNegativeMillis / 1_000.0)
    return stats2Text(
        "Section.stats2.builds.initial_speed.seconds_duration",
        "${seconds}秒",
        mapOf("seconds" to seconds),
    )
  }
  val seconds = (nonNegativeMillis + 500L) / 1_000L
  val minutes = seconds / 60L
  val days = minutes / (24L * 60L)
  val hours = (minutes % (24L * 60L)) / 60L
  val remainingMinutes = minutes % 60L
  return when {
    days > 0 ->
        stats2Text(
            "Section.stats2.builds.initial_speed.days_duration",
            "${days}日${hours}時間",
            mapOf("days" to days, "hours" to hours),
        )
    hours > 0 ->
        stats2Text(
            "Section.stats2.builds.initial_speed.hours_duration",
            "${hours}時間${remainingMinutes}分",
            mapOf("hours" to hours, "minutes" to remainingMinutes),
        )
    else ->
        stats2Text(
            "Section.stats2.builds.initial_speed.minutes_duration",
            "${remainingMinutes}分",
            mapOf("minutes" to remainingMinutes),
        )
  }
}

internal fun formatCount(value: Int): String = String.format("%,d", value)

internal fun formatDialogPercent(numerator: Int, denominator: Int): String {
  if (denominator <= 0) return "0.0%"
  return String.format("%.1f%%", numerator.toDouble() * 100.0 / denominator.toDouble())
}

internal fun formatAverageCount(value: Double): String = String.format("%.1f", value)

internal fun formatDialogCount(value: Int, labelStyle: DialogLabelStyle): String =
    when (labelStyle) {
      DialogLabelStyle.FULLWIDTH -> toDialogFullWidth(formatCount(value))
      DialogLabelStyle.ASCII -> formatCount(value)
    }

internal fun formatDialogAxisCount(value: Int): String = toDialogFullWidth(formatCount(value))

internal fun formatDelta(value: Int): String =
    when {
      value > 0 -> "+${formatCount(value)}"
      value < 0 -> "−${formatCount(abs(value))}"
      else -> "±0"
    }

internal fun summaryTitle(series: LikeSeries): String {
  val latest = series.latest
  val latestCount = latest?.count ?: 0
  val previousCount = series.buckets.getOrNull(series.buckets.lastIndex - 1)?.count ?: 0
  val currentLabel =
      when (series.period) {
        Period.WEEK -> "今週"
        Period.MONTH -> "今月"
        Period.YEAR -> "今年"
      }
  val deltaLabel =
      when (series.period) {
        Period.WEEK -> "先週比"
        Period.MONTH -> "前月比"
        Period.YEAR -> "前年比"
      }
  val averageUnit =
      when (series.period) {
        Period.WEEK -> "週"
        Period.MONTH -> "か月"
        Period.YEAR -> "年"
      }
  return "$currentLabel ${formatCount(latestCount)} いいね（$deltaLabel ${formatDelta(latestCount - previousCount)} / ${series.buckets.size}$averageUnit 平均 ${String.format("%,.0f", series.average)}）"
}
