package com.github.srain3.sociallikes.command

import com.github.srain3.sociallikes.stats.SLDataStatsService

internal fun dialogServerSections(
    palette: DialogTextPalette,
    stats: SLDataStatsService.ExtendedStats,
    includeLifeWorld: Boolean,
): List<DialogStatsSection> {
  return listOf(
      dialogStatsRankingSection(
          palette,
          stats2Text(
              "Section.stats2.server.top_creators.title",
              "制作者ランキング Top5（サーバー全体）",
          ),
          stats2Text(
              "Section.stats2.server.top_creators.desc",
              "全期間で最もいいねを集めている制作者。",
          ),
          stats.globalTopCreators.map { row ->
            DialogStatsRankingRow(
                dialogPlayerName(row.ownerUuid, stats.playerNames),
                row.count,
                stats2Text(
                    "Section.stats2.server.top_creators.value",
                    "${formatCount(row.count)}いいね",
                    mapOf("like_count" to formatCount(row.count)),
                ),
                stats2Text(
                    "Section.stats2.server.top_creators.hover",
                    "受け取った累計いいね数",
                ),
            )
          },
          stats2Text(
              "Section.stats2.server.top_creators.empty",
              "制作者ランキングデータはまだありません。",
          ),
      ),
      dialogStatsRankingSection(
          palette,
          stats2Text(
              "Section.stats2.server.first_likers.title",
              "全体の一番乗りランキング（押した人）⏱",
          ),
          stats2Text(
              "Section.stats2.server.first_likers.subtitle",
              "対象: いいね時刻が揃った建築 ${formatCount(stats.reliableTimestampPopulation.completeLikedBuildCount)}件",
              mapOf(
                  "complete_liked_build_count" to
                      formatCount(stats.reliableTimestampPopulation.completeLikedBuildCount)
              ),
          ),
          stats.globalFirstLikers.map { row ->
            DialogStatsRankingRow(
                dialogPlayerName(row.playerUuid, stats.playerNames),
                row.count,
                stats2Text(
                    "Section.stats2.server.first_likers.value",
                    "${formatCount(row.count)}回",
                    mapOf("first_like_count" to formatCount(row.count)),
                ),
                stats2Text(
                    "Section.stats2.server.first_likers.hover",
                    "一番乗り回数",
                ),
            )
          },
          stats2Text("Section.stats2.server.first_likers.empty", "まだ一番乗りデータはありません。"),
      ),
      dialogStatsRankingSection(
          palette,
          stats2Text(
              "Section.stats2.server.world_ratio.title",
              "ワールド別のいいねレシオ${if (includeLifeWorld) "（ライフ含む）" else "（ライフ除外）"}",
              mapOf(
                  "life_world_suffix" to
                      if (includeLifeWorld)
                          stats2Text(
                              "Section.stats2.server.world_ratio.life_included_suffix",
                              "（ライフ含む）",
                          )
                      else
                          stats2Text(
                              "Section.stats2.server.world_ratio.life_excluded_suffix",
                              "（ライフ除外）",
                          )
              ),
          ),
          stats2Text(
              "Section.stats2.server.world_ratio.desc",
              "ライフ＝生活ワールド（lifeworld）。受÷押の高い順・上位10ワールド。",
          ),
          stats.worldReactions.take(10).let { worldRows ->
            val maxRatioLen = worldRows.maxOfOrNull { formatRatio(it.likeRatio ?: 0.0).length } ?: 5
            worldRows.map { row ->
              val ratio = row.likeRatio ?: 0.0
              val ratioStr = formatRatio(ratio).padStart(maxRatioLen, ' ')
              DialogStatsRankingRow(
                  row.worldName,
                  (ratio * 100.0).toInt().coerceAtLeast(0),
                  stats2Text(
                      "Section.stats2.server.world_ratio.value",
                      "受÷押 $ratioStr",
                      mapOf("like_ratio" to ratioStr),
                  ),
                  stats2Text(
                      "Section.stats2.server.world_ratio.hover",
                      "いいねレシオ",
                  ),
              )
            }
          },
          stats2Text(
              "Section.stats2.server.world_ratio.empty",
              "押したいいねを持つワールドはまだありません。",
          ),
      ),
      dialogStatsRankingSection(
          palette,
          stats2Text("Section.stats2.server.weekly_owners.title", "今週いいねした制作者 ⏱"),
          stats2Text(
              "Section.stats2.server.weekly_owners.desc",
              "今週、あなたがいいねした建築の制作者。送ったいいね数の多い順。",
          ),
          stats.weeklyLikedOwners.map { row ->
            DialogStatsRankingRow(
                dialogPlayerName(row.ownerUuid, stats.playerNames),
                row.count,
                stats2Text(
                    "Section.stats2.server.weekly_owners.value",
                    "${formatCount(row.count)}いいね",
                    mapOf("like_count" to formatCount(row.count)),
                ),
                stats2Text(
                    "Section.stats2.server.weekly_owners.hover",
                    "今週送ったいいね",
                ),
            )
          },
          stats2Text(
              "Section.stats2.server.weekly_owners.empty",
              "今週いいねした制作者データはありません。",
          ),
      ),
      dialogStatsVerticalBarSection(
          palette,
          stats2Text("Section.stats2.server.weekly_likes.title", "週次いいね（サーバー全体）"),
          stats2Text(
              "Section.stats2.server.weekly_likes.desc",
              "直近${stats.weekly.buckets.size}週。",
              mapOf("weekly_bucket_count" to stats.weekly.buckets.size),
          ),
          stats.weekly,
          // 2026-08-17: 週と週の間が広すぎて見づらいというユーザー指摘により、横方向スケールを
          // 落として棒幅・間隔を縮小(コンパクト化)する。
          horizontalScaleOverride = 1,
      ),
  )
}
