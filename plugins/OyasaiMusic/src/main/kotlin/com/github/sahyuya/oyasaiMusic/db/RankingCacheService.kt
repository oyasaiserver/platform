package com.github.sahyuya.oyasaiMusic.db

import com.github.sahyuya.oyasaiMusic.OyasaiMusic
import com.google.gson.GsonBuilder
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFileAttributeView
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import java.util.logging.Logger
import org.bukkit.Bukkit

/**
 * ランキング表示1件分（キャッシュJSONにもそのまま保存される）。
 *
 * @param recordMaterial 楽曲ランキングのみ設定される（バニラのレコード素材名）。 フォロワーランキング(FOLLOWERS)はnull。メインメニューのアイコン表示に使う
 *   （GUIフェーズで追加: 以前は楽曲アイコンが常に汎用ディスクだったため）。
 */
data class RankingEntryDto(
    val rank: Int,
    val songId: Long?,
    val title: String?,
    val authorUuid: String,
    val authorName: String,
    val score: Long,
    val recordMaterial: String? = null,
    val recordIdentity: String? = null,
)

/** ある期間(日間/週間/総合)におけるランキングスナップショット。 */
data class RankingSnapshot(
    val generatedAtEpochSec: Long,
    /** 表示用の期間ラベル（例: "2026-07-14" や "2026-07-06〜2026-07-12"、総合は"総合"固定）。 */
    val periodLabel: String,
    val entries: Map<RankingMetric, List<RankingEntryDto>>,
)

/** ranking_cache.json の保存形式。境界チェック用に最終集計日を併せて保持する。 */
internal data class RankingCacheFile(
    val daily: RankingSnapshot? = null,
    val weekly: RankingSnapshot? = null,
    val total: RankingSnapshot? = null,
    val lastDailyBoundaryEpochDay: Long? = null,
    val lastWeeklyBoundaryEpochDay: Long? = null,
)

/**
 * メインメニュー「①ランキング」の集計スケジューリングとキャッシュ管理（サヒュヤ氏の指示に基づく）。
 * - 日間: 毎日0時に「前日」分を集計してキャッシュ（表示は常に確定済みの前日結果）。
 * - 週間: 毎週月曜0時に「前週(月〜日)」分を集計してキャッシュ。
 * - 総合: 期間の窓なし（全期間累計）。30分ごとに再集計。
 * - 各ランキングは7位まで。いいね・再生・お気に入り・フォロワー・作者別レコード総売上を集計する。
 *
 * 集計結果は `plugins/OyasaiMusic/ranking_cache.json` へ保存し、GUI表示のたびに再集計しない。
 * サーバー停止中に日付/週の境界を跨いでいた場合は、起動時のチェックで追いついて再集計する。
 *
 * 注意: JSON化には [com.google.gson.Gson]（Paper/Spigotサーバーに同梱されているライブラリ）を
 * そのまま利用しており、build.gradle.ktsへの追加依存は不要な想定。 タイムゾーンはサーバーのシステムデフォルト([ZoneId.systemDefault])を使用するため、
 * 実行サーバーの時刻設定が日本時間と異なる場合は要調整。
 */
