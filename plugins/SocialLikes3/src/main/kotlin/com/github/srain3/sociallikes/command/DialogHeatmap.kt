@file:Suppress("UnstableApiUsage")

package com.github.srain3.sociallikes.command

import com.github.srain3.sociallikes.stats.SLDataStatsService
import io.papermc.paper.registry.data.dialog.body.DialogBody
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.Style
import net.kyori.adventure.text.format.TextColor

// U+2B1B\u3002\u5B9F\u6E2Cadvance=8px(dialogMeasuredGlyphMetrics\u53C2\u7167)\u3002\u6D3B\u52D5\u30D2\u30FC\u30C8\u30DE\u30C3\u30D7\u306F\u6587\u5B57\u3092\u56FA\u5B9A\u3057
// \u8272\u3060\u3051\u3067\u6FC3\u6DE1\u3092\u8868\u3059(DIALOG_STYLE.md\u300C\u4F7F\u3046\u6587\u5B57\u300D\u53C2\u7167\u3001`\u2581\u2591\u2592\u2593\u2588`\u306E\u9001\u308A\u5E45\u4E0D\u4E00\u81F4\u3092\u56DE\u907F)\u3002
private const val ACTIVITY_HEATMAP_CELL = '\u2B1B'

// 2026-08-17: `▁░▒▓█`の文字差し替え方式(送り幅が`░`だけ1px狭く列がずれる、DIALOG_STYLE.md
// 「未解決」参照)をやめ、`⬛`1種類の色分けに変更した。文字を変えないので列ズレが原理的に起きない。
private val activityHeatmapColorStops =
    listOf(
        TextColor.color(45, 49, 56), // 0: 活動なし
        TextColor.color(46, 90, 58),
        TextColor.color(64, 140, 79),
        TextColor.color(108, 205, 117), // buildDialogGraphのbarColorと合わせる
        TextColor.color(150, 255, 160), // 最多
    )

private fun activityHeatmapCellColor(level: Int): TextColor =
    activityHeatmapColorStops[level.coerceIn(0, activityHeatmapColorStops.lastIndex)]

/** `▁0件/░少/▒中/▓多/█最多`のような文字差し替えを使わず、送り幅px単位で空白を埋める。 */
internal fun dialogHeatmapAdvancePad(px: Int): String {
  if (px <= 0) return ""
  var bestText = ""
  var bestTotal = -1
  for (nbspCount in 0..(px / 5)) {
    val remaining = px - nbspCount * 5
    for (spaceCount in 0..(remaining / 4)) {
      val total = nbspCount * 5 + spaceCount * 4
      if (total in (bestTotal + 1)..px) {
        bestText = nbsp(nbspCount) + " ".repeat(spaceCount)
        bestTotal = total
      }
    }
  }
  return bestText
}

