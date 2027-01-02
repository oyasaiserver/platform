package icu.oyasai.games.planetarium

import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 太陽の中から表面を抜け、オーロラの夜空へ着くまで。時刻は秒。 */
class SolarHeartTest {
  private val show =
      Show(
          TestCourses.library.all.single { it.cosmos == Cosmos.SOLAR },
          ZonedDateTime.parse("2026-12-27T21:00+09:00"),
      )
  private val parts = show.course.swarms.single().parts

  private fun scene(s: Double) = show.Scene(s / 60)

  private fun lit(s: Double) = parts.mapNotNull { it.pose(scene(s)) }

  @Test
  fun `太陽の中では星が見えず、表面を抜けると戻る`() {
    assertTrue(Projector.visibleStars(scene(3.0)) > 100)
    for (s in 8..80 step 4) assertEquals(0, Projector.visibleStars(scene(s.toDouble())), "$s 秒")
    assertTrue(Projector.visibleStars(scene(90.0)) > 200)
  }

  @Test
  fun `紅炎は東から西まで、頭上をまたぐ`() {
    // 赤い光だけを見る
    val red =
        lit(95.0).filter {
          val (r, g, b) = listOf(16, 8, 0).map { k -> it.argb shr k and 255 }
          r > 90 && g < r * .6 && b < r * .5
        }
    val at = red.map { it.middle().normalize() }
    assertTrue(at.any { it.x < -.75 } && at.any { it.x > .75 }, "東と西の端")
    assertTrue(at.count { it.y > .85 } > 100, "頭上")
  }

  @Test
  fun `突き破る時刻は曲の主題と重なり、字幕は光と嵐を分ける`() {
    assertEquals(80.0, SolarHeart.BREAK, 1.0)
    val texts = show.course.captions.map { it.text }
    assertTrue(texts.any { "光は" in it && "8分20秒" in it })
    assertTrue(texts.any { "嵐は" in it && "数日" in it })
    assertTrue(texts.none { "嵐" in it && "8分20秒" in it })
  }

  @Test
  fun `終わりには板が残らず、星空だけになる`() {
    assertEquals(0, lit(166.0).size)
    assertTrue(Projector.visibleStars(scene(166.0)) > 200)
  }
}
