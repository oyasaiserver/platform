package icu.oyasai.games.planetarium

import java.time.ZonedDateTime
import java.util.UUID
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.joml.Vector3f

/** プレイヤーの星が、いつ来ても同じ、よく見える所にあるか。 */
class ResidentTest {
  private val random = Random(5)
  private val people = List(400) { UUID(random.nextLong(), random.nextLong()) }
  private val show =
      Show(
          TestCourses.library.all.first { it.id == "oyasai_sky" },
          ZonedDateTime.parse("2026-12-26T21:00+09:00"),
      )

  private fun degrees(a: Vector3f, b: Vector3f) =
      Math.toDegrees(acos(a.dot(b).toDouble().coerceIn(-1.0, 1.0)))

  @Test
  fun `場所と色は UUID だけで決まり、作り直しても変わらない`() {
    for (who in people.take(50)) {
      val (a, b) = Resident(who, "a") to Resident(who, "b")
      assertEquals(a.direction, b.direction)
      assertEquals(listOf(a.color, a.phase, a.bv), listOf(b.color, b.phase, b.bv))
      assertEquals(a.direction, Resident.body(a.id)?.direction)
    }
    // この値が変わったら、全員の星が動いてしまう
    val at = Resident.place(UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5"))
    assertTrue(at.distance(Vector3f(GOLDEN[0], GOLDEN[1], GOLDEN[2])) < 1e-3, "$at")
  }

  @Test
  fun `赤緯は見やすい範囲に収まり、目立つ星とは重ならず、散らばる`() {
    val bright = Catalog.stars.filter { it.magnitude < 2 }
    for (who in people) {
      val at = Resident.place(who)
      assertTrue(Math.toDegrees(asin(at.z.toDouble())) in -20.1..75.1)
      assertTrue(bright.all { degrees(it.direction, at) > 4.9 })
    }
    val places = people.map(Resident::place)
    for (x in listOf(-1, 1)) for (y in listOf(-1, 1)) {
      val count = places.count { it.x * x > 0 && it.y * y > 0 }
      assertTrue(count > 25, "$x $y $count")
    }
    assertEquals(9, people.map { Resident(it, "").color }.distinct().size)
  }

  @Test
  fun `どのプレイヤーの星も、上映の間に高く昇る`() {
    val course = show.course
    assertEquals(
        listOf(Resident.FIRST, Resident.LAST, Resident.LATITUDE),
        listOf(course.sky.first().hour, course.sky.last().hour, course.sky[0].latitude),
    )
    for (who in people) {
      val at = Resident.place(who)
      val seen = (1..295).count { show.sky(it / 60.0).transform(Vector3f(at)).y > .21f }
      assertTrue(seen > 20, "$who $seen 秒しか見えない")
    }
  }

  @Test
  fun `サーバーにいる間は明るく、クリックで選べる`() {
    val star = Resident(people[0], "Aoi")
    val quiet = star.magnitude
    assertEquals(listOf("いまはオフライン", "おやさいの空の星"), star.lines)
    star.online = true
    star.figure = "にんじん座"
    assertTrue(star.magnitude < quiet - 2)
    assertEquals("Aoi さんの星", star.title)
    assertEquals(listOf("オンライン中", "おやさいの空の星", "「にんじん座」の作者"), star.lines)
    val scene =
        (1..295).map { show.Scene(it / 60.0) }.first { (Projector.position(it, star)?.y ?: 0f) > 8 }
    val eye = Vector3f(6f, 0f, -4f)
    val look = Projector.position(scene, star)!!.sub(eye).normalize()
    assertSame(star, Projector.starAt(scene, eye, look, listOf(star)))
    assertTrue(Projector.starAt(scene, eye, look) !== star)
  }

  @Test
  fun `知らない星の ID は無視する`() {
    assertNull(Resident.body("player:x"))
    assertNull(Resident.body("hip:0"))
    assertSame(Catalog.named.getValue("シリウス").body, Resident.body("hip:32349"))
  }

  @Test
  fun `文字の上は天頂を向き、真上でも潰れず南を向く`() {
    fun right(at: Vector3f) = Sky.facing(at, Sky.level(at)).transform(Vector3f(1f, 0f, 0f))
    for (azimuth in 0 until 360 step 15) for (altitude in 5..75 step 10) {
      val at = Sky.horizontal(azimuth.toDouble(), altitude.toDouble())
      assertTrue(abs(right(at).y) < 1e-5, "$azimuth $altitude")
    }
    for (azimuth in 0 until 360 step 30) {
      val at = Sky.horizontal(azimuth.toDouble(), 88.0)
      // 上が南なら、見上げた人から見た右は東
      assertTrue(right(at).x > .98, "$azimuth ${right(at)}")
    }
    assertTrue(right(Vector3f(0f, 1f, 0f)).x > .999)
  }

  private companion object {
    val GOLDEN = listOf(-.8393f, .5422f, .0398f)
  }
}
