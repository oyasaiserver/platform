@file:Suppress("UnstableApiUsage")

package com.github.srain3.sociallikes.command

import com.github.srain3.sociallikes.stats.SLDataStatsService
import com.github.srain3.sociallikes.stats.SLDataStatsService.LikeSeries
import com.github.srain3.sociallikes.stats.SLDataStatsService.Period
import io.papermc.paper.registry.data.dialog.body.DialogBody
import java.time.LocalDate
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.Style
import org.bukkit.Bukkit

internal fun dialogStatsVerticalBarSection(
    palette: DialogTextPalette,
    title: String,
    scope: String?,
    series: LikeSeries,
    note: String? = null,
    incompleteBucketIndices: Set<Int> = emptySet(),
    showAllXAxisLabels: Boolean = false,
    horizontalScaleOverride: Int? = null,
): DialogStatsSection {
  var renderConfig = currentDialogRenderConfig().withWidthStyle(DialogWidthStyle.ASCII_LOW)
  if (horizontalScaleOverride != null) {
    renderConfig = renderConfig.withLargeHorizontalScale(horizontalScaleOverride)
  }
  val graph =
      buildDialogGraph(
          series,
          DialogGraphSize.LARGE,
          renderConfig,
          incompleteBucketIndices,
          showAllXAxisLabels = showAllXAxisLabels,
          axisMaxOverride = SLDataStatsService.niceMax(series.peak),
      )
  var component =
      Component.empty()
          .style(Style.style().font(DIALOG_FONT).build())
          .append(Component.text("$title\n", NamedTextColor.LIGHT_PURPLE))
  if (scope != null) component = component.append(Component.text("$scope\n", palette.secondary))
  component = component.append(graph.component)
  if (note != null) component = component.append(Component.text("\n$note", palette.secondary))
  return DialogStatsSection(
      title,
      DialogBody.plainMessage(component, 560),
      dumpSkipsFirstLine = true,
  )
}

internal fun dialogCategoricalSeries(buckets: List<SLDataStatsService.AgeBucket>): LikeSeries =
    LikeSeries(
        Period.MONTH,
        buckets.mapIndexed { index, bucket ->
          SLDataStatsService.LikeBucket(
              bucket.label,
              LocalDate.of(2000, 1, 1).plusDays(index.toLong()),
              bucket.count,
          )
        },
    )

internal fun dialogAgeCategoricalSeries(buckets: List<SLDataStatsService.AgeBucket>): LikeSeries =
    dialogCategoricalSeries(buckets)

// 2026-08-17: 初速をテキストからグラフへ変更(ユーザー要望)。
// 2026-08-17: 初速のバケット境界は実データの最大値に応じて動的に決まる(SLDataStatsService.kt
// bucketInitialLikeSpeed参照)ため、固定の翻訳キーには対応させられない。ラベルはそのまま使う。
internal fun dialogInitialSpeedCategoricalSeries(
    buckets: List<SLDataStatsService.AgeBucket>
): LikeSeries = dialogCategoricalSeries(buckets)

internal fun dialogMemorialSection(
    stats: SLDataStatsService.ExtendedStats,
): DialogStatsSection {
  val m = stats.memorial
  val firstLikerName = m.firstLikerUuid?.let { stats.playerNames[it] ?: it } ?: "未記録"
  val firstMutualName = m.firstMutualPlayerUuid?.let { stats.playerNames[it] ?: it } ?: "なし"

  val firstBuildText =
      if (m.firstBuildId != null)
          "#${m.firstBuildId} 『${m.firstBuildTitle ?: "無題"}』 (${m.firstBuildCreated ?: "初期"})"
      else "なし"

  val longTailText =
      if (m.longTailBuildId != null)
          "#${m.longTailBuildId} 『${m.longTailBuildTitle ?: "無題"}』 (築${m.longTailDays}日後)"
      else "なし"

  val comp =
      Component.text()
          .style(Style.style().font(DIALOG_FONT).build())
          .append(Component.text("§d◆ 原点の足跡・メモリアル\n"))
          .append(Component.text("§7第1号建築: §f$firstBuildText\n"))
          .append(Component.text("§7最初のファン: §e$firstLikerName §7(初いいね)\n"))
          .append(Component.text("§7最初の盟友: §e$firstMutualName §7(初相互)\n"))
          .append(Component.text("§7ロングセラー殿堂: §a$longTailText §7(直近30日にも反応)"))
          .hoverEvent(
              net.kyori.adventure.text.event.HoverEvent.showText(
                  Component.text("§e【原点の足跡】\n§7あなたの最古の建築や、初めていいねを交わした記念すべき記録です。")
              )
          )

  return DialogStatsSection(
      "メモリアル",
      DialogBody.plainMessage(comp.build(), 560),
      dumpSkipsFirstLine = false,
  )
}

