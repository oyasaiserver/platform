package icu.oyasai.games.planetarium

import java.time.ZonedDateTime
import kotlin.math.acos
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.bukkit.Location
import org.joml.Vector3f

/** クライアントに見える姿を1 tick ずつ再現し、線と文字が星からずれないかを調べる。 */
class ProjectorTest {
  private val client = FakeClient()
  private val shown = client.shown
  private val world = client.world

  private fun apart(a: Vector3f, b: Vector3f) =
      Math.toDegrees(
          acos(Vector3f(a).normalize().dot(Vector3f(b).normalize()).toDouble().coerceIn(-1.0, 1.0))
      )

  private class Report(
      val worst: Double,
      val where: String,
      val busiest: Int,
      val sends: Int,
      val most: Int,
  )

  /** [id] を通しで上映し、線の端と、そこにあるはずの星とのずれ（度）を調べる。 */
  private fun run(id: String): Report {
    shown.clear()
    val course = TestCourses.library.all.first { it.id == id }
    val show = Show(course, ZonedDateTime.parse("2026-12-25T21:00+09:00"))
    val projector =
        Projector(
            client.plugin,
            Location(world, .0, .0, .0),
            TestCourses.library.all,
        )
    projector.stage(show, 0)
    while (!projector.ready) projector.spawnSome(show.Scene(0.0), 1000)

    val stars = (Catalog.stars + Catalog.sun).withIndex().associate { (i, s) -> s.body to shown[i] }
    val lines = Catalog.segments.groupBy { it.constellation }.values.flatten()
    val names = TestCourses.library.all.flatMap { it.starNames }.distinct()
    // 後ろから、東西南北・夕焼け・天の川・印（枠4本と名前）・星の名前の順に並ぶ
    val marks = TestCourses.library.all.sumOf { it.marks.size }
    val afterNames = 4 + TWILIGHT + Catalog.rows("milkyway.csv").size + 5 * marks
    val labels = shown.subList(shown.size - afterNames - names.size, shown.size - afterNames)
    var worst = 0.0
    var where = ""
    var busiest = 0
    var most = 0
    var total = 0
    var nearest = 99f to ""
    for (tick in 1..course.ticks) {
      val memo = HashMap<Int, Show.Scene>()
      projector.advance(tick) { ahead ->
        memo.getOrPut(ahead) { show.Scene(course.timeAt(max(0, tick + ahead))) }
      }
      val sends = shown.count { it.restart }
      busiest = max(busiest, sends)
      total += sends
      shown.forEach { it.receive(tick) }
      if (tick % 20 == 0) most = max(most, shown.count { it.viewRange > 0 })
      for (star in stars.values) {
        if (!star.visible(tick)) continue
        val away = star.edge(tick, 0f).length()
        if (away < nearest.first) nearest = away to "${course.timeAt(tick)}分"
      }
      val view = show.Scene(course.timeAt(tick)).view
      val flying = view.distance > 0
      // 年を早送りしている間も、星ごとに動きが違う
      val scattered = flying || view.years != show.Scene(course.timeAt(tick + 1)).view.years
      if (!flying)
          for ((name, label) in names.zip(labels)) {
            val star = stars.getValue(Catalog.named.getValue(name).body)
            if (label.viewRange == 0f || !star.visible(tick)) continue
            val at = star.edge(tick, 0f)
            // 頭上を横切るときは、文字の「下」の向きが回る
            val overhead = Vector3f(at).normalize().y > .7f
            assertEquals(
                2.9,
                apart(label.position(tick), at),
                if (scattered) 1.2 else if (overhead) .6 else .3,
                "$id $tick $name",
            )
          }
      for ((k, line) in lines.withIndex()) {
        val s = shown[stars.size + k]
        if (!s.visible(tick)) continue
        val (left, right) = s.edge(tick, -1f) to s.edge(tick, 1f)
        fun at(star: Body) =
            stars[star]?.takeIf { it.visible(tick) }?.edge(tick, 0f)?.takeIf { it.y > FLOOR }
        val a = at(line.a)
        val b = at(line.b)
        val offs = listOfNotNull(a, b).map { minOf(apart(left, it), apart(right, it)) }
        val off = offs.maxOrNull() ?: continue
        // 飛んでいる間は、すぐ横を通る星に引かれて線が大きく回る。補間が直線なので、わずかにずれる
        val limit = (if (scattered) 1.2 else .2) * course.speed
        assertTrue(
            off < limit,
            "$id tick $tick（${course.timeAt(tick)}分） ${line.constellation} $off",
        )
        if (off > worst) {
          worst = off
          where = "${course.timeAt(tick)}分 ${line.constellation}"
        }
      }
    }
    assertTrue(nearest.first > 18, "$id 星が客席を横切る $nearest")
    return Report(worst, where, busiest, total / course.seconds, most)
  }

  @Test
  fun `線と名前は出た瞬間から消えるまで、星から離れない`() {
    for (id in CourseLibrary.BUNDLED) {
      val r = run(id)
      println(
          "$id ずれ${"%.2f".format(r.worst)}度 ${r.where} 送信は多い tick で${r.busiest}・平均毎秒${r.sends} 表示${r.most}"
      )
    }
  }

  /** 上映の [t] 分に見えている、星座線の数。 */
  private fun linesAt(t: Double): Int {
    shown.clear()
    val course = TestCourses.library.all.first { it.id == "trails_and_time" }
    val show = Show(course, ZonedDateTime.parse("2026-12-25T21:00+09:00"))
    val projector = Projector(client.plugin, Location(world, .0, .0, .0), listOf(course))
    projector.stage(show, course.tickAt(t))
    while (!projector.ready) projector.spawnSome(show.Scene(t), 1000)
    val first = Catalog.stars.size + 1
    val lines = shown.subList(first, first + Catalog.segments.size)
    return lines.count { it.viewRange > 0 }
  }

  @Test
  fun `年を進めると歪んだ線から順にほどけ、今へ戻ると元の本数に戻る`() {
    val counts = listOf(1.58, 1.78, 1.94, 2.28).map(::linesAt)
    println("星座線 $counts → ${linesAt(2.55)}")
    assertEquals(counts.sortedDescending(), counts)
    assertTrue(counts.last() < counts.first() / 3, "$counts")
    assertTrue(linesAt(2.55) >= counts.first())
  }

  private companion object {
    /** 目の高さから床まで。これより下は客席から見えない。 */
    const val FLOOR = -1.6f

    /** 夕焼けの板の数。 */
    const val TWILIGHT = 4 * 30 + 20 + 12
  }
}
