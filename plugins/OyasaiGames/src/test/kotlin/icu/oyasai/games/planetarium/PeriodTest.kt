package icu.oyasai.games.planetarium

import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PeriodTest {
  @Test
  fun `線は浮かびきってから消え始める`() {
    for (course in TestCourses.library.all) {
      val show = Show(course, ZonedDateTime.now(Show.JAPAN))
      for (id in Catalog.constellations.values) for (p in show.figure(id)) {
        assertTrue(Period.LEAD < p.start && p.full < p.fade && p.fade < p.end, "${course.id} $id")
      }
    }
  }

  @Test
  fun `名前は線と同じ間に浮かんで消える`() {
    val p = Period(100, 200)
    assertEquals(
        listOf(0.0, .5, 1.0, 1.0, .5, 0.0),
        listOf(100, 112, 124, 200, 212, 224).map { p.name(it.toDouble()) },
    )
  }

  @Test
  fun `重なる予定は、消さずに続ける`() {
    val course = TestCourses.library.all.first { it.id == "main" }
    val orion = Period.of(course, course.spans("Ori")).single()
    assertEquals(course.tickAt(.36), orion.start)
    assertEquals(course.tickAt(2.97), orion.end)
  }
}
