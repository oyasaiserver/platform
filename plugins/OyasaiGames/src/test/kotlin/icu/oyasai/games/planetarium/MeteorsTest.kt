package icu.oyasai.games.planetarium

import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.bukkit.Location

class MeteorsTest {
  private val client = FakeClient()
  private val viewer = client.Viewer("a")
  private val show =
      Show(
          TestCourses.library.all.first { it.id == "meteor_storm" },
          ZonedDateTime.parse("2026-12-25T21:00+09:00"),
      )
  private val meteors = Meteors(client.plugin, Location(client.world, .0, .0, .0))

  /** [ticks] の間進め、同時に出ていた板の最大数を返す。 */
  private fun run(ticks: IntRange): Int {
    var most = 0
    for (now in ticks) {
      meteors.tick(show.Scene(show.course.timeAt(now)), listOf(viewer.player))
      client.shown.forEach { it.receive(now) }
      most = maxOf(most, client.alive)
    }
    return most
  }

  @Test
  fun `最初のひと筋は、開始4秒で流れる`() {
    run(1..75)
    assertEquals(0, client.shown.size)
    run(76..85)
    assertTrue(client.shown.any { it.visible(85) })
  }

  @Test
  fun `嵐の間は毎秒100個流れ、過ぎればすべて消える`() {
    val from = show.course.tickAt(1.4)
    val most = run(from..from + 200)
    // 1つ2枚から5枚で、火球の痕も足す
    assertTrue(client.shown.size in 2000..4500, "${client.shown.size}")
    println("流星嵐の板は同時に最大$most")
    assertTrue(most in 300..900, "$most")
    assertEquals(client.alive, meteors.size)
    run(show.course.tickAt(2.2)..show.course.tickAt(2.2) + 100)
    assertEquals(0, client.alive)
  }

  @Test
  fun `火球のあとには、2秒ほど淡い痕が残る`() {
    val start = show.course.tickAt(show.course.streaks.last().at)
    val alive = ArrayList<Int>()
    for (now in start - 5..start + 100) {
      run(now..now)
      alive += client.alive
    }
    // 最後のひと筋。流れ終わって本体が消えたあとも、痕だけが残る
    val body = alive.indexOfFirst { it > 0 }
    val trail = alive.drop(body).indexOfFirst { it == 16 } + body
    val gone = alive.indexOfLast { it > 0 }
    assertTrue(trail > body, "$alive")
    assertTrue(gone - (body + 22) in 30..60, "$alive")
    assertEquals(0, alive.last())
  }

  @Test
  fun `途中で止めても、板を残さない`() {
    val from = show.course.tickAt(1.4)
    run(from..from + 30)
    meteors.clear()
    assertEquals(0 to 0, client.alive to meteors.size)
  }

  @Test
  fun `流れ星は、青白く速いもの・白いもの・琥珀色のもの・まれな火球に散らばる`() {
    val random = Random(1)
    val looks = List(4000) { Meteors.look(random) }
    val fireballs = looks.filter { it.fireball }
    assertTrue(abs(fireballs.size / 4000.0 - Meteors.FIREBALLS) < .01, "${fireballs.size}")
    val (amber, others) = looks.filter { !it.fireball }.partition { it.glow == 0xFF9A42 }
    val (blue, white) = others.partition { it.glow == 0x6FA4FF }
    assertTrue(listOf(amber, blue, white).all { it.size > 400 })
    fun rise(l: List<Meteors.Look>) = l.map { it.rise }.average()
    assertTrue(rise(blue) < rise(white) && rise(white) < rise(amber))
    assertTrue(
        fireballs.minOf { it.width } > looks.filter { !it.fireball }.map { it.width }.average()
    )
  }

  @Test
  fun `流れ星は放射点から遠ざかる向きに、空いっぱいに流れる`() {
    val random = Random(2)
    val radiant = Sky.horizontal(140.0, 65.0)
    val paths = List(400) { Meteors.path(radiant, random) }.filterNotNull()
    assertTrue(paths.size > 300)
    for (p in paths) assertTrue(p.to.angle(radiant) > p.from.angle(radiant))
    for ((x, z) in listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1)) {
      assertTrue(paths.count { it.from.x * x > 0 && it.from.z * z > 0 } > 40)
    }
  }
}
