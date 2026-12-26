package icu.oyasai.games.planetarium

import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.joml.Vector3f

class ShowTest {
  private fun at(text: String) = LocalDateTime.parse(text).atZone(Show.JAPAN)

  private fun show(id: String, now: String = "2026-12-24T21:30") =
      Show(TestCourses.library.all.first { it.id == id }, at(now))

  /** 上映の [t] 分に、星 [name] が見える高さ（度）。 */
  private fun Show.altitude(name: String, t: Double) =
      Math.toDegrees(
          Math.asin(sky(t).transform(Vector3f(Catalog.named.getValue(name).direction)).y.toDouble())
      )

  @Test
  fun `コースは決めた長さで最後まで進む`() {
    for (c in TestCourses.library.all) assertEquals(c.minutes, c.timeAt(c.ticks), 1e-9, c.id)
    assertEquals("約10分", show("main").course.length)
    assertEquals("約3分20秒", show("short").course.length)
  }

  @Test
  fun `全星座の場面では番組に出てこない星座も線になる`() {
    val main = show("main")
    assertEquals(0.0, main.constellation("Ant", 5.0).alpha)
    assertEquals(1.0, main.constellation("Ant", 9.1).alpha, 1e-9)
    assertEquals(1.0, main.constellation("Ori", 3.5).alpha, 1e-9)
  }

  @Test
  fun `字幕は出しっぱなしにしない`() {
    assertEquals("全88星座", show("main").caption(8.7))
    assertNull(show("main").caption(9.2))
  }

  @Test
  fun `恒星時は公表されている計算例と一致する`() {
    // Meeus「Astronomical Algorithms」例12.b: 1987年4月10日 19:21 UT は 8時34分57.09秒
    assertEquals(8.582525, Sky.sidereal(Instant.parse("1987-04-10T19:21:00Z"), 0.0), 1e-4)
  }

  @Test
  fun `今夜の空は夜なら今、それ以外は次の20時から`() {
    assertEquals(at("2026-12-24T21:30"), Show.tonight(at("2026-12-24T21:30")))
    assertEquals(at("2026-12-25T02:59"), Show.tonight(at("2026-12-25T02:59")))
    assertEquals(at("2026-12-25T20:00"), Show.tonight(at("2026-12-25T03:00")))
    assertEquals(at("2026-12-24T20:00"), Show.tonight(at("2026-12-24T12:40")))
  }

  @Test
  fun `今夜の空は日付に合った星を見せる`() {
    val winter = show("tonight", "2026-12-24T13:00")
    assertEquals("12月24日 20:00　東京の空", winter.caption(.1))
    assertEquals("22:00の空", winter.caption(5.0))
    assertTrue(winter.altitude("ベテルギウス", 1.0) > 30)
    assertTrue(winter.altitude("アンタレス", 1.0) < 0)
    val summer = show("tonight", "2026-08-01T13:00")
    assertTrue(summer.altitude("ベガ", 1.0) > 60)
    assertTrue(summer.altitude("シリウス", 1.0) < 0)
    assertEquals("いちばん明るい恒星はアルクトゥルス　西の空", summer.caption(.9))
  }

  @Test
  fun `夏のコースは字幕で言う星がその方角に見える`() {
    val summer = show("summer")
    fun direction(name: String, t: Double) =
        Show.direction(summer.sky(t).transform(Vector3f(Catalog.named.getValue(name).direction)))
    assertEquals("南の空", direction("アンタレス", 2.8))
    assertEquals("ほぼ真上", direction("ベガ", 4.4))
    assertEquals("南の空", direction("アルタイル", 4.9))
    for (name in listOf("ベガ", "アルタイル", "デネブ")) assertTrue(summer.altitude(name, 6.0) > 45)
    assertTrue(summer.altitude("マルカブ", 7.5) > 60)
  }

  @Test
  fun `始めた人が中にいる間は、ほかの人は止められない`() {
    val (a, b) = List(2) { UUID.randomUUID() }
    assertTrue(Screening.mayStop(a, a, listOf(a, b)))
    assertFalse(Screening.mayStop(b, a, listOf(a, b)))
    assertTrue(Screening.mayStop(b, a, listOf(b)))
  }
}
