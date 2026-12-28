package com.github.srain3.sociallikes.command

import com.github.srain3.sociallikes.stats.SLDataStatsService

internal fun dialogPersonalSections(
    palette: DialogTextPalette,
    stats: SLDataStatsService.ExtendedStats,
    targetName: String,
): List<DialogStatsSection> {
  val bodyWidth = 560
  fun scopedRows(scope: String?, rows: List<String>, emptyMessage: String): List<String> =
      listOfNotNull(scope) + if (rows.isEmpty()) listOf(emptyMessage) else rows
  return listOf(
      dialogMemorialSection(stats),
      dialogStatsVerticalBarSection(
          palette,
          "作品ごとのいいね獲得分布 ⏱",
          "対象: あなたの全建築 ${formatCount(stats.summary.totalOwnBuilds)}件（獲得いいね数ごとの作品数）",
          dialogDistributionCategoricalSeries(stats.likeDistribution.buckets),
          null,
          showAllXAxisLabels = true,
      ),
      dialogStatsRankingSection(
          palette,
          stats2Text("Section.stats2.builds.top_builds.title", "建築Top5"),
          null,
          stats.ownBuilds.map { row ->
            DialogStatsRankingRow(
                row.title,
                row.likeCount,
                stats2Text(
                    "Section.stats2.builds.top_builds.value",
                    "${formatCount(row.likeCount)}いいね",
                    mapOf("like_count" to formatCount(row.likeCount)),
                ),
                "SL ID #${row.buildId} / ${row.title}",
            )
          },
          stats2Text(
              "Section.stats2.builds.top_builds.empty",
              "$targetName の建築Top5はまだありません。",
              mapOf("target_name" to targetName),
          ),
          displayNameFormatter = ::dialogBuildTitleDisplayName,
      ),
      dialogStatsVerticalBarSection(
          palette,
          stats2Text("Section.stats2.builds.age.title", "いいねが付くまでの日数 ⏱"),
          dialogAgeDistributionScope(stats),
          dialogAgeCategoricalSeries(stats.ageDistribution.received),
          stats2Text(
              "Section.stats2.builds.age.note",
              "建築の公開時刻から、本人以外が初めていいねした時刻までの日数。「公開から今日まで」の経過日数ではありません。",
          ),
          showAllXAxisLabels = true,
      ),
      stats.initialLikeSpeed?.let { speed ->
        dialogStatsVerticalBarSection(
            palette,
            stats2Text("Section.stats2.builds.initial_speed.title", "初速（初いいねまで）⏱"),
            stats2Text(
                "Section.stats2.builds.initial_speed.range",
                "最短 ${formatDialogDuration(speed.minimumMillis)} / 中央値 ${formatDialogDuration(speed.medianMillis)} / 最長 ${formatDialogDuration(speed.maximumMillis)} / 平均 ${formatDialogDuration(speed.averageMillis)}",
                mapOf(
                    "minimum_duration" to formatDialogDuration(speed.minimumMillis),
                    "median_duration" to formatDialogDuration(speed.medianMillis),
                    "maximum_duration" to formatDialogDuration(speed.maximumMillis),
                    "average_duration" to formatDialogDuration(speed.averageMillis),
                ),
            ),
            dialogInitialSpeedCategoricalSeries(speed.speedBuckets),
            stats2Text(
                "Section.stats2.builds.initial_speed.coverage",
                "対象 ${formatCount(speed.targetBuildCount)}作品 / 計測 ${formatCount(speed.measuredBuildCount)}作品。本人いいねは除外。",
                mapOf(
                    "target_build_count" to formatCount(speed.targetBuildCount),
                    "measured_build_count" to formatCount(speed.measuredBuildCount),
                ),
            ),
            showAllXAxisLabels = true,
        )
      }
          ?: dialogStatsSection(
              palette,
              stats2Text("Section.stats2.builds.initial_speed.title", "初速（初いいねまで）⏱"),
              listOf(
                  stats2Text(
                      "Section.stats2.builds.initial_speed.empty",
                      "$targetName の作品で、2026/7/2以降に本人以外の初いいね時刻を持つデータはまだありません。",
                      mapOf("target_name" to targetName),
                  )
              ),
              stats2Text(
                  "Section.stats2.builds.initial_speed.empty",
                  "$targetName の作品で、本人以外の初いいね時刻を持つデータはまだありません。",
                  mapOf("target_name" to targetName),
              ),
          ),
      dialogActivityHeatmapSection(
          palette,
          stats2Text("Section.stats2.given.activity_rhythm.title", "活動リズム（JST）⏱"),
          dialogRhythmScope(stats.activityRhythm),
          stats.activityRhythm,
          stats2Text(
              "Section.stats2.given.activity_rhythm.empty",
              "いいねした時刻のデータはまだありません。",
          ),
      ),
      dialogStatsVerticalBarSection(
          palette,
          stats2Text(
              "Section.stats2.given.monthly_pace.title",
              "月別ペース変化（送ったいいね）⏱",
          ),
          stats2Text(
              "Section.stats2.given.monthly_pace.note",
              "色が違う棒＝集計途中の当月。完了月との比較には使いません。（セルにカーソルを合わせると件数を表示）",
          ),
          stats.monthlyGiven.series,
          incompleteBucketIndices = setOfNotNull(stats.monthlyGiven.incompleteBucketIndex),
      ),
      dialogStatsSection(
          palette,
          stats2Text("Section.stats2.given.personal_best.title", "自己ベスト（送ったいいね）⏱"),
          scopedRows(
              dialogGivenTimestampScope(stats),
              dialogPersonalBestRows(stats.personalBestHistory),
              stats2Text(
                  "Section.stats2.given.personal_best.empty",
                  "日・週・月の自己ベスト更新はまだありません。",
              ),
          ),
          stats2Text(
              "Section.stats2.given.personal_best.empty",
              "日・週・月の自己ベスト更新はまだありません。",
          ),
      ),
      dialogStatsSection(
          palette,
          stats2Text("Section.stats2.given.streak.title", "送ったいいね継続日数⏱"),
          scopedRows(
              stats2Text(
                  "Section.stats2.given.streak.subtitle",
                  dialogGivenTimestampScope(stats),
                  mapOf(
                      "timestamped_given_count" to
                          formatCount(stats.activityRhythm.weekdayCounts.flatten().sum())
                  ),
              ),
              listOf(
                  stats2Text(
                      "Section.stats2.given.streak.summary",
                      "現在 ${formatCount(stats.givenStreak.currentDays)}日連続 / 最長 ${formatCount(stats.givenStreak.longestDays)}日 — ${streakTitle(stats.givenStreak)}",
                      mapOf(
                          "current_days" to formatCount(stats.givenStreak.currentDays),
                          "longest_days" to formatCount(stats.givenStreak.longestDays),
                          "streak_title" to streakTitle(stats.givenStreak),
                      ),
                  ),
              ),
              stats2Text("Section.stats2.given.streak.empty", "日次いいねデータはまだありません。"),
          ),
          stats2Text("Section.stats2.given.streak.empty", "日次いいねデータはまだありません。"),
      ),
  )
}
