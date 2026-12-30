package com.baakun.dynamicprofile.command

import java.util.UUID

/** メモリにある値の順位。連続した実行で並べ替えを繰り返さないよう短時間だけ再利用する。メインスレッド専用。 */
internal class CountRanking(private val now: () -> Long = System::nanoTime) {
  private class Entry(val result: RankingResult, val completed: Long)

  private val cache = HashMap<Any, Entry>()

  /** [value] は1人につき1回だけ呼ぶ。同じ値の人は [ids] の順を保つ。 */
  fun get(key: Any, ids: List<UUID>, value: (UUID) -> Int): RankingResult {
    cache[key]?.let { if (now() - it.completed < 5_000_000_000L) return it.result }
    val rows = ids.map { it to value(it) }
    val result = RankingResult(rows.sortedByDescending { it.second }.map { it.first }, rows.toMap())
    cache[key] = Entry(result, now())
    return result
  }
}
