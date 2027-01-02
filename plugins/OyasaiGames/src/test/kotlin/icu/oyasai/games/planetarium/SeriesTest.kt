package icu.oyasai.games.planetarium

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SeriesTest {
  private fun course(
      id: String,
      minutes: Double = 2.0,
      category: String = "sky",
      players: Boolean = false,
  ) =
      Course.parse(
          id,
          mapOf(
              "title" to id,
              "minutes" to minutes,
              "category" to category,
              "players" to players,
              "icon" to "CLOCK",
              "sky" to listOf(mapOf("at" to 0, "hour" to 1, "latitude" to 35)),
          ),
      )

  @Test
  fun `全ページから一巡ずつ選び、巡回をまたいでも続けて同じものを出さない`() {
    for (count in listOf(2, 3, 22, 45)) {
      val pool = List(count) { course("sky$it") }
      val all = pool + course("solar", category = "solar")
      val menu = Panel.Menu(all, Category.SKY)
      val series = Series(menu.category, all, Random(31))
      assertEquals(pool.size, menu.shows)
      assertEquals(pool.size, menu.navigate(2)?.shows)
      val seen = List(count * 20) { assertNotNull(series.take()) }
      for (round in seen.chunked(count)) assertEquals(pool.toSet(), round.toSet())
      assertTrue(seen.zipWithNext().all { (a, b) -> a !== b })
      if (count > 2) assertTrue(seen.chunked(count).distinct().size > 1)
    }
  }

  @Test
  fun `短すぎるものと長すぎるもの、眺めるもの、参加型は除く`() {
    val all =
        listOf(
            course("short", 1.9),
            course("long", 3.6),
            course("night", category = "relax"),
            course("draw", players = true),
        )
    assertNull(Series(null, all).take())
    val only = course("only", 3.5)
    val order = Series(null, all + only)
    assertEquals(only, order.take())
    assertNull(order.next)
    assertNull(order.take())
  }

  @Test
  fun `読み直した演目から選び直し、直前と同じ ID は続けない`() {
    val series = Series(null, listOf(course("a"), course("b")))
    val last = assertNotNull(series.take())
    val oldNext = assertNotNull(series.next)
    series.reload(listOf(course(last.id), course("c")))
    assertNotEquals(oldNext, series.next)
    assertEquals("c", series.take()?.id)
    series.reload(emptyList())
    assertNull(series.take())
  }
}
