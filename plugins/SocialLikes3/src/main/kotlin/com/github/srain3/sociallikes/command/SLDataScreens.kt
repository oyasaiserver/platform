package com.github.srain3.sociallikes.command

import com.github.srain3.sociallikes.stats.SLDataStatsService
import com.github.srain3.sociallikes.stats.SLDataStatsService.LikeSeries
import com.github.srain3.sociallikes.stats.SLDataStatsService.Period
import com.github.srain3.sociallikes.stats.SLDataStatsService.RankingPeriod
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.ShadowColor
import net.kyori.adventure.text.format.Style
import net.kyori.adventure.text.format.TextDecoration

internal enum class SLDataTab(val id: String, val label: String) {
  TREND("trend", "推移"),
  RANKING("ranking", "ランキング"),
  YOU("you", "あなた"),
  RHYTHM("rhythm", "リズム"),
}

/** 押した文字から次の画面を決める。プレイヤーが送ってくる値なので、対象の人は含めない。 */
internal data class SLDataView(val tab: SLDataTab, val period: RankingPeriod) {
  val key: Key = Key.key("sociallikes3", "sldata/${tab.id}/${period.name.lowercase(Locale.ROOT)}")

  companion object {
    private val byKey =
        SLDataTab.entries
            .flatMap { tab -> RankingPeriod.entries.map { SLDataView(tab, it) } }
            .associateBy { it.key }

    fun byKey(key: Key): SLDataView? = byKey[key]
  }
}

internal val slDataDetailsKey: Key = Key.key("sociallikes3", "sldata/details")

/** タブを切り替えても高さが変わらないように、どの画面も同じ行数にする。 */
internal const val SLDATA_SCREEN_ROWS = 20

/** `/sldata` の4画面の中身。集計済みの値だけを受け取り、サーバーの状態には触れない。 */
internal object SLDataScreens {
  private const val CHART_ROWS = 12
  private const val CHART_ROW_PX = 9
  private const val CHART_STEP_ROWS = 4
  private const val CHART_SLOT = 28
  const val CHART_BUCKETS = 9
  const val RANKING_ROWS = 8
  private const val MIN_RHYTHM_LIKES = 20

  private val dayLabels = listOf("月", "火", "水", "木", "金", "土", "日")

  fun trend(series: LikeSeries): Component {
    val buckets = series.buckets.takeLast(CHART_BUCKETS)
    val labels = buckets.map { bucketLabel(series.period, it) }
    val (now, before) =
        when (series.period) {
          Period.WEEK -> "今週" to "先週"
          Period.MONTH -> "今月" to "先月"
          Period.YEAR -> "今年" to "去年"
        }
    val rows = mutableListOf(tabs(SLDataTab.TREND), blank())
    val current = buckets.lastOrNull()?.count ?: 0
    rows +=
        periods(
            PixelRow()
                .text("${now}のいいね", PixelColors.SUB)
                .pad(8)
                .text(formatCount(current), PixelColors.ACCENT)
                .pad(5)
                .text("集計中", PixelColors.FAINT),
            SLDataTab.TREND,
            RankingPeriod.valueOf(series.period.name),
        )
    // 途中の期間と終わった期間は比べられないので、増減ではなく実際の数を並べる。
    // 時刻を記録していなかった頃の0件は、平均に入れない。
    val finished = buckets.dropLast(1).map { it.count }.dropWhile { it == 0 }
    val history =
        if (finished.isEmpty()) "これより前は、時刻の分かるいいねがありません"
        else
            "$before ${formatCount(finished.last())}　前の${finished.size}${averageUnit(series.period)}の平均 " +
                formatCount(finished.average().roundToInt())
    rows += PixelRow().text(history, PixelColors.FAINT).build()
    rows += chart(buckets.map { it.count }, labels)
    return screen(rows)
  }

