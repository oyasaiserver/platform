package com.baakun.dynamicprofile.command

import java.util.UUID

/** キューとキャッシュはメインスレッド専用。読み取りとソートだけを非同期で行う。 */
internal class PlaytimeRanking(
    private val ticks: (UUID) -> Int,
    private val async: (() -> Unit) -> Unit,
    private val schedule: (Long, () -> Unit) -> Unit,
    private val online: (MutableMap<UUID, Int>) -> Unit,
    private val now: () -> Long = System::nanoTime,
) {
  private class Request(val ids: List<UUID>) {
    val listeners = mutableListOf<(List<UUID>) -> Unit>()
  }

  private val queue = ArrayDeque<Request>()
  private var cachedIds: List<UUID>? = null
  private var cachedOrder = emptyList<UUID>()
  private var completed = 0L

  fun request(ids: List<UUID>, show: (List<UUID>) -> Unit) {
    if (cachedIds == ids && now() - completed < 30_000_000_000L) {
      show(cachedOrder)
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
        cachedOrder = order
        cachedIds = request.ids
        completed = now()
        advance()
        request.listeners.forEach { it(order) }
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
