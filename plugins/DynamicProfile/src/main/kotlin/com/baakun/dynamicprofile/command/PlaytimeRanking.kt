package com.baakun.dynamicprofile.command

import java.util.UUID

/** 順位と、その集計に使った値。表示で統計を読み直さないために一緒に持つ。メインスレッド専用。 */
internal class RankingResult(val order: List<UUID>, private val values: Map<UUID, Int>) {
  private val names = HashMap<UUID, String?>()

  /** [live] はオンラインの人の現在値。一覧にいる人かオンラインの人にだけ使う。 */
  fun text(id: UUID, live: Int?): String = formatPlaytime(live ?: value(id))

  fun value(id: UUID): Int = values.getValue(id)

  fun name(id: UUID): String? = names[id]

  /** オフラインの名前解決は playerdata を読むので、1 tick に1人ずつ済ませてから [done] を呼ぶ。 */
  fun withNames(
      ids: List<UUID>,
      online: (UUID) -> String?,
      load: (UUID) -> String?,
      nextTick: (() -> Unit) -> Unit,
      done: () -> Unit,
  ) {
    for (id in ids) online(id)?.let { names[id] = it }
    val id = ids.firstOrNull { it !in names } ?: return done()
    nextTick {
      if (id !in names) names[id] = load(id)
      withNames(ids, online, load, nextTick, done)
    }
  }
}

internal fun formatPlaytime(ticks: Int): String {
  val minute = (ticks / 20) / 60
  return "${minute / 60}時間${minute % 60}分"
}

/** キューとキャッシュはメインスレッド専用。読み取りとソートだけを非同期で行う。 */
internal class PlaytimeRanking(
    private val ticks: (UUID) -> Int,
    private val async: (() -> Unit) -> Unit,
    private val schedule: (Long, () -> Unit) -> Unit,
    private val online: (MutableMap<UUID, Int>) -> Unit,
    private val now: () -> Long = System::nanoTime,
) {
  private class Request(val ids: List<UUID>) {
    val listeners = mutableListOf<(RankingResult) -> Unit>()
  }

  private val queue = ArrayDeque<Request>()
  private var cachedIds: List<UUID>? = null
  private var cached = RankingResult(emptyList(), emptyMap())
  private var completed = 0L

  fun request(ids: List<UUID>, show: (RankingResult) -> Unit) {
    if (cachedIds == ids && now() - completed < 30_000_000_000L) {
      show(cached)
      return
    }
    val pending = queue.firstOrNull { it.ids == ids }
    if (pending != null) {
      pending.listeners.add(show)
      return
    }
    val request = Request(ids)
    request.listeners.add(show)
    queue.addLast(request)
    if (queue.size == 1) start()
  }

  private fun start() {
    val request = queue.first()
    background({ request.ids.associateWithTo(HashMap(), ticks) }) { values ->
      // 集計中にログインした人も、保存前の最新値を使う。
      online(values)
      background({ request.ids.sortedByDescending { values.getValue(it) } }) { order ->
        cached = RankingResult(order, values)
        cachedIds = request.ids
        completed = now()
        advance()
        request.listeners.forEach { it(cached) }
      }
    }
  }

  private fun <T> background(work: () -> T, resume: (T) -> Unit) {
    val pending = queue.first()
    async {
      val result = runCatching(work)
      schedule(1L) {
        try {
          resume(result.getOrThrow())
        } catch (e: Exception) {
          if (queue.firstOrNull() === pending) advance()
          throw e
        }
      }
    }
  }

  private fun advance() {
    queue.removeFirst()
    if (queue.isNotEmpty()) start()
  }
}