  private fun chart(counts: List<Int>, labels: List<String>): List<List<Component>> {
    val step = axisStep(counts.maxOrNull() ?: 0)
    val chartPx = CHART_ROWS * CHART_ROW_PX
    val axisMax = step * (CHART_ROWS / CHART_STEP_ROWS)
    val heights = counts.map { count ->
      if (count <= 0) 0
      else (count.toDouble() / axisMax * chartPx).roundToInt().coerceIn(1, chartPx)
    }
    val peak = counts.indices.maxByOrNull { counts[it] }
    val plotWidth = CHART_SLOT * CHART_BUCKETS
    val rows = mutableListOf<List<Component>>()
    // 一番上の棒にも件数を載せられるように、目盛りの上に1行足す。
    for (row in CHART_ROWS downTo 0) {
      val base = row * CHART_ROW_PX
      val isGrid = row % CHART_STEP_ROWS == 0 && row < CHART_ROWS
      val line =
          if (isGrid)
              Style.style(PixelColors.GRID, TextDecoration.UNDERLINED)
                  .shadowColor(ShadowColor.none())
          else Style.empty()
      val pixelRow = PixelRow()
      counts.forEachIndexed { index, count ->
        val x = index * CHART_SLOT
        val filled = heights[index] - base
        val isCurrent = index == counts.lastIndex
        val color = if (isCurrent) PixelColors.ACCENT else PixelColors.ACCENT_DIM
        val hover = hoverStyle("${labels[index]}　${formatCount(count)} いいね")
        if (filled in (1 - CHART_ROW_PX)..0 && (index == peak || isCurrent)) {
          val value = compactCount(count)
          pixelRow
              .to(x + (CHART_SLOT - pixelAdvance(value)) / 2, line)
              .text(value, if (isCurrent) PixelColors.TEXT else PixelColors.SUB, hover)
        } else if (filled > 0) {
          // 下線は左右へ 1px はみ出すので、両端の 1px の列で受ける。
          pixelRow.to(x + 4, line)
          when {
            filled >= 7 ->
                pixelRow.bar(1, color, hover).blocks('█', 2, color, hover).bar(1, color, hover)
            filled >= 3 -> pixelRow.pad(1).blocks('▄', 2, color, hover).pad(1)
            else ->
                pixelRow
                    .pad(1)
                    .pad(
                        18,
                        hover
                            .color(color)
                            .shadowColor(ShadowColor.none())
                            .decorate(TextDecoration.UNDERLINED),
                    )
                    .pad(1)
          }
        }
        pixelRow.to(x + CHART_SLOT, line)
      }
      pixelRow.to(plotWidth + 4, line)
      if (isGrid) pixelRow.text(compactCount(step * (row / CHART_STEP_ROWS)), PixelColors.FAINT)
      rows += pixelRow.build()
    }
    val axis = PixelRow()
    labels.forEachIndexed { index, label ->
      axis.center(
          index * CHART_SLOT + CHART_SLOT / 2,
          label,
          if (index == labels.lastIndex) PixelColors.TEXT else PixelColors.FAINT,
      )
    }
    rows += axis.build()
    return rows
  }

  data class RankingEntry(val rank: Int, val uuid: UUID, val name: String, val count: Int)

  /** [entries] は順位順。見ている人が圏外なら、呼び出し側が最後に足す。 */
  fun ranking(
      period: RankingPeriod,
      total: Int,
      entries: List<RankingEntry>,
      viewer: UUID,
  ): Component {
    val rows = mutableListOf(tabs(SLDataTab.RANKING), blank())
    rows +=
        periods(
            PixelRow().text("いいねが多い制作者", PixelColors.SUB),
            SLDataTab.RANKING,
            period,
        )
    rows +=
        PixelRow().text("${period.label}の合計 ${formatCount(total)} いいね", PixelColors.FAINT).build()
    if (entries.isEmpty()) {
      rows += blank()
      rows += message("${period.label}のいいねは、まだありません。")
      return screen(rows)
    }
    val max = entries.maxOf { it.count }.coerceAtLeast(1)
    entries.take(RANKING_ROWS).forEach { entry ->
      val isViewer = entry.uuid == viewer
      val share = String.format(Locale.ROOT, "%.1f", entry.count * 100.0 / total.coerceAtLeast(1))
      val barPx = (entry.count.toDouble() / max * 142).roundToInt().coerceAtLeast(1)
      rows += blank()
      rows +=
          PixelRow()
              .right(
                  15,
                  entry.rank.toString(),
                  PixelColors.RANKS.getOrElse(entry.rank - 1) { PixelColors.FAINT },
              )
              .to(20)
              .head(entry.uuid)
              .to(33)
              .text(
                  fitName(entry.name, 76),
                  if (isViewer) PixelColors.ACCENT else PixelColors.TEXT,
                  hoverStyle("${entry.name}\n${formatCount(entry.count)} いいね（全体の $share%）"),
              )
              .to(114)
              .bar(barPx, if (isViewer) PixelColors.ACCENT else PixelColors.OTHER)
              .bar(142 - barPx, PixelColors.TRACK)
              .right(PIXEL_ROW_WIDTH, formatCount(entry.count), PixelColors.TEXT)
              .build()
    }
    return screen(rows)
  }

