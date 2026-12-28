@file:Suppress("UnstableApiUsage")

package com.github.srain3.sociallikes.command

import com.github.srain3.sociallikes.stats.SLDataStatsService
import io.papermc.paper.registry.data.dialog.body.DialogBody
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.Style

private data class DialogComparisonTableRow(
    val title: String,
    val description: String,
    val values: List<DialogComparisonValue>,
    val unit: String,
    val valueFormat: DialogComparisonValueFormat,
)

private enum class DialogComparisonValueFormat {
  COUNT,
  DECIMAL,
  THREE_DECIMAL,
  PERCENT,
}

internal fun dialogComparisonTableSections(
    palette: DialogTextPalette,
    stats: SLDataStatsService.ExtendedStats,
): List<DialogStatsSection> {
  fun ordered(
      first: DialogComparisonValue,
      second: DialogComparisonValue,
  ): List<DialogComparisonValue> =
      if (second.value > first.value) listOf(second, first) else listOf(first, second)

  val comparisonRows = buildList {
    add(
        DialogComparisonTableRow(
            stats2Text(
                "Section.stats2.overview.comparison.row.avg_per_build.label",
                "1作品あたりのいいね（平均）",
            ),
            stats2Text(
                "Section.stats2.overview.comparison.row.avg_per_build.desc",
                "作品がどれだけ反応を集めたか",
            ),
            ordered(
                DialogComparisonValue(
                    stats2Text(
                        "Section.stats2.overview.comparison.row.avg_per_build.own_label",
                        "あなた",
                    ),
                    stats.comparison.ownAverage,
                ),
                DialogComparisonValue(
                    stats2Text(
                        "Section.stats2.overview.comparison.row.avg_per_build.global_label",
                        "全体平均",
                    ),
                    stats.comparison.globalAverage,
                ),
            ),
            stats2Text(
                "Section.stats2.overview.comparison.row.avg_per_build.unit",
                "いいね/作品",
            ),
            DialogComparisonValueFormat.DECIMAL,
        )
    )
    add(
        DialogComparisonTableRow(
            stats2Text(
                "Section.stats2.overview.comparison.row.median_per_build.label",
                "1作品あたりのいいね（中央値）",
            ),
            stats2Text(
                "Section.stats2.overview.comparison.row.median_per_build.desc",
                "突出した1作品に引っ張られない実力",
            ),
            ordered(
                DialogComparisonValue(
                    stats2Text(
                        "Section.stats2.overview.comparison.row.median_per_build.own_label",
                        "あなた",
                    ),
                    stats.comparison.ownMedian,
                ),
                DialogComparisonValue(
                    stats2Text(
                        "Section.stats2.overview.comparison.row.median_per_build.global_label",
                        "全体中央値",
                    ),
                    stats.comparison.globalMedian,
                ),
            ),
            stats2Text(
                "Section.stats2.overview.comparison.row.median_per_build.unit",
                "いいね/作品",
            ),
            DialogComparisonValueFormat.DECIMAL,
        )
    )
    add(
        DialogComparisonTableRow(
            stats2Text(
                "Section.stats2.overview.comparison.row.given_build_popularity.label",
                "押した作品の人気",
            ),
            stats2Text(
                "Section.stats2.overview.comparison.row.given_build_popularity.desc",
                "自分が選ぶ作品は人気寄りか",
            ),
            ordered(
                DialogComparisonValue(
                    stats2Text(
                        "Section.stats2.overview.comparison.row.given_build_popularity.given_label",
                        "あなたが押した作品",
                    ),
                    stats.comparison.givenTargetAverage,
                ),
                DialogComparisonValue(
                    stats2Text(
                        "Section.stats2.overview.comparison.row.given_build_popularity.global_label",
                        "全体平均",
                    ),
                    stats.comparison.globalAverage,
                ),
            ),
            stats2Text(
                "Section.stats2.overview.comparison.row.given_build_popularity.unit",
                "いいね/作品",
            ),
            DialogComparisonValueFormat.DECIMAL,
        )
    )
    add(
        DialogComparisonTableRow(
            stats2Text(
                "Section.stats2.overview.comparison.row.give_receive.label",
                "送ったいいねと受けたいいね",
            ),
            stats2Text(
                "Section.stats2.overview.comparison.row.give_receive.desc",
                "応援する側か、される側か",
            ),
            ordered(
                DialogComparisonValue(
                    stats2Text(
                        "Section.stats2.overview.comparison.row.give_receive.received_label",
                        "受けた",
                    ),
                    stats.balance.received.toDouble(),
                ),
                DialogComparisonValue(
                    stats2Text(
                        "Section.stats2.overview.comparison.row.give_receive.given_label",
                        "送った",
                    ),
                    stats.balance.given.toDouble(),
                ),
            ),
            stats2Text(
                "Section.stats2.overview.comparison.row.give_receive.unit",
                "いいね",
            ),
            DialogComparisonValueFormat.COUNT,
        )
    )
    val supportingTotalStr = formatCount(stats.mutualLikes.likedOwnerCount)
    val supportedTotalStr = formatCount(stats.mutualLikes.likerCount)
    val maxTotalLen = maxOf(supportingTotalStr.length, supportedTotalStr.length)
    val supportingTotalPadded = supportingTotalStr.padStart(maxTotalLen, ' ')
    val supportedTotalPadded = supportedTotalStr.padStart(maxTotalLen, ' ')
    val mutualCountStr = formatCount(stats.mutualLikes.pairCount)
    add(
        DialogComparisonTableRow(
            stats2Text("Section.stats2.overview.comparison.row.mutual_rate.label", "相互になっている割合"),
            stats2Text(
                "Section.stats2.overview.comparison.row.mutual_rate.desc",
                "片思いか、応え合えているか",
            ),
            ordered(
                DialogComparisonValue(
                    stats2Text(
                        "Section.stats2.overview.comparison.row.mutual_rate.supporting_label",
                        "応援している側",
                    ),
                    dialogPercentValue(
                        stats.mutualLikes.pairCount,
                        stats.mutualLikes.likedOwnerCount,
                    ),
                    "(${mutualCountStr}/${supportingTotalPadded}人)",
                ),
                DialogComparisonValue(
                    stats2Text(
                        "Section.stats2.overview.comparison.row.mutual_rate.supported_label",
                        "されている側",
                    ),
                    dialogPercentValue(stats.mutualLikes.pairCount, stats.mutualLikes.likerCount),
                    "(${mutualCountStr}/${supportedTotalPadded}人)",
                ),
            ),
            stats2Text("Section.stats2.overview.comparison.row.mutual_rate.unit", "%"),
            DialogComparisonValueFormat.PERCENT,
        )
    )
    val serverReposts = formatCount(stats.comparisonPublicity.reposts)
    val ownReposts = formatCount(stats.publicity.totalReposts)
    val maxRepostLen = maxOf(serverReposts.length, ownReposts.length)
    val serverRepostsPadded = serverReposts.padStart(maxRepostLen, ' ')
    val ownRepostsPadded = ownReposts.padStart(maxRepostLen, ' ')
    add(
        DialogComparisonTableRow(
            stats2Text(
                "Section.stats2.overview.comparison.row.server_publicity.label",
                "宣伝の伸び幅：サーバー全体 vs あなた",
            ),
            stats2Text(
                "Section.stats2.overview.comparison.row.server_publicity.desc",
                "宣伝前後24時間の平均いいね差(伸び幅)を、サーバー全体と比べてどうか",
            ),
            ordered(
                DialogComparisonValue(
                    stats2Text(
                        "Section.stats2.overview.comparison.row.server_publicity.server_label",
                        "サーバー全体の伸び",
                    ),
                    stats.comparisonPublicity.reactionDelta,
                    "(${serverRepostsPadded}回)",
                ),
                DialogComparisonValue(
                    stats2Text(
                        "Section.stats2.overview.comparison.row.server_publicity.own_label",
                        "あなたの伸び",
                    ),
                    stats.publicity.reactionDelta,
                    "(${ownRepostsPadded}回)",
                ),
            ),
            stats2Text(
                "Section.stats2.overview.comparison.row.server_publicity.unit",
                "いいね/回",
            ),
            DialogComparisonValueFormat.DECIMAL,
        )
    )
  }

  if (comparisonRows.isEmpty())
      return listOf(
          dialogStatsSection(
              palette,
              stats2Text("Section.stats2.overview.comparison.title", "比較表"),
              listOf(stats2Text("Section.stats2.overview.comparison.empty", "比較できる建築データはまだありません。")),
              stats2Text("Section.stats2.overview.comparison.empty", "比較できる建築データはまだありません。"),
          )
      )

  val s = stats.summary
  val summaryComp =
      Component.text()
          .style(Style.style().font(DIALOG_FONT).build())
          .append(Component.text("§d◆ あなたの基本サマリー\n"))
          .append(
              Component.text(
                  "§f建築: §e${s.totalOwnBuilds}件 §7| 獲得: §e${formatCount(s.totalReceivedLikes)} §7| 送信: §e${formatCount(s.totalGivenLikes)}\n"
              )
          )
          .append(
              Component.text(
                  "§7直近7日: 獲得 §e+${s.weekReceivedLikes} §7(送った §e+${s.weekGivenLikes}§7) ｜ 直近30日: 獲得 §e+${s.monthReceivedLikes}"
              )
          )
          .hoverEvent(
              net.kyori.adventure.text.event.HoverEvent.showText(
                  Component.text(
                      "§e【累計基本データ】\n§7建築総数: §f${s.totalOwnBuilds}件\n§7累計獲得いいね: §f${s.totalReceivedLikes}\n§7累計送信いいね: §f${s.totalGivenLikes}"
                  )
              )
          )

  val summarySection =
      DialogStatsSection(
          "基本サマリー",
          DialogBody.plainMessage(summaryComp.build(), 560),
          dumpSkipsFirstLine = false,
      )

  val globalMaxLabelAdvance =
      comparisonRows.flatMap { it.values }.maxOf { uniformDialogAdvance(it.label) }
  val compSections = comparisonRows.map { row ->
    val maximum = row.values.maxOfOrNull { it.value } ?: 0.0
    val maxValueWidth = row.values.maxOf { formatComparisonValue(it.value, row).length }

    val component =
        Component.text()
            .style(Style.style().font(DIALOG_FONT).build())
            .append(
                Component.text("§d◆ ${row.title}\n")
                    .hoverEvent(
                        net.kyori.adventure.text.event.HoverEvent.showText(
                            Component.text("§e${row.title}\n§7${row.description}")
                        )
                    )
            )

    row.values.forEachIndexed { index, value ->
      val totalBlocks = 20
      val filledCount =
          if (maximum <= 0.0) 0
          else ((value.value / maximum) * totalBlocks.toDouble()).toInt().coerceIn(0, totalBlocks)
      val remainingCount = totalBlocks - filledCount
      val percent =
          if (maximum <= 0.0) 0 else (value.value / maximum * 100.0).toInt().coerceIn(0, 100)
      val label = dialogFixedLabel(value.label, globalMaxLabelAdvance, fillChar = '　')
      val paddedPercent = percent.toString().padStart(3, ' ')
      val rawValueText = formatComparisonValue(value.value, row)
      val valueText =
          if (maxValueWidth > 0) rawValueText.padStart(maxValueWidth, ' ') else rawValueText

      val isOwn =
          value.label.contains("あなた") ||
              value.label.contains("受けた") ||
              value.label.contains("応援") ||
              value.label.contains("自")
      val labelColor = if (isOwn) "§f" else "§7"
      val valColor = if (isOwn) "§e" else "§7"

      val rowString =
          "${labelColor}${label.fixed}${label.padding} §a${"█".repeat(filledCount)}§8${"█".repeat(remainingCount)} §7${paddedPercent}% §8= ${valColor}${valueText}" +
              (if (value.sample != null) " §7${value.sample}" else "")

      component.append(
          Component.text(rowString)
              .hoverEvent(
                  net.kyori.adventure.text.event.HoverEvent.showText(
                      Component.text(
                          "§e${value.label}: §f${rawValueText} (${paddedPercent.trim()}%)"
                      )
                  )
              )
      )
      if (index < row.values.lastIndex) {
        component.append(Component.newline())
      }
    }

    DialogStatsSection(
        row.title,
        DialogBody.plainMessage(component.build(), 560),
        dumpSkipsFirstLine = true,
    )
  }

  return listOf(summarySection) + compSections
}

private fun formatComparisonValue(value: Double, row: DialogComparisonTableRow): String =
    when (row.valueFormat) {
      DialogComparisonValueFormat.PERCENT -> "${formatAverageCount(value)}${row.unit}"
      DialogComparisonValueFormat.COUNT -> "${formatCount(value.toInt())}${row.unit}"
      DialogComparisonValueFormat.THREE_DECIMAL ->
          String.format(java.util.Locale.ROOT, "%.3f%s", value, row.unit)
      DialogComparisonValueFormat.DECIMAL -> "${formatAverageCount(value)}${row.unit}"
    }

private data class DialogComparisonValue(
    val label: String,
    val value: Double,
    val sample: String? = null,
)
