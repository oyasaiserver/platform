package icu.oyasai.games.planetarium

import java.time.ZonedDateTime
import kotlin.math.max
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.bukkit.Location
import org.joml.Vector3f

/** 光跡が星の通った道に残り、終わりに片付くか。 */
class TrailsTest {
  private val client = FakeClient()
  private val trails = Trails(client.plugin, Location(client.world, .0, .0, .0))
  private val course = TestCourses.library.all.first { it.id == "trails_and_time" }
  private val show = Show(course, ZonedDateTime.parse("2026-12-25T21:00+09:00"))
  private val span = checkNotNull(course.trails)
  private val a = client.Viewer("a")
  private val b = client.Viewer("b")
  private var tick = 0
  private var most = 0
  private var busiest = 0

  private fun scene(ahead: Int = 0) = show.Scene(course.timeAt(max(0, tick + ahead)))

  private fun runUntil(minutes: Double, audience: List<FakeClient.Viewer> = listOf(a)) {
    while (tick < course.tickAt(minutes)) {
      tick++
      val memo = HashMap<Int, Show.Scene>()
      val phase = tick % STEP
      trails.tick(
          STEP - phase,
          phase == 0,
          { ahead -> memo.getOrPut(ahead) { scene(ahead) } },
          audience.map { it.player },
      )
      busiest = max(busiest, client.shown.count { it.restart })
      client.shown.forEach { it.receive(tick) }
      most = max(most, client.alive)
    }
  }

  /** [p] から、見えている跡までの距離。 */
  private fun gap(p: Vector3f) =
      client.shown
          .filter { it.visible(tick) }
          .minOf { s ->
            val from = s.edge(tick, -1f)
            val along = s.edge(tick, 1f).sub(from)
            val u = Vector3f(p).sub(from).dot(along) / max(1e-9f, along.lengthSquared())
            from.add(along.mul(min(1f, max(0f, u)))).distance(p)
          }

  @Test
  fun `跡は通った道に切れ目なく残り、先は星に付いていく`() {
    runUntil(1.02)
    println("光跡 最大${most}体、1 tick の送信は最大${busiest}体")
    assertTrue(most in 2000..4500, "$most")
    assertTrue(busiest < 700, "$busiest")
    // 明るい星は、北・真上・南から選ぶ
    val bright = listOf("カペラ", "ベテルギウス", "リゲル", "シリウス", "コカブ", "ポルックス")
    val faint = Catalog.stars.filter { it.magnitude > 4.2 }.filterIndexed { i, _ -> i % 25 == 0 }
    assertTrue(faint.size > 8)
    for ((star, limit) in
        bright.map { Catalog.named.getValue(it) to .12 } + faint.map { it to .33 }) {
      for (k in 0..60) {
        val at = show.Scene(span.from + .08 + (.98 - span.from - .08) * k / 60)
        val p = Projector.position(at, star) ?: continue
        if (p.y < .5f) continue
        val gap = gap(p.mul(1 + .1f / Projector.STAR))
        assertTrue(gap < limit, "${star.title} ${at.t}分 $gap")
      }
    }
  }

  @Test
  fun `始まって5秒で、見えている全部の星が跡を引く`() {
    runUntil(5.0 / 60 + .03)
    val seen = Projector.visibleStars(scene())
    assertTrue(seen > 400, "$seen")
    assertTrue(client.alive >= seen * .97, "${client.alive} / $seen")
  }

  @Test
  fun `終わりには溶けて、年を進める前に全部片付く`() {
    runUntil(span.from + .3)
    assertTrue(client.alive > 500)
    runUntil(span.to)
    assertEquals(0, client.alive)
    assertEquals(0, trails.size)
    assertTrue(show.Scene(span.to).view.plain)
    runUntil(course.minutes)
    assertEquals(0, client.alive)
  }

  @Test
  fun `途中から入った人にも、それまでの跡を見せる`() {
    runUntil(.6)
    val alive = client.alive
    assertTrue(alive > 1000)
    runUntil(.6 + 20.0 / 1200, listOf(b))
    assertTrue(b.visible.size >= alive)
    assertEquals(0, a.visible.size)
    trails.clear()
    assertEquals(0, client.alive)
  }

  private companion object {
    /** 星を送り直す間隔（tick）。 */
    const val STEP = 40
  }
}