class RankingCacheService(
    private val plugin: OyasaiMusic,
    private val rankingRepository: RankingRepository,
) {

  private val cache =
      RankingCache(
          File(plugin.dataFolder, "ranking_cache.json"),
          plugin.logger,
          { task -> Bukkit.getScheduler().runTaskAsynchronously(plugin, task) },
          ::buildSnapshot,
          ::finishRestores,
      )

  val dailySnapshot: RankingSnapshot?
    get() = cache.state.daily

  val weeklySnapshot: RankingSnapshot?
    get() = cache.state.weekly

  val totalSnapshot: RankingSnapshot?
    get() = cache.state.total

  private val hiddenIdentities = java.util.concurrent.ConcurrentHashMap<String, Any>()

  fun hideSong(identity: String) {
    hiddenIdentities[identity] = Any()
  }

  fun restoreSongVisibility(identity: String) {
    val hidden = hiddenIdentities[identity] ?: return
    cache.request(restore = identity to hidden)
  }

  private fun finishRestores(restores: Map<String, Any>) {
    Bukkit.getScheduler()
        .runTask(
            plugin,
            Runnable {
              var changed = false
              for ((identity, hidden) in restores) {
                if (hiddenIdentities.remove(identity, hidden)) changed = true
              }
              if (changed) plugin.menuManager.refreshRankings()
            },
        )
  }

  fun visibleEntries(snapshot: RankingSnapshot?, metric: RankingMetric): List<RankingEntryDto> {
    val entries = snapshot?.entries?.get(metric).orEmpty()
    if (metric.isAuthorMetric) return entries
    return entries
        .filter { entry -> entry.recordIdentity?.let { !hiddenIdentities.containsKey(it) } == true }
        .mapIndexed { index, entry -> entry.copy(rank = index + 1) }
  }

  /** onEnableから一度だけ呼び出す。ロード→境界チェック→定期タスク登録を行う。 */
  fun start() {
    cache.reload()

    // 1分ごとに日付/週の境界を跨いだかチェック（サーバーを起動しっぱなしにしていても0時に確実に切り替わるように）。
    Bukkit.getScheduler()
        .runTaskTimerAsynchronously(
            plugin,
            Runnable { cache.request() },
            20L * 60,
            20L * 60,
        )
    // 総合ランキングは30分ごとに再集計。
    Bukkit.getScheduler()
        .runTaskTimerAsynchronously(
            plugin,
            Runnable { cache.request(total = true) },
            20L * 60 * 30,
            20L * 60 * 30,
        )
  }

  /** キャッシュJSONを再読込し、GUIに公開するスナップショットも差し替える。 */
  fun reloadCache() = cache.reload()

  /** 管理コマンド用: 日間・週間ランキングを現在時刻基準で即時に再集計する。 */
  fun refreshPeriodRankings() = cache.request(periods = true)

  private fun buildSnapshot(since: Long?, until: Long?, label: String): RankingSnapshot {
    val entries = mutableMapOf<RankingMetric, List<RankingEntryDto>>()
    for (metric in RankingMetric.entries) {
      entries[metric] =
          if (metric.isAuthorMetric) {
            rankingRepository.topAuthorsInRange(metric, since, until, limit = 7).mapIndexed { i, a
              ->
              val name = Bukkit.getOfflinePlayer(a.authorUuid).name ?: "unknown"
              RankingEntryDto(
                  rank = i + 1,
                  songId = null,
                  title = null,
                  authorUuid = a.authorUuid.toString(),
                  authorName = name,
                  score = a.score,
              )
            }
          } else {
            rankingRepository.topSongsInRange(metric, since, until, limit = 7).mapIndexed { i, s ->
              val name = Bukkit.getOfflinePlayer(s.song.authorUuid).name ?: "unknown"
              RankingEntryDto(
                  rank = i + 1,
                  songId = s.song.id,
                  title = s.song.title,
                  authorUuid = s.song.authorUuid.toString(),
                  authorName = name,
                  score = s.score,
                  recordMaterial = s.song.recordMaterial,
                  recordIdentity = s.song.recordIdentity,
              )
            }
          }
    }
    return RankingSnapshot(
        generatedAtEpochSec = System.currentTimeMillis() / 1000,
        periodLabel = label,
        entries = entries,
    )
  }
}