internal fun dialogActivityHeatmapComponent(
    stats: SLDataStatsService.ActivityRhythmStats
): Component {
  val hours = stats.weekdayCounts.firstOrNull()?.size ?: 24
  val cellAdvance = uniformDialogAdvance(ACTIVITY_HEATMAP_CELL)
  val labelColumnPx = cellAdvance + 1 // ⬛=8pxの1セル分より広い、漢字(9px)がちょうど収まる幅
  val weekdayLabels =
      listOf(
          stats2Text("Section.stats2.given.activity_rhythm.monday_label", "月"),
          stats2Text("Section.stats2.given.activity_rhythm.tuesday_label", "火"),
          stats2Text("Section.stats2.given.activity_rhythm.wednesday_label", "水"),
          stats2Text("Section.stats2.given.activity_rhythm.thursday_label", "木"),
          stats2Text("Section.stats2.given.activity_rhythm.friday_label", "金"),
          stats2Text("Section.stats2.given.activity_rhythm.saturday_label", "土"),
          stats2Text("Section.stats2.given.activity_rhythm.sunday_label", "日"),
      )
  val shownDayLabels = setOf(0, 2, 4, 6) // 月・水・金・日を表示(Apple/GitHub式の間引き、2026-08-17: 日を追加)
  val shownHours = setOf(0, 6, 12, 18)
  val maxCount = stats.weekdayCounts.flatten().maxOrNull() ?: 0
  fun blankLabel() = dialogHeatmapAdvancePad(labelColumnPx)

  val headerText = StringBuilder(blankLabel())
  var headerPos = 0
  for (h in 0 until hours) {
    if (h in shownHours) {
      val label = h.toString()
      headerText.append(label)
      headerPos += uniformDialogAdvance(label)
    }
    val target = (h + 1) * cellAdvance
    if (headerPos < target) {
      val filler = dialogHeatmapAdvancePad(target - headerPos)
      headerText.append(filler)
      headerPos += uniformDialogAdvance(filler)
    }
  }
  headerText.append(hours.toString()) // 右端の境界ラベル(24)

  var component =
      Component.empty()
          .style(Style.style().font(DIALOG_FONT).build())
          .append(Component.text("$headerText\n", NamedTextColor.GRAY))
  val lineAdvances = mutableListOf<DialogLineAdvance>()

  weekdayLabels.forEachIndexed { day, label ->
    val displayLabel = if (day in shownDayLabels) label else blankLabel()
    var rowComponent = Component.text(displayLabel, NamedTextColor.GRAY)
    val counts = stats.weekdayCounts.getOrElse(day) { List(hours) { 0 } }
    counts.forEachIndexed { hourIndex, count ->
      val level =
          SLDataStatsService.scaleLevel(count, maxCount, activityHeatmapColorStops.lastIndex)
      val color = activityHeatmapCellColor(level)
      // 2026-08-17: ロアの1行目は「曜日/時」表記に、色は濃淡を付けず固定色にする(ユーザー要望)。
      val hover =
          Component.text()
              .append(Component.text("${label}曜/${hourIndex}時\n", NamedTextColor.GRAY))
              .append(Component.text("${formatCount(count)}件", NamedTextColor.YELLOW))
              .build()
      rowComponent =
          rowComponent.append(
              Component.text(ACTIVITY_HEATMAP_CELL.toString(), color).hoverEvent(hover)
          )
    }
    val plainLine = displayLabel + ACTIVITY_HEATMAP_CELL.toString().repeat(hours)
    lineAdvances +=
        DialogLineAdvance(
            "heatmap-$label",
            plainLine.length,
            uniformDialogAdvance(plainLine),
            plainLine.contains(' '),
        )
    component = component.append(rowComponent).append(Component.newline())
  }

  validateDialogLineAdvanceInvariant(
      DialogGraphSize.NORMAL,
      currentDialogRenderConfig(),
      lineAdvances,
  )
  return component
}

internal fun dialogActivityHeatmapSection(
    palette: DialogTextPalette,
    title: String,
    scope: String,
    stats: SLDataStatsService.ActivityRhythmStats,
    emptyMessage: String,
): DialogStatsSection {
  if (stats.weekdayCounts.flatten().sum() == 0)
      return dialogStatsSection(palette, title, listOf(emptyMessage), emptyMessage)
  val component =
      Component.empty()
          .style(Style.style().font(DIALOG_FONT).build())
          .append(Component.text("$title\n", NamedTextColor.LIGHT_PURPLE))
          .append(Component.text("$scope\n", palette.secondary))
          .append(dialogActivityHeatmapComponent(stats))
          .append(
              Component.text(
                  "${dialogRhythmTypeText(stats.rhythmDiagnosis)} / ${dialogDayTypeText(stats.dayTypeDiagnosis)}。反応する時間帯がこの範囲に寄っています。（セルにカーソルを合わせると件数を表示）",
                  palette.secondary,
              )
          )
  return DialogStatsSection(
      title,
      DialogBody.plainMessage(component, 560),
      dumpSkipsFirstLine = true,
  )
}

private fun dialogRhythmTypeText(diagnosis: String): String =
    when (diagnosis) {
      "あなたは夜型です" ->
          stats2Text(
              "Section.stats2.given.activity_rhythm.night_type",
              "あなたは夜型です",
          )
      "あなたは朝型です" ->
          stats2Text(
              "Section.stats2.given.activity_rhythm.morning_type",
              "あなたは朝型です",
          )
      else -> diagnosis
    }

private fun dialogDayTypeText(diagnosis: String): String =
    when (diagnosis) {
      "週末型です" -> stats2Text("Section.stats2.given.activity_rhythm.weekend_type", "週末型です")
      "平日型です" -> stats2Text("Section.stats2.given.activity_rhythm.weekday_type", "平日型です")
      else -> diagnosis
    }
