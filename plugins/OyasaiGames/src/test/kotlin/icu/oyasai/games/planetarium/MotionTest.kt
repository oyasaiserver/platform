package icu.oyasai.games.planetarium

import java.time.ZonedDateTime
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.joml.Vector3d
import org.joml.Vector3f

/** 星の間の移動・歳差・流れ星と、本編の字幕が空と合っているか。 */
class MotionTest {
  private val now = ZonedDateTime.parse("2026-12-25T21:00+09:00")
  private val main = Show(TestCourses.library.all.first { it.id == "main" }, now)

  private fun star(name: String) = Catalog.named.getValue(name)

  private fun see(name: String, t: Double) = Projector.direction(main.Scene(t), star(name).body)

  private fun altitude(p: Vector3f) = Math.toDegrees(Math.asin(p.y.toDouble()))

  private fun apart(a: Vector3f, b: Vector3f) =
      Math.toDegrees(Math.acos(a.dot(b).toDouble().coerceIn(-1.0, 1.0)))

  @Test
  fun `地球から見た今の空では、星も星座線も動かさない`() {
    for (s in Catalog.stars) assertEquals(s.direction, View.HOME.direction(s.body))
    val figures = Catalog.segments
    assertEquals(743, figures.size)
    for ((row, s) in Catalog.rows("lines.csv").zip(figures)) {
      val a = Sky.equatorial(row[1].toDouble(), row[2].toDouble())
      assertTrue(apart(a, s.a.direction) < .1, "$row")
    }
  }

  @Test
  fun `字幕の光の年数は、星の距離の表と合っている`() {
    fun distance(name: String) = star(name).body.lightYears
    val captions = main.course.captions.map { it.text }
    assertTrue("シリウス　8.6年前の光" in captions)
    assertEquals(8.6, distance("シリウス"))
    assertTrue("赤いベテルギウス　約500年前の光" in captions)
    assertEquals(500.0, distance("ベテルギウス"), 5.0)
    assertTrue("青白いリゲル　約860年前の光" in captions)
    assertEquals(860.0, distance("リゲル"), 5.0)
  }

  @Test
  fun `飛んでいる間、オリオン座は見上げた所に残り、手前の星は視界の外へ流れる`() {
    for (k in 107..280) for (name in listOf("ベテルギウス", "リゲル")) {
      val high = altitude(see(name, k / 100.0))
      assertTrue(high in 40.0..75.0, "$name $k $high")
    }
    for (name in listOf("シリウス", "プロキオン", "カペラ")) {
      assertTrue(altitude(see(name, 1.08)) > 35, name)
      assertTrue(altitude(see(name, 1.72)) < 0, name)
    }
  }

  @Test
  fun `遠くへ行くと、オリオン座が崩れて太陽は見えなくなる`() {
    val far = main.Scene(1.92)
    assertEquals(280.0, far.view.distance, 1.0)
    assertTrue(far.view.magnitude(Catalog.sun) > 9)
    assertTrue(apart(see("ベラトリックス", 1.92), see("ベテルギウス", 1.92)) > 60)
    assertEquals(7.5, apart(see("ベラトリックス", .7), see("ベテルギウス", .7)), .5)
  }

  @Test
  fun `帰り道で太陽が南の低い空から冬の大三角の中へ昇り、地球では元の空に戻る`() {
    val t = 2.65
    val scene = main.Scene(t)
    assertEquals(9.0, scene.view.distance, .01)
    assertEquals(2.0, scene.view.magnitude(Catalog.sun), .1)
    val sun = see("太陽", t)
    assertEquals("南の空", Show.direction(see("太陽", 2.54)))
    assertTrue(altitude(see("太陽", 2.46)) < 5)
    assertEquals(62.0, altitude(sun), 2.0)
    val corners = listOf("シリウス", "プロキオン", "ベテルギウス").map { see(it, t) }
    val sides =
        corners.indices.map { corners[it].cross(corners[(it + 1) % 3], Vector3f()).dot(sun) }
    assertTrue(sides.all { it > 0 } || sides.all { it < 0 }, "$sides")
    assertTrue(main.Scene(2.82).view.plain)
  }

  @Test
  fun `道のりは途中の点を通り、行き過ぎない`() {
    val way = main.course.travel
    for (w in way) assertTrue(glide(way, w.at).distance(Vector3d(w.position)) < 1e-3)
    val out = (0..200).map { glide(way, 1.07 + it * .82 / 200).length() }
    assertEquals(out.sorted(), out)
    assertTrue(out.last() <= 280.01)
  }

  @Test
  fun `途中のキーでは止まらず、同じ値を続けた間と折り返しでは止まる`() {
    fun at(t: Double) =
        interpolate(
            listOf(0.0 to 0.0, 1.0 to 1.0, 2.0 to 3.0, 3.0 to 3.0, 4.0 to 1.0),
            t,
            { it.first },
            { it.second },
        )
    fun speed(t: Double) = (at(t + 1e-4) - at(t - 1e-4)) / 2e-4
    assertEquals(
        listOf(0.0, 1.0, 3.0, 3.0, 3.0, 1.0),
        listOf(-1.0, 1.0, 2.0, 2.5, 3.0, 9.0).map(::at),
    )
    assertEquals(4.0 / 3, speed(1.0), 1e-3)
    assertEquals(0.0, speed(2.0), 1e-3)
    assertEquals(0.0, speed(3.0), 1e-3)
  }

  @Test
  fun `歳差を入れると、1万2千年後はベガが天の北極に近い`() {
    val pole = Sky.horizontal(0.0, 35.0)
    fun see(name: String, year: Double): Vector3f {
      val sky = Sky.rotation(3.0, 35.0).mul(Sky.precession(year - 2000))
      return sky.transform(View(Vector3f(), year - 2000).direction(star(name).body))
    }
    assertTrue(apart(see("北極星", 2000.0), pole) < 1)
    assertTrue(apart(see("ベガ", 14000.0), pole) < 7)
    assertTrue(apart(see("北極星", 14000.0), pole) > 40)
  }

  @Test
  fun `流れ星は放射点から遠ざかり、放射点が沈んでいれば出ない`() {
    val radiant = Sky.horizontal(90.0, 40.0)
    val random = Random(3)
    val paths = (0 until 200).mapNotNull { Meteors.path(radiant, random) }
    assertTrue(paths.size > 150)
    for (p in paths) assertTrue(apart(radiant, p.to) > apart(radiant, p.from))
    assertNull(Meteors.path(Sky.horizontal(90.0, -5.0), random))
    for (c in TestCourses.library.all) for (s in c.showers) {
      assertTrue(Show(c, now).sky(s.span.from).transform(Vector3f(s.radiant)).y > .2, c.id)
    }
  }
}