  fun you(stats: SLDataStatsService.ExtendedStats): Component {
    val summary = stats.summary
    val totals =
        listOf(
            Triple("建築", summary.totalOwnBuilds, PixelColors.TEXT),
            Triple("もらったいいね", summary.totalReceivedLikes, PixelColors.ACCENT),
            Triple("送ったいいね", summary.totalGivenLikes, PixelColors.GIVEN),
        )
    val names = PixelRow()
    val values = PixelRow()
    totals.forEachIndexed { index, (name, value, color) ->
      names.center(50 + 100 * index, name, PixelColors.SUB)
      values.center(50 + 100 * index, formatCount(value), color)
    }
    val rows = mutableListOf(tabs(SLDataTab.YOU), blank(), names.build(), values.build(), blank())
    val comparison = stats.comparison
    rows +=
        compare(
            "1作品あたりの平均",
            "作品がどれだけ反応を集めたか",
            comparison.ownAverage,
            "全体平均",
            comparison.globalAverage,
        )
    rows +=
        compare(
            "1作品あたりの中央値",
            "飛び抜けた1作品に引っ張られない、ふだんの反応",
            comparison.ownMedian,
            "全体中央値",
            comparison.globalMedian,
        )
    rows +=
        compare(
            "押した作品の人気",
            "自分が押した作品は、平均でいくついいねを集めているか",
            comparison.givenTargetAverage,
            "全体平均",
            comparison.globalAverage,
        )
    val mutual = stats.mutualLikes
    val received = formatDialogPercent(mutual.pairCount, mutual.likerCount)
    val given = formatDialogPercent(mutual.pairCount, mutual.likedOwnerCount)
    rows +=
        PixelRow()
            .text(
                "お互いにいいね",
                PixelColors.TEXT,
                hoverStyle("お互いの建築にいいねしている人: ${formatCount(mutual.pairCount)}人"),
            )
            .to(92)
            .text("もらった相手の", PixelColors.SUB)
            .pad(3)
            .text(received, PixelColors.TEXT)
            .to(PIXEL_ROW_WIDTH - pixelAdvance("送った相手の$given") - 3)
            .text("送った相手の", PixelColors.SUB)
            .right(PIXEL_ROW_WIDTH, given, PixelColors.TEXT)
            .build()
    rows += blank()
    rows +=
        PixelRow()
            .right(
                PIXEL_ROW_WIDTH,
                "くわしい統計 ›",
                PixelColors.GIVEN,
                linkStyle(slDataDetailsKey, "建築Top5・交流・宣伝など、すべての統計を見る"),
            )
            .build()
    return screen(rows)
  }

  private fun compare(
      title: String,
      description: String,
      own: Double,
      globalLabel: String,
      global: Double,
  ): List<List<Component>> {
    val max = maxOf(own, global, 0.1) * 1.05
    val head = PixelRow().text(title, PixelColors.TEXT, hoverStyle(description))
    if (own > 0 && global > 0) {
      val ratio = String.format(Locale.ROOT, "%.1f", own / global)
      head.right(
          PIXEL_ROW_WIDTH,
          "全体の ${ratio}倍",
          if (own >= global) PixelColors.ACCENT else PixelColors.SUB,
      )
    }
    fun line(label: String, value: Double, isOwn: Boolean): List<Component> {
      val px = (value / max * 204).roundToInt()
      return PixelRow()
          .text(label, if (isOwn) PixelColors.SUB else PixelColors.FAINT)
          .to(54)
          .bar(px, if (isOwn) PixelColors.ACCENT else PixelColors.GLOBAL)
          .bar(204 - px, PixelColors.TRACK)
          .right(
              PIXEL_ROW_WIDTH,
              String.format(Locale.ROOT, "%.1f", value),
              if (isOwn) PixelColors.TEXT else PixelColors.SUB,
          )
          .build()
    }
    return listOf(
        head.build(),
        line("あなた", own, true),
        line(globalLabel, global, false),
        blank(),
    )
  }

