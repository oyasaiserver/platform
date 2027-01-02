package icu.oyasai.games.planetarium

import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.joml.Vector3d
import org.joml.Vector3f

class IceGiantsTest {
  private val show =
      Show(
          TestCourses.library.all.single { it.cosmos == Cosmos.ICE },
          ZonedDateTime.parse("2026-12-27T21:00+09:00"),
      )
  private val parts = show.course.swarms.single().parts

  private fun lit(s: Double) = parts.mapNotNull { it.pose(show.Scene(s / 60)) }

  @Test
  fun `環は13本あり、頭の上で正面を向く`() {
    assertEquals(13, IceGiants.RINGS.size)
    val planet = assertNotNull(IceGiants.uranus(50.0))
    assertTrue(planet.ahead.y > .85)
    // 正面を向いた輪は、どの向きにも同じ遠さまで広がる
    val far =
        lit(50.0)
            .map { Vector3d(it.middle()).sub(planet.center) }
            .filter { it.length() in 1.9 * planet.size..2.15 * planet.size }
    val across = far.maxOf { abs(it.dot(planet.right)) }
    assertEquals(across, far.maxOf { abs(it.dot(planet.up)) }, .06 * across)
  }

  @Test
  fun `惑星は点から近づき、点になって遠ざかる`() {
    for (s in listOf(3.5, 71.0)) {
      assertTrue(assertNotNull(IceGiants.uranus(s), "$s 秒").size < .25)
    }
    for (s in listOf(74.0, 136.0)) {
      assertTrue(assertNotNull(IceGiants.neptune(s), "$s 秒").size < .25)
    }
    assertTrue(assertNotNull(IceGiants.neptune(104.0)).size > 4)
  }

  @Test
  fun `トリトンは海王星の手前を、西から東へ横切る`() {
    val way = (94..124 step 5).map { assertNotNull(IceGiants.triton(it.toDouble())).center }
    assertTrue(way.zipWithNext().all { (a, b) -> b.x > a.x })
    val neptune = assertNotNull(IceGiants.neptune(108.0)).center
    assertTrue(assertNotNull(IceGiants.triton(108.0)).center.length() < neptune.length() - 1)
  }

  @Test
  fun `水色の点は客席から見える明るさで、最後まで残る`() {
    for (s in listOf(145.0, 152.0, 160.0, 164.0)) {
      val at = show.Scene(s / 60).rotation.transform(Vector3f(IceGiants.earthPlace))
      assertTrue(at.y > .4, "$s 秒")
      val core =
          lit(s).filter { it.middle().normalize().distance(at) < .002 && it.argb ushr 24 > 120 }
      assertTrue(core.size >= 4, "$s 秒 ${core.size}")
      for (pose in core) {
        val (red, blue) = (pose.argb shr 16 and 255) to (pose.argb and 255)
        assertTrue(blue > 200 && blue > red, "$s 秒")
      }
    }
    // まわりの星は、点より先に消える
    assertEquals(0, Projector.visibleStars(show.Scene(164.0 / 60)))
    assertEquals(0, litParts(show.Scene(167.0 / 60)))
  }
}