internal fun dialogDistributionCategoricalSeries(
    buckets: List<SLDataStatsService.AgeBucket>,
): LikeSeries =
    LikeSeries(
        Period.MONTH,
        buckets.mapIndexed { index, bucket ->
          SLDataStatsService.LikeBucket(
              bucket.label,
              LocalDate.of(2000, 1, 1).plusDays(index.toLong()),
              bucket.count,
          )
        },
    )

internal fun streakTitle(streak: SLDataStatsService.StreakStats): String =
    when {
      streak.currentDays >= 30 || streak.longestDays >= 60 ->
          stats2Text(
              "Section.stats2.given.streak.legendary_title",
              "称号: 伝説の継続者",
          )
      streak.currentDays >= 14 || streak.longestDays >= 30 ->
          stats2Text(
              "Section.stats2.given.streak.habit_keeper_title",
              "称号: 習慣の守り手",
          )
      streak.currentDays >= 7 || streak.longestDays >= 14 ->
          stats2Text(
              "Section.stats2.given.streak.weekly_supporter_title",
              "称号: 週刊サポーター",
          )
      streak.currentDays >= 3 || streak.longestDays >= 7 ->
          stats2Text("Section.stats2.given.streak.sprout_title", "称号: 継続の芽")
      streak.longestDays >= 1 ->
          stats2Text(
              "Section.stats2.given.streak.first_step_title",
              "称号: はじめの一歩",
          )
      else -> stats2Text("Section.stats2.given.streak.future_title", "称号: これから")
    }

/**
 * 2026-08-17: `reliablePublishedScope`はサーバー全体の建築数を返すため、この対象プレイヤーだけの
 * `stats.ageDistribution.received`(棒グラフの実データ)の件数と食い違っていた(ユーザー指摘)。
 * グラフの合計と一致する母集団(このプレイヤーの建築が受けたいいねの件数)を返す。
 */
internal fun dialogAgeDistributionScope(stats: SLDataStatsService.ExtendedStats): String {
  val count = stats.ageDistribution.received.sumOf { it.count }
  return stats2Text(
      "Section.stats2.builds.age.subtitle",
      "対象: 2026/7/2以降に公開したあなたの建築が受けたいいね ${formatCount(count)}件",
      mapOf("age_target_count" to formatCount(count)),
  )
}

internal fun dialogRhythmScope(stats: SLDataStatsService.ActivityRhythmStats): String =
    stats2Text(
        "Section.stats2.given.activity_rhythm.subtitle",
        "対象: いいね時刻がある送ったいいね ${formatCount(stats.weekdayCounts.flatten().sum())}件",
        mapOf("timestamped_given_count" to formatCount(stats.weekdayCounts.flatten().sum())),
    )

internal fun dialogGivenTimestampScope(stats: SLDataStatsService.ExtendedStats): String =
    stats2Text(
        "Section.stats2.given.personal_best.subtitle",
        dialogRhythmScope(stats.activityRhythm),
        mapOf(
            "timestamped_given_count" to
                formatCount(stats.activityRhythm.weekdayCounts.flatten().sum())
        ),
    )

// 2026-08-17: 「更新履歴」(→で連結した複数件)ではなく「現在の自己ベスト」の表に変更(ユーザー要望)。
// 各粒度の最後の更新(=現在の最高値)だけを表示する。calculatePersonalBestHistory自体は変更不要
// (履歴リストの最後の要素がそのまま現在の自己ベストになるため)。
internal fun dialogPersonalBestRows(history: SLDataStatsService.PersonalBestHistory): List<String> =
    listOf(
        stats2Text(
            "Section.stats2.given.personal_best.daily_row",
            "日別: ${dialogCurrentBestText(history.daily)}",
            mapOf("best_record" to dialogCurrentBestText(history.daily)),
        ),
        stats2Text(
            "Section.stats2.given.personal_best.weekly_row",
            "週別: ${dialogCurrentBestText(history.weekly)}",
            mapOf("best_record" to dialogCurrentBestText(history.weekly)),
        ),
        stats2Text(
            "Section.stats2.given.personal_best.monthly_row",
            "月別: ${dialogCurrentBestText(history.monthly)}",
            mapOf("best_record" to dialogCurrentBestText(history.monthly)),
        ),
    )

private fun dialogCurrentBestText(records: List<SLDataStatsService.PersonalBestRecord>): String {
  val best =
      records.lastOrNull()
          ?: return stats2Text("Section.stats2.given.personal_best.no_record", "なし")
  return stats2Text(
      "Section.stats2.given.personal_best.record",
      "${best.label} ${formatCount(best.count)}件",
      mapOf("period_label" to best.label, "like_count" to formatCount(best.count)),
  )
}

internal fun dialogPlayerName(uuidText: String, playerNames: Map<String, String>): String {
  val uuid = parseUuid(uuidText)
  val resolvedName =
      uuid?.let { Bukkit.getPlayer(it)?.name }
          ?: playerNames[uuidText]
          ?: uuid?.let { runCatching { Bukkit.getOfflinePlayer(it).name }.getOrNull() }
          ?: uuidText.take(8)
  return compactDialogText(
      resolvedName.removePrefix("."),
      18,
  )
}
