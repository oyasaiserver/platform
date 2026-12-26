package icu.oyasai.games.planetarium

import java.time.ZonedDateTime
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.bukkit.Location
import org.joml.Vector3f

/** 指した印と、視線が重なったときの星座が、星に付いて出て消えるか。 */
class PointingTest {
  private val client = FakeClient()
  private val pointing = Pointing(client.plugin, Location(client.world, .0, .0, .0))
  private val a = client.Viewer("Aoi_99")
  private val b = client.Viewer("Ren")
  private var audience = listOf(a.player, b.player)
  private lateinit var show: Show
  private var tick = 0

  private fun begin(id: String, minutes: Double) {
    val course = TestCourses.library.all.first { it.id == id }
    show = Show(course, ZonedDateTime.parse("2026-12-25T21:00+09:00"))
    tick = course.tickAt(minutes)
  }

  private fun scene(ahead: Int = 0) = show.Scene(show.course.timeAt(max(0, tick + ahead)))

  private fun star(name: String) = Catalog.named.getValue(name)

  private fun point(who: FakeClient.Viewer, name: String) =
      pointing.point(who.player, star(name), scene(), audience)

  private fun run(ticks: Int, check: () -> Unit = {}) =
      repeat(ticks) {
        tick++
        pointing.tick(::scene, audience)
        client.shown.forEach { it.receive(tick) }
        check()
      }

  /** 印の4本の線の中央。 */
  private fun middle(first: Int = 0) =
      (first until first + 4)
          .map { client.shown[it].edge(tick, 0f) }
          .fold(Vector3f()) { sum, p -> sum.add(p) }
          .div(4f)

  @Test
  fun `印は全員に見え、4秒半ほどで消える`() {
    begin("winter", 1.0)
    point(a, "シリウス")
    run(20)
    assertEquals(5, client.alive)
    assertTrue(client.shown.take(4).all { it.visible(tick) })
    assertEquals(5, a.visible.size)
    assertEquals(5, b.visible.size)
    assertEquals(listOf(Pointing.pitch(star("シリウス"))), b.pitches)
    run(65)
    assertEquals(5, client.alive)
    run(25)
    assertEquals(0, client.alive)
    assertEquals(0, pointing.size)
  }

  @Test
  fun `空が回っても、飛んでも、年が進んでも、印は星から離れない`() {
    for ((id, at, name) in
        listOf(
            Triple("trails_and_time", 0.5, "カペラ"),
            Triple("main", 1.5, "ベテルギウス"),
            Triple("trails_and_time", 1.75, "アルクトゥルス"),
        )) {
      begin(id, at)
      val first = client.shown.size
      point(a, name)
      run(6)
      run(70) {
        // クライアントに見えている星は LAG だけ遅れている
        val seen = Projector.direction(scene(-Projector.LAG), star(name).body)
        val off = middle(first).normalize().distance(seen) * Projector.STAR
        assertTrue(off < .12, "$id $tick $off")
      }
      pointing.clear()
      assertEquals(0, client.alive)
    }
  }

  @Test
  fun `続けて指しても枠は1人1つで、前の枠は消えていく`() {
    begin("winter", 1.0)
    point(a, "シリウス")
    run(5)
    point(a, "リゲル")
    assertEquals(5, client.alive, "短い間隔の連打は受け付けない")
    run(20)
    point(a, "リゲル")
    assertEquals(10, client.alive)
    run(18)
    assertEquals(5, client.alive)
    assertEquals(2, b.pitches.size)
  }

  @Test
  fun `2人の視線が重なると、星座が全員に浮かんで消える`() {
    begin("trails_and_time", 0.6)
    point(a, "ベテルギウス")
    run(60)
    point(b, "リゲル")
    val lines = Catalog.segments.count { it.constellation == "Ori" }
    assertEquals(10 + lines + 1, client.alive)
    run(40)
    val figure = client.shown.subList(10, 10 + lines)
    assertTrue(figure.count { it.visible(tick) } > lines * .9)
    assertEquals(client.shown.size, a.visible.size)
    assertEquals(4, a.pitches.size, "指した音2つと、重なった音2つ")
    // 浮かんでいる間に重ねても、二重には出さない
    point(a, "ベテルギウス")
    assertEquals(lines + 1 + 10, client.alive)
    run(100)
    assertEquals(0, client.alive)
    assertEquals(0, pointing.size)
  }

  @Test
  fun `途中で出た人からは隠し、入った人には見せる`() {
    begin("winter", 1.0)
    audience = listOf(a.player)
    point(a, "シリウス")
    run(10)
    assertEquals(0, b.visible.size)
    audience = listOf(b.player)
    run(1)
    assertEquals(0, a.visible.size)
    assertEquals(5, b.visible.size)
  }

  @Test
  fun `沈んだ星の印は見せない`() {
    begin("winter", 1.0)
    pointing.point(a.player, star("アンタレス"), scene(), audience)
    run(30) { assertTrue(client.shown.none { it.visible(tick) }) }
  }
}
