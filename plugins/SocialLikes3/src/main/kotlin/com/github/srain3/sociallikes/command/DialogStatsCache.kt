package com.github.srain3.sociallikes.command

import com.github.srain3.sociallikes.stats.SLDataStatsService
import com.github.srain3.sociallikes.stats.SLDataStatsService.RankingPeriod
import java.util.UUID

private data class StatsCacheKey(
    val targetUuid: UUID,
    val includeLifeWorld: Boolean,
    val period: RankingPeriod,
)

private data class CachedExtendedStats(
    val stats: SLDataStatsService.ExtendedStats,
    val cachedAt: Long,
)

private val playerStatsCache =
    java.util.concurrent.ConcurrentHashMap<StatsCacheKey, CachedExtendedStats>()

internal fun getOrLoadExtendedStats(
    targetUuid: UUID,
    includeLifeWorld: Boolean,
    period: RankingPeriod = RankingPeriod.ALL,
    forceReload: Boolean = false,
): SLDataStatsService.ExtendedStats {
  val now = System.currentTimeMillis()
  val key = StatsCacheKey(targetUuid, includeLifeWorld, period)
  val cached = playerStatsCache[key]
  if (!forceReload && cached != null && (now - cached.cachedAt) < 30_000L) {
    return cached.stats
  }
  val stats =
      SLDataStatsService.loadExtendedStats(targetUuid.toString(), 5, includeLifeWorld, period)
  playerStatsCache[key] = CachedExtendedStats(stats, now)
  return stats
}
