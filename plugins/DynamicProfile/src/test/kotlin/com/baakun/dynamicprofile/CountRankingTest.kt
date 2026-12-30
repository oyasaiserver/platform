package com.baakun.dynamicprofile

import com.baakun.dynamicprofile.command.CountRanking
import java.util.UUID
import kotlin.test.*

class CountRankingTest {
  private val ids = List(4) { UUID.randomUUID() }

  @Test
  fun sortsDescendingAndKeepsTheOrderOfTies() {
    val values = ids.zip(listOf(1, 5, 1, 9)).toMap()
    val result = CountRanking().get("like", ids) { values.getValue(it) }
    assertEquals(listOf(ids[3], ids[1], ids[0], ids[2]), result.order)
    assertEquals(9, result.value(ids[3]))
  }

  @Test
  fun readsEachPlayerOnceAndReusesTheResultBriefly() {
    var time = 0L
    var reads = 0
    val ranking = CountRanking { time }
    fun get(key: String) = ranking.get(key, ids) { ++reads }
    val first = get("like")
    assertEquals(4, reads)
    time = 4_999_999_999L
    assertSame(first, get("like"))
    assertEquals(4, reads)
    time = 5_000_000_000L
    assertNotSame(first, get("like"))
    assertEquals(8, reads)
  }

  @Test
  fun doesNotMixDifferentRankings() {
    val ranking = CountRanking { 0L }
    val overall = ranking.get("like" to true, ids) { 1 }
    val weekly = ranking.get("like" to false, ids) { 2 }
    assertEquals(1, overall.value(ids[0]))
    assertEquals(2, weekly.value(ids[0]))
  }
}