/** All rebuilds go through one worker. Never hold the monitor during a database query. */
internal class RankingCache(
    private val file: File,
    private val logger: Logger,
    private val schedule: (Runnable) -> Unit,
    private val buildSnapshot: (Long?, Long?, String) -> RankingSnapshot,
    private val restored: (Map<String, Any>) -> Unit,
) {
  private val gson = GsonBuilder().setPrettyPrinting().create()

  @Volatile
  var state = RankingCacheFile()
    private set

  private class Request {
    var periods = false
    var total = false
    val restores = mutableMapOf<String, Any>()
  }

  private var pending: Request? = null
  private var scheduled = false

  @Synchronized
  fun reload() {
    state = load()
    request(total = true)
  }

  /** Coalesce a burst, including requests made while the current batch is reading the DB. */
  @Synchronized
  fun request(
      periods: Boolean = false,
      total: Boolean = false,
      restore: Pair<String, Any>? = null,
  ) {
    val batch = pending ?: Request().also { pending = it }
    if (periods || restore != null) batch.periods = true
    if (total || restore != null) batch.total = true
    if (restore != null) batch.restores[restore.first] = restore.second
    if (!scheduled) scheduleNext()
  }

  private fun scheduleNext() {
    scheduled = true
    try {
      schedule(Runnable { runBatch() })
    } catch (e: Exception) {
      scheduled = false
      throw e
    }
  }

  private fun runBatch() {
    val (batch, previous) =
        synchronized(this) {
          val batch = checkNotNull(pending)
          pending = null
          batch to state
        }
    var completed = false
    try {
      val updated = recompute(previous, batch) ?: return
      synchronized(this) {
        if (state !== previous) return // reload queued a new request.
        state = updated
        save(updated)
      }
      if (batch.restores.isNotEmpty()) restored(batch.restores)
      completed = true
    } finally {
      synchronized(this) {
        scheduled = false
        // Keep failed or invalidated restores for the next request. Never schedule
        // a retry solely because a query failed, and prefer newer visibility tokens.
        val requested = pending != null
        if (!completed && batch.restores.isNotEmpty()) {
          val next = pending ?: Request().also { pending = it }
          next.periods = true
          next.total = true
          batch.restores.forEach { (id, token) -> next.restores.putIfAbsent(id, token) }
        }
        if (requested) scheduleNext()
      }
    }
  }

  private fun recompute(previous: RankingCacheFile, batch: Request): RankingCacheFile? {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val monday = today.with(DayOfWeek.MONDAY)
    val daily =
        batch.periods ||
            previous.lastDailyBoundaryEpochDay != today.toEpochDay() ||
            isIncomplete(previous.daily)
    val weekly =
        batch.periods ||
            previous.lastWeeklyBoundaryEpochDay != monday.toEpochDay() ||
            isIncomplete(previous.weekly)
    val total = batch.total || isIncomplete(previous.total)
    if (!daily && !weekly && !total) return null

    fun LocalDate.start() = atStartOfDay(zone).toEpochSecond()
    val yesterday = today.minusDays(1)
    val lastMonday = monday.minusWeeks(1)
    return RankingCacheFile(
        daily =
            if (daily) buildSnapshot(yesterday.start(), today.start(), yesterday.toString())
            else previous.daily,
        weekly =
            if (weekly)
                buildSnapshot(
                    lastMonday.start(),
                    monday.start(),
                    "$lastMonday〜${monday.minusDays(1)}",
                )
            else previous.weekly,
        total = if (total) buildSnapshot(null, null, "総合") else previous.total,
        lastDailyBoundaryEpochDay = today.toEpochDay(),
        lastWeeklyBoundaryEpochDay = monday.toEpochDay(),
    )
  }

  private fun isIncomplete(snapshot: RankingSnapshot?): Boolean =
      snapshot == null || !snapshot.entries.keys.containsAll(RankingMetric.entries)

  private fun authorEntriesOnly(snapshot: RankingSnapshot): RankingSnapshot =
      snapshot.copy(entries = snapshot.entries.filterKeys { it.isAuthorMetric })

  private fun load(): RankingCacheFile {
    if (!file.exists()) return RankingCacheFile()
    return try {
      val cached =
          gson.fromJson(file.readText(), RankingCacheFile::class.java) ?: return RankingCacheFile()
      cached.copy(
          daily = cached.daily?.let(::authorEntriesOnly),
          weekly = cached.weekly?.let(::authorEntriesOnly),
          total = cached.total?.let(::authorEntriesOnly),
      )
    } catch (e: Exception) {
      logger.warning("ranking_cache.jsonの読み込みに失敗しました。初期状態から再集計します: ${e.message}")
      RankingCacheFile()
    }
  }

  private fun save(updated: RankingCacheFile) {
    try {
      val path = file.toPath()
      Files.createDirectories(path.parent)
      val temp = Files.createFile(path.resolveSibling("${file.name}.${UUID.randomUUID()}.tmp"))
      try {
        // Use the normal umask for a new cache and preserve explicit permissions on replacement.
        val permissions = Files.getFileAttributeView(path, PosixFileAttributeView::class.java)
        if (permissions != null && Files.exists(path)) {
          Files.setPosixFilePermissions(temp, permissions.readAttributes().permissions())
        }
        Files.writeString(temp, gson.toJson(updated))
        Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
      } finally {
        Files.deleteIfExists(temp)
      }
    } catch (e: Exception) {
      logger.warning("ranking_cache.jsonの保存に失敗しました: ${e.message}")
    }
  }
}
