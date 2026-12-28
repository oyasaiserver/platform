package com.github.srain3.sociallikes.command

import com.github.srain3.sociallikes.stats.SLDataStatsService
import net.kyori.adventure.text.format.NamedTextColor

internal fun dialogSocialSections(
    palette: DialogTextPalette,
    stats: SLDataStatsService.ExtendedStats,
    targetName: String,
): List<DialogStatsSection> {
  return listOf(
      dialogStatsBarSection(
          palette,
          stats2Text("Section.stats2.social.give_receive.title", "もらった数と返した数"),
          stats2Text(
              "Section.stats2.social.give_receive.desc",
              "全期間。受取寄り（受÷送 ${formatRatio(stats.balance.receivePerGiven)}）。",
              mapOf("receive_per_given" to formatRatio(stats.balance.receivePerGiven)),
          ),
          run {
            val receivedText = formatCount(stats.balance.received)
            val givenText = formatCount(stats.balance.given)
            val giveReceiveWidth = maxOf(receivedText.length, givenText.length)
            val giveReceiveReceivedCountPadded = receivedText.padStart(giveReceiveWidth, '\u3000')
            val giveReceiveGivenCountPadded = givenText.padStart(giveReceiveWidth, '\u3000')
            listOf(
                DialogStatsBarRow(
                    stats2Text(
                        "Section.stats2.social.give_receive.received_label",
                        "受けた",
                    ),
                    stats.balance.received.toDouble(),
                    stats2Text(
                        "Section.stats2.social.give_receive.received_value",
                        "${giveReceiveReceivedCountPadded}いいね",
                        mapOf("received_count" to giveReceiveReceivedCountPadded),
                    ),
                    stats2Text(
                        "Section.stats2.social.give_receive.received_hover",
                        "$targetName の建築が受けたいいね",
                        mapOf("target_name" to targetName),
                    ),
                    NamedTextColor.AQUA,
                ),
                DialogStatsBarRow(
                    stats2Text(
                        "Section.stats2.social.give_receive.given_label",
                        "送った",
                    ),
                    stats.balance.given.toDouble(),
                    stats2Text(
                        "Section.stats2.social.give_receive.given_value",
                        "${giveReceiveGivenCountPadded}いいね",
                        mapOf("given_count" to giveReceiveGivenCountPadded),
                    ),
                    stats2Text(
                        "Section.stats2.social.give_receive.given_hover",
                        "$targetName が相手の建築へ送ったいいね",
                        mapOf("target_name" to targetName),
                    ),
                    NamedTextColor.GREEN,
                ),
            )
          },
          stats2Text(
              "Section.stats2.social.give_receive.empty",
              "いいねの送受信データはまだありません。",
          ),
      ),
      dialogStatsRankingSection(
          palette,
          stats2Text("Section.stats2.social.mutual.title", "送った順の相互いいね"),
          stats2Text(
              "Section.stats2.social.mutual.desc",
              "棒＝あなたが押したいいね。常連サポーター(受けた側)との対比。",
          ),
          stats.mutualLikes.pairs
              .sortedByDescending { it.likesGiven }
              .map { row ->
                DialogStatsRankingRow(
                    dialogPlayerName(row.playerUuid, stats.playerNames),
                    row.likesGiven,
                    stats2Text(
                        "Section.stats2.social.mutual.value",
                        "${formatCount(row.likesGiven)}いいね",
                        mapOf("given_count" to formatCount(row.likesGiven)),
                    ),
                    stats2Text(
                        "Section.stats2.social.mutual.hover",
                        "あなたが送ったいいね",
                    ),
                )
              },
          stats2Text("Section.stats2.social.mutual.empty", "まだ相互いいねペアはありません。"),
      ),
      dialogStatsRankingSection(
          palette,
          stats2Text("Section.stats2.social.regular_supporters.title", "常連サポーター"),
          stats2Text(
              "Section.stats2.social.regular_supporters.desc",
              "あなたの建築へ複数回いいねした人。",
          ),
          stats.regularSupporters.map { row ->
            DialogStatsRankingRow(
                dialogPlayerName(row.playerUuid, stats.playerNames),
                row.likeCount,
                stats2Text(
                    "Section.stats2.social.regular_supporters.value",
                    "${formatCount(row.likeCount)}いいね",
                    mapOf("like_count" to formatCount(row.likeCount)),
                ),
                stats2Text(
                    "Section.stats2.social.regular_supporters.hover",
                    "あなたの建築へ送ったいいね",
                ),
            )
          },
          stats2Text(
              "Section.stats2.social.regular_supporters.empty",
              "$targetName の建築への常連サポーターはまだいません。",
              mapOf("target_name" to targetName),
          ),
      ),
      dialogStatsVerticalBarSection(
          palette,
          stats2Text("Section.stats2.social.repeater.title", "リピーター率"),
          null,
          dialogCategoricalSeries(
              listOf(
                  SLDataStatsService.AgeBucket(
                      stats2Text(
                          "Section.stats2.social.repeater.repeater_label",
                          "リピーター",
                      ),
                      stats.repeaterRate.repeaterCount,
                  ),
                  SLDataStatsService.AgeBucket(
                      stats2Text(
                          "Section.stats2.social.repeater.first_only_label",
                          "1回のみ",
                      ),
                      (stats.repeaterRate.uniqueLikerCount - stats.repeaterRate.repeaterCount)
                          .coerceAtLeast(0),
                  ),
              )
          ),
          stats2Text(
              "Section.stats2.social.repeater.note",
              "${formatDialogPercent(stats.repeaterRate.repeaterCount, stats.repeaterRate.uniqueLikerCount)} が2作品以上にいいね。",
              mapOf(
                  "repeater_rate" to
                      formatDialogPercent(
                          stats.repeaterRate.repeaterCount,
                          stats.repeaterRate.uniqueLikerCount,
                      )
              ),
          ),
          showAllXAxisLabels = true,
      ),
      dialogStatsRankingSection(
          palette,
          stats2Text("Section.stats2.social.fastest_supporters.title", "最速サポーター ⏱"),
          stats2Text(
              "Section.stats2.social.fastest_supporters.subtitle",
              "対象: いいね時刻が揃った自作品 ${formatCount(stats.fastestSupporterBuildCount)}作品",
              mapOf(
                  "fastest_supporter_build_count" to formatCount(stats.fastestSupporterBuildCount)
              ),
          ),
          stats.fastestSupporters.map { row ->
            DialogStatsRankingRow(
                dialogPlayerName(row.playerUuid, stats.playerNames),
                row.count,
                stats2Text(
                    "Section.stats2.social.fastest_supporters.value",
                    "${formatCount(row.count)}回",
                    mapOf("fastest_count" to formatCount(row.count)),
                ),
                stats2Text(
                    "Section.stats2.social.fastest_supporters.hover",
                    "最速でいいねした作品数",
                ),
            )
          },
          stats2Text(
              "Section.stats2.social.fastest_supporters.empty",
              "$targetName の新作への最速サポーターデータはまだありません。",
              mapOf("target_name" to targetName),
          ),
      ),
      dialogStatsBarSection(
          palette,
          stats2Text("Section.stats2.publicity.effect.title", "宣伝効果（前後24時間）⏱"),
          stats2Text(
              "Section.stats2.publicity.effect.desc",
              "あなたの建築のリポスト ${formatCount(stats.publicity.totalReposts)}回。前後24時間平均（差 ${formatSignedAverage(stats.publicity.reactionDelta)}件）。\n宣伝＝10ポイント（P）を消費して建築を再表示する機能。他人のリポスト分も含みます。",
              mapOf(
                  "total_reposts" to formatCount(stats.publicity.totalReposts),
                  "reaction_delta" to formatSignedAverage(stats.publicity.reactionDelta),
              ),
          ),
          listOf(
              DialogStatsBarRow(
                  stats2Text(
                      "Section.stats2.publicity.effect.after_label",
                      "宣伝後",
                  ),
                  stats.publicity.publicityReactionAverage,
                  stats2Text(
                      "Section.stats2.publicity.effect.after_value",
                      "${formatAverageCount(stats.publicity.publicityReactionAverage)}いいね/回",
                      mapOf(
                          "after_average" to
                              formatAverageCount(stats.publicity.publicityReactionAverage)
                      ),
                  ),
                  stats2Text(
                      "Section.stats2.publicity.effect.after_hover",
                      "リポスト後24時間の平均",
                  ),
                  NamedTextColor.GREEN,
              ),
              DialogStatsBarRow(
                  stats2Text(
                      "Section.stats2.publicity.effect.before_label",
                      "宣伝前",
                  ),
                  stats.publicity.normalReactionAverage,
                  stats2Text(
                      "Section.stats2.publicity.effect.before_value",
                      "${formatAverageCount(stats.publicity.normalReactionAverage)}いいね/回",
                      mapOf(
                          "before_average" to
                              formatAverageCount(stats.publicity.normalReactionAverage)
                      ),
                  ),
                  stats2Text(
                      "Section.stats2.publicity.effect.before_hover",
                      "リポスト前24時間の平均",
                  ),
                  NamedTextColor.GREEN,
              ),
          ),
          stats2Text(
              "Section.stats2.publicity.effect.empty",
              "このプレイヤーの建築には、まだ宣伝履歴がありません。",
          ),
      ),
      dialogStatsBarSection(
          palette,
          stats2Text(
              "Section.stats2.publicity.recurring.title",
              "複数回宣伝の反応変化（イベント分析）⏱",
          ),
          stats2Text(
              "Section.stats2.publicity.recurring.desc",
              "反応増加の大きい順。各作品のリポスト前後24時間平均。",
          ),
          stats.publicity.recurringBuilds.let { builds ->
            val recurringMaxAvgLen =
                builds
                    .flatMap {
                      listOf(
                          formatAverageCount(it.normalReactionAverage).length,
                          formatAverageCount(it.publicityReactionAverage).length,
                      )
                    }
                    .maxOfOrNull { it } ?: 3
            builds.flatMap { row ->
              val titleFull = compactDialogText(toDialogFullWidth(row.title), 8).padEnd(8, '　')
              val beforeVal =
                  formatAverageCount(row.normalReactionAverage).padStart(recurringMaxAvgLen, ' ')
              val afterVal =
                  formatAverageCount(row.publicityReactionAverage).padStart(recurringMaxAvgLen, ' ')
              listOf(
                  DialogStatsBarRow(
                      stats2Text(
                          "Section.stats2.publicity.recurring.before_label",
                          "${titleFull}　前",
                          mapOf("build_title" to titleFull),
                      ),
                      row.normalReactionAverage,
                      stats2Text(
                          "Section.stats2.publicity.recurring.before_value",
                          "前$beforeVal",
                          mapOf("before_average" to beforeVal),
                      ),
                      "SL ID #${row.buildId} / ${row.title}",
                      NamedTextColor.GRAY,
                  ),
                  DialogStatsBarRow(
                      stats2Text(
                          "Section.stats2.publicity.recurring.after_label",
                          "${titleFull}　後",
                          mapOf("build_title" to titleFull),
                      ),
                      row.publicityReactionAverage,
                      stats2Text(
                          "Section.stats2.publicity.recurring.after_value",
                          "後$afterVal",
                          mapOf("after_average" to afterVal),
                      ),
                      "SL ID #${row.buildId} / ${row.title}",
                      NamedTextColor.GREEN,
                  ),
              )
            }
          },
          stats2Text(
              "Section.stats2.publicity.recurring.empty",
              "複数回宣伝された建築はまだありません。",
          ),
      ),
      dialogStatsBarSection(
          palette,
          stats2Text("Section.stats2.publicity.top_builds.title", "宣伝回数ランキング Top5"),
          stats2Text(
              "Section.stats2.publicity.top_builds.desc",
              "宣伝回数の多い順。あなたの建築のリポスト履歴。",
          ),
          stats.publicity.topBuilds.map { row ->
            DialogStatsBarRow(
                dialogBuildTitleLabel(row.title),
                row.publicityCount.toDouble(),
                stats2Text(
                    "Section.stats2.publicity.top_builds.value",
                    "${formatCount(row.publicityCount)}回",
                    mapOf("publicity_count" to formatCount(row.publicityCount)),
                ),
                "SL ID #${row.buildId} / ${row.title}",
                NamedTextColor.GREEN,
            )
          },
          stats2Text("Section.stats2.publicity.top_builds.empty", "まだ宣伝された建築はありません。"),
      ),
  )
}