  fun rhythm(stats: SLDataStatsService.ExtendedStats): Component {
    val counts = stats.activityRhythm.weekdayCounts
    val total = counts.sumOf { it.sum() }
    val rows = mutableListOf(tabs(SLDataTab.RHYTHM), blank())
    val peak = rhythmPeak(counts)
    if (total < MIN_RHYTHM_LIKES || peak == null) {
      rows += PixelRow().text("いいねが増えると、よく押す時間が分かります", PixelColors.TEXT).build()
      rows += PixelRow().text("時刻の分かる送ったいいね ${total}件", PixelColors.FAINT).build()
    } else {
      val days =
          if (peak.days.isEmpty()) "" else peak.days.joinToString("・") { dayLabels[it] } + "曜の "
      rows +=
          PixelRow()
              .text("$days${peak.startHour}〜${peak.startHour + 2}時", PixelColors.ACCENT)
              .pad(5)
              .text("によく押しています", PixelColors.TEXT)
              .build()
      rows +=
          PixelRow()
              .text(
                  "送ったいいね ${formatCount(total)}件のうち ${formatCount(peak.count)}件（${(peak.count * 100.0 / total).roundToInt()}%）",
                  PixelColors.FAINT,
                  hoverStyle("時刻の分かるいいねだけを数えています"),
              )
              .build()
    }
    rows += blank()
    rows += heatmap(counts)
    rows += blank()
    rows += PixelRow().text("自己ベスト", PixelColors.TEXT).build()
    val best = stats.personalBestHistory
    val labels = PixelRow()
    val values = PixelRow()
    listOf(
            "1日" to "${formatCount(best.daily.maxOfOrNull { it.count } ?: 0)}件",
            "1週間" to "${formatCount(best.weekly.maxOfOrNull { it.count } ?: 0)}件",
            "1か月" to "${formatCount(best.monthly.maxOfOrNull { it.count } ?: 0)}件",
            "連続" to "${stats.givenStreak.longestDays}日",
        )
        .forEachIndexed { index, (label, value) ->
          labels.center(37 + 75 * index, label, PixelColors.FAINT)
          values.center(37 + 75 * index, value, PixelColors.TEXT)
        }
    rows += labels.build()
    rows += values.build()
    return screen(rows)
  }

  private fun heatmap(counts: List<List<Int>>): List<List<Component>> {
    val left = 14
    val dayTotals = counts.map { it.sum() }
    val maxCell = counts.maxOfOrNull { it.maxOrNull() ?: 0 } ?: 0
    val maxDay = (dayTotals.maxOrNull() ?: 0).coerceAtLeast(1)
    val header = PixelRow()
    listOf(0, 6, 12, 18).forEach { header.to(left + it * 9).text("${it}時", PixelColors.FAINT) }
    val rows = mutableListOf(header.right(PIXEL_ROW_WIDTH, "件数", PixelColors.FAINT).build())
    dayLabels.forEachIndexed { day, label ->
      val row = PixelRow().text(label, PixelColors.SUB).to(left)
      counts[day].forEachIndexed { hour, count ->
        val level = SLDataStatsService.scaleLevel(count, maxCell, PixelColors.HEAT.lastIndex)
        row.cell(PixelColors.HEAT[level], hoverStyle("${label}曜 ${hour}時台　${formatCount(count)}件"))
      }
      val isTop = dayTotals[day] == maxDay
      rows +=
          row.to(left + 24 * 9 + 6)
              .bar(
                  (dayTotals[day].toDouble() / maxDay * 40).roundToInt(),
                  if (isTop) PixelColors.ACCENT else PixelColors.ACCENT_DIM,
              )
              .right(
                  PIXEL_ROW_WIDTH,
                  formatCount(dayTotals[day]),
                  if (isTop) PixelColors.TEXT else PixelColors.SUB,
              )
              .build()
    }
    rows += blank()
    val legend = PixelRow().to(left).text("少", PixelColors.FAINT).pad(3)
    PixelColors.HEAT.forEach { legend.cell(it) }
    rows += legend.pad(3).text("多", PixelColors.FAINT).build()
    return rows
  }

  /** [days] は、その時間帯の6割以上を2つの曜日だけで占めるときに入る。 */
  data class RhythmPeak(val startHour: Int, val days: List<Int>, val count: Int)

