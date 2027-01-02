package icu.oyasai.games.planetarium

import java.time.ZonedDateTime
import kotlin.math.acos
import kotlin.math.asin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.joml.Vector3f

/** 時代ごとの彗星の見え方。時刻は秒。 */
class HalleyTest {
  private val show =
      Show(
          TestCourses.library.all.single { it.cosmos == Cosmos.HALLEY },
          ZonedDateTime.parse("2026-12-27T21:00+09:00"),
      )
  private val parts = show.course.swarms.single().parts

  private fun scene(s: Double) = show.Scene(s / 60)

  private fun lit(s: Double) = parts.mapNotNull { it.pose(scene(s)) }

  private fun height(p: Vector3f) = Math.toDegrees(asin(p.y.toDouble()))

  @Test
  fun `1910年の尾は、東の低い空から頭上を越えて100度より長い`() {
    val root = Sky.horizontal(82.0, 5.0)
    val at = lit(Halley.SPAN + 3).map { it.middle().normalize() }
    val reach = at.maxOf { Math.toDegrees(acos(it.dot(root).toDouble().coerceIn(-1.0, 1.0))) }
    assertTrue(reach in 110.0..155.0, "$reach")
    assertTrue(at.count { height(it) > 65 } > 300, "頭上")
    // 山場は曲の盛り上がりの中にある
    assertTrue(Halley.SPAN in 65.0..100.0)
  }

  @Test
  fun `2061年の彗星は北西の低い空にあり、尾は沈んだ太陽の反対へ立つ`() {
    val s = 158.0
    // 丸い頭のまわりと、そこから上へ伸びる尾
    val head = Sky.horizontal(303.5, 12.5)
    val near = lit(s).map { it.middle().normalize() }.filter { it.dot(head) > .997f }
    assertTrue(near.size > 60, "${near.size}")
    val tail = Sky.horizontal(304.0, 45.0)
    val above = lit(s).map { it.middle().normalize() }.count { it.dot(tail) > .96f }
    assertTrue(above > 100, "$above")
    assertEquals("北西の空", Show.direction(head))
  }

  @Test
  fun `空の向きが大きく変わる間は、星を消しておく`() {
    for (s in listOf(31.0, 32.0, 58.0, 59.0, 104.0, 105.0)) {
      assertEquals(0, Projector.visibleStars(scene(s)), "$s 秒")
      // そのあいだも、次の時代へ渡る光が見える
      assertTrue(lit(s).size > 5, "$s 秒")
    }
    for (s in listOf(10.0, 45.0, 80.0, 150.0)) {
      assertTrue(Projector.visibleStars(scene(s)) > 100, "$s 秒")
    }
  }

  @Test
  fun `核の裏の星は見えない`() {
    val center = Sky.horizontal(180.0, 40.0)
    assertEquals(0.0, Halley.veil(center, 118.0), 1e-6)
    assertEquals(1.0, Halley.veil(Vector3f(center).negate(), 118.0), 1e-6)
  }

  @Test
  fun `終わりには板が残らない`() {
    assertEquals(0, lit(173.0).size)
  }
}
