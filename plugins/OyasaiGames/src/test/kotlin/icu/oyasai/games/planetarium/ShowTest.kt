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
    assertEquals("約3分12秒", show("main").course.length)
    assertEquals("約1分36秒", show("fast").course.length)
  }

  @Test
  fun `全星座の場面では番組に出てこない星座の名前も出る`() {
    val main = show("main")
    assertEquals(0.0, main.Scene(2.6).name("Ant"))
    assertEquals(1.0, main.Scene(2.9).name("Ant"))
    assertEquals(1.0, main.Scene(.7).name("Ori"))
    assertEquals(1.0, main.Scene(2.9).name("Ori"))
  }

  @Test
  fun `字幕は出しっぱなしにしない`() {
    assertEquals("全88星座", show("main").caption(2.9))
    assertEquals("東の空　夜明け", show("main").caption(3.0))
    assertNull(show("tonight").caption(.6))
  }

  @Test
  fun `前置きは短く、開始20秒あまりで満天になり、終わりは15秒ほどで明ける`() {
    for (c in TestCourses.library.all.filter { it.id != "fast" }) {
      val show = show(c.id)
      if (c.sunset == null) {
        // 街明かりのコースは、明るい星だけが見える空から始まる
        val opening = show.Scene(.05)
        if (c.cosmos == Cosmos.HISTORY) {
          // 晴れ上がる前は恒星の代わりに光の霧が全天を覆う。
          assertEquals(0, Projector.visibleStars(opening))
          assertTrue(litParts(opening) > 500)
        } else assertTrue(Projector.visibleStars(opening) >= 10, c.id)
        assertTrue(c.captions.isEmpty() || c.captions.first().at <= .08, c.id)
      } else {
        val scene = show.Scene(.37)
        assertEquals(
            listOf(5.5, 0.0, 1.0),
            listOf(scene.limitingMagnitude, scene.daylight, scene.milkyWay),
        )
      }
      if (c.sunrise != null) {
        assertEquals(0.0, show.Scene(c.minutes - .25).daylight, c.id)
        assertTrue(show.Scene(c.minutes - .02).daylight > .7, c.id)
      }
    }
  }

  @Test
  fun `字幕は、前の字幕を読み終えられる間を空けて切り替わる`() {
    for (c in TestCourses.library.all) for ((a, b) in c.captions.zipWithNext()) {
      assertTrue((b.at - a.at) * 60 >= 5.3, "${c.id}: ${a.text}")
    }
  }

  @Test
  fun `続く字幕は、同じ文を繰り返さない`() {
    fun words(text: String) = text.replace(Regex("[{].*?[}]"), "")
    for (c in TestCourses.library.all) for ((a, b) in c.captions.zipWithNext()) {
      assertTrue(words(a.text) != words(b.text), "${c.id}: ${b.text}")
    }
  }

  /** 自由に眺める winter のほかは、空・星の動き・見える星のどれかが、いつも変わっている。 */
  @Test
  fun `空が止まったまま、5秒を超えて待たせない`() {
    val names = listOf("北極星", "シリウス", "アルクトゥルス", "ベガ", "リゲル", "ベラトリックス", "アクルックス")
    val stars = names.map { Catalog.named.getValue(it).body }
    for (c in TestCourses.library.all.filter { it.id != "winter" }) {
      val show = show(c.id)
      var still = 0
      for (k in 1..(c.minutes * 60).toInt()) {
        val (a, b) = show.Scene((k - 1) / 60.0) to show.Scene(k / 60.0)
        val moved = stars.maxOf {
          Projector.direction(a, it).distance(Projector.direction(b, it)).toDouble()
        }
        fun light(s: Show.Scene) =
            listOf(s.limitingMagnitude, s.horizon, s.cityLight, s.milkyWay, s.daylight)
        still = if (Math.toDegrees(moved) < .03 && light(a) == light(b)) still + 1 else 0
        assertTrue(still <= 5, "${c.id} ${k}秒")
      }
    }
  }

  @Test
  fun `一万年より先の年は、読みやすく丸める`() {
    val years =
        listOf(2000.0, 9940.0, 9960.0, 14_300.0, 20_010.0, 99_700.0, 523_000.0, 1e6, -300_000.0)
    assertEquals(
        listOf("2000", "9900", "約1万", "約1万4千", "約2万", "約10万", "約52万", "約100万", "約-30万"),
        years.map(Show::year),
    )
  }

  @Test
  fun `恒星時は公表されている計算例と一致する`() {
    // Meeus「Astronomical Algorithms」例12.b: 1987年4月10日 19:21 UT は 8時34分57.09秒
    assertEquals(8.582525, Sky.sidereal(Instant.parse("1987-04-10T19:21:00Z"), 0.0), 1e-4)
  }

  @Test
  fun `今夜の空は夜なら今、それ以外は次の20時から`() {
    assertEquals(at("2026-12-24T21:30"), Show.tonight(at("2026-12-24T21:30")))
    assertEquals(at("2026-12-25T00:59"), Show.tonight(at("2026-12-25T00:59")))
    assertEquals(at("2026-12-25T20:00"), Show.tonight(at("2026-12-25T01:00")))
    assertEquals(at("2026-12-24T20:00"), Show.tonight(at("2026-12-24T12:40")))
  }

  @Test
  fun `今夜の空は日付に合った星を見せる`() {
    val winter = show("tonight", "2026-12-24T13:00")
    assertEquals("12月24日 20:02　東京の空", winter.caption(.04))
    assertEquals("23:54の空", winter.caption(2.3 + .019))
    assertTrue(winter.altitude("ベテルギウス", .3) > 30)
    assertTrue(winter.altitude("アンタレス", .3) < 0)
    val summer = show("tonight", "2026-08-01T13:00")
    assertTrue(summer.altitude("ベガ", .3) > 60)
    assertTrue(summer.altitude("シリウス", .3) < 0)
    assertEquals("いちばん明るい恒星はアルクトゥルス　西の空", summer.caption(.2))
  }

  @Test
  fun `夏のコースは字幕で言う星がその方角に見える`() {
    val summer = show("summer")
    fun direction(name: String, t: Double) =
        Show.direction(summer.sky(t).transform(Vector3f(Catalog.named.getValue(name).direction)))
    assertEquals("南の空", direction("アンタレス", .4))
    assertEquals("ほぼ真上", direction("ベガ", .7))
    for (name in listOf("ベガ", "アルタイル", "デネブ")) assertTrue(summer.altitude(name, .95) > 45)
    // 南へ下ると、地面の下にあった南十字星が昇り、銀河の中心がほぼ真上に来る
    assertTrue(summer.altitude("アクルックス", 1.0) < -20)
    assertTrue(summer.altitude("アクルックス", 1.8) > 30)
    assertEquals("南西の空", direction("アクルックス", 1.8))
    fun center(t: Double) =
        Math.toDegrees(Math.asin(summer.sky(t).transform(Sky.galactic(0.0, 0.0)).y.toDouble()))
    assertEquals(25.0, center(1.0), 2.0)
    assertTrue(center(2.0) > 75)
  }

  @Test
  fun `始めた人が中にいる間は、ほかの人は止められない`() {
    val (a, b) = List(2) { UUID.randomUUID() }
    assertTrue(Screening.mayStop(a, a, listOf(a, b)))
    assertFalse(Screening.mayStop(b, a, listOf(a, b)))
    assertTrue(Screening.mayStop(b, a, listOf(b)))
  }
}