  fun rhythmPeak(counts: List<List<Int>>): RhythmPeak? {
    val start =
        (0..22).maxByOrNull { hour -> counts.sumOf { it[hour] + it[hour + 1] } } ?: return null
    val byDay = counts.map { it[start] + it[start + 1] }
    val total = byDay.sum()
    if (total == 0) return null
    val top = byDay.indices.sortedByDescending { byDay[it] }.take(2)
    val topCount = top.sumOf { byDay[it] }
    return if (topCount * 10 >= total * 6)
        RhythmPeak(start, top.filter { byDay[it] > 0 }.sorted(), topCount)
    else RhythmPeak(start, emptyList(), total)
  }

  /** 目盛り1つ分。3つ分で最大値を超える、切りのよい数。 */
  fun axisStep(max: Int): Int {
    var magnitude = 1L
    while (true) {
      listOf(1L, 2L, 5L).forEach { if (it * magnitude * 3 >= max) return (it * magnitude).toInt() }
      magnitude *= 10
    }
  }

  fun compactCount(value: Int): String {
    if (value < 100_000 && (value < 10_000 || value % 1_000 != 0)) return formatCount(value)
    val tenths = (value / 1_000.0).roundToInt()
    return if (tenths % 10 == 0) "${tenths / 10}万" else "${tenths / 10}.${tenths % 10}万"
  }

  private fun bucketLabel(period: Period, bucket: SLDataStatsService.LikeBucket): String =
      when (period) {
        Period.WEEK -> "${bucket.sortDate.monthValue}/${bucket.sortDate.dayOfMonth}"
        Period.MONTH -> "${bucket.sortDate.monthValue}月"
        Period.YEAR -> "${bucket.sortDate.year}"
      }

  private fun averageUnit(period: Period): String =
      when (period) {
        Period.WEEK -> "週"
        Period.MONTH -> "か月"
        Period.YEAR -> "年"
      }

  private fun fitName(name: String, maxPx: Int): String {
    if (pixelAdvance(name) <= maxPx) return name
    var cut = name
    while (cut.isNotEmpty() && pixelAdvance("$cut…") > maxPx) cut = cut.dropLast(1)
    return "$cut…"
  }

  private fun tabs(selected: SLDataTab): List<Component> {
    val row = PixelRow()
    val slot = PIXEL_ROW_WIDTH / SLDataTab.entries.size
    SLDataTab.entries.forEachIndexed { index, tab ->
      val isSelected = tab == selected
      val line =
          if (isSelected)
              Style.style(PixelColors.ACCENT, TextDecoration.UNDERLINED)
                  .shadowColor(ShadowColor.none())
          else Style.empty()
      val defaultPeriod =
          when (tab) {
            SLDataTab.TREND -> RankingPeriod.MONTH
            SLDataTab.RANKING -> RankingPeriod.WEEK
            else -> RankingPeriod.ALL
          }
      var style = linkStyle(SLDataView(tab, defaultPeriod).key, "${tab.label}を見る")
      if (isSelected)
          style = style.decorate(TextDecoration.UNDERLINED).shadowColor(ShadowColor.none())
      row.to(slot * index + (slot - pixelAdvance(tab.label)) / 2, line)
          .text(tab.label, if (isSelected) PixelColors.ACCENT else PixelColors.SUB, style)
          .to(slot * (index + 1), line)
    }
    return row.build()
  }

  private fun periods(
      row: PixelRow,
      tab: SLDataTab,
      selected: RankingPeriod,
  ): List<Component> {
    val choices = buildList {
      add(RankingPeriod.WEEK to "週")
      add(RankingPeriod.MONTH to "月")
      add(RankingPeriod.YEAR to "年")
      if (tab == SLDataTab.RANKING) add(RankingPeriod.ALL to "全期間")
    }
    row.to(PIXEL_ROW_WIDTH - choices.sumOf { pixelAdvance(it.second) } - 8 * (choices.size - 1))
    choices.forEachIndexed { index, (period, label) ->
      if (index > 0) row.pad(8)
      var style = linkStyle(SLDataView(tab, period).key, "${label}で見る")
      if (period == selected) style = style.decorate(TextDecoration.UNDERLINED)
      row.text(label, if (period == selected) PixelColors.ACCENT else PixelColors.FAINT, style)
    }
    return row.build()
  }

  private fun message(text: String): List<Component> =
      PixelRow().text(text, PixelColors.SUB).build()

  private fun blank(): List<Component> = PixelRow().build()

  private fun screen(rows: List<List<Component>>): Component =
      joinPixelRows(rows + List((SLDATA_SCREEN_ROWS - rows.size).coerceAtLeast(0)) { blank() })
}
