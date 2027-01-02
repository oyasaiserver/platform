package icu.oyasai.games.planetarium

import java.time.ZonedDateTime
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.bukkit.Location
import org.bukkit.util.Transformation
import org.joml.Vector3f

/** 星団・オーロラ・銀河の板が、狙った姿のとおりに見えるか。 */
class SwarmTest {
  private val client = FakeClient()
  private val viewer = client.Viewer("a")

  private fun show(id: String) =
      Show(
          TestCourses.library.all.first { it.id == id },
          ZonedDateTime.parse("2026-12-25T21:00+09:00"),
      )

  private fun swarm(plan: Swarm.Plan) =
      Swarm(client.plugin, Location(client.world, .0, .0, .0), plan)

  /** [ticks] の間、1 tick ずつ進める。 */
  private fun Swarm.run(show: Show, ticks: IntRange, each: (Int) -> Unit = {}) {
    for (now in ticks) {
      val memo = HashMap<Int, Show.Scene>()
      tick(
          { memo.getOrPut(it) { show.Scene(show.course.timeAt(now + it)) } },
          listOf(viewer.player),
      )
      client.shown.forEach { it.receive(now) }
      each(now)
    }
  }

  /** [at] の板の、左右 [side]・上下 [height] の位置。 */
  private fun corner(at: Transformation, side: Int, height: Int): Vector3f {
    val local = Vector3f(Projector.PLATE_CENTER).add(side / 16f, height / 8f, 0f)
    at.rightRotation.transform(local).mul(at.scale)
    return at.leftRotation.transform(local).add(at.translation)
  }

  private val corners = listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1)

  /** [id] の場面 [t]（分）で、見えている板の角が、狙った位置から離れた距離の、上位 [share] を除いた最大。 */
  private fun worst(id: String, t: ClosedRange<Double>, share: Double = .0): Pair<Double, Int> {
    client.shown.clear()
    val show = show(id)
    val plan = Swarm.of(show.course).first()
    val parts = plan.parts
    val swarm = swarm(Swarm.Plan(.0, plan.groups))
    val offs = ArrayList<Double>()
    var seen = 0
    val first = show.course.tickAt(t.start)
    val settled = first + parts.size / 50 + 3 * Swarm.STEP
    swarm.run(show, first..show.course.tickAt(t.endInclusive)) { now ->
      if (now < settled || now % 7 != 0) return@run
      val scene = show.Scene(show.course.timeAt(now - Projector.LAG))
      seen = max(seen, client.shown.count { it.visible(now) })
      for ((s, part) in client.shown.zip(parts)) {
        if (!s.visible(now)) continue
        val pose = part.pose(scene) ?: continue
        offs += corners.maxOf { (x, y) ->
          val p = s.edge(now, x.toFloat(), y.toFloat())
          // 裏返しに置いても見た目は同じなので、いちばん近い角と比べる
          corners.minOf { (a, b) -> corner(pose.at, a, b).distance(p).toDouble() }
        }
      }
    }
    offs.sort()
    return offs[((offs.size - 1) * (1 - share)).toInt()] to seen
  }

  @Test
  fun `星団の中を漂う間も、星は狙った位置から離れない`() {
    // すぐ脇をかすめる数個は、曲がりながら飛び去るので除く
    val (worst, seen) = worst("star_cluster", 1.3..1.7, .01)
    println("星団のずれ ${"%.2f".format(worst)} ブロック 同時に$seen")
    assertTrue(worst < .1, "$worst")
    assertTrue(seen in 1500..4500, "$seen")
  }

  @Test
  fun `オーロラの柱は、うねっても向きや太さが乱れない`() {
    for (t in listOf(.35..(.7), 1.2..1.5)) {
      val (worst, seen) = worst("aurora", t)
      println("オーロラのずれ ${"%.2f".format(worst)} ブロック 同時に$seen")
      assertTrue(worst < 1.35, "$t $worst")
      assertTrue(seen in 900..3200, "$seen")
    }
  }

  @Test
  fun `彗星の尾と氷の環は、動いている間も狙った位置から離れない`() {
    for ((id, t) in listOf("comet_tails" to .9..1.3, "ring_occultation" to 1.0..1.3)) {
      // 頭から伸び出す瞬間の筋は、止まっていた端が急に動くので、長さの向きに少しずれる
      val (most, seen) = worst(id, t, .01)
      val (worst, _) = worst(id, t)
      println("$id のずれ ${"%.2f".format(most)} ブロック 最大${"%.2f".format(worst)} 同時に$seen")
      assertTrue(most < .15 && worst < .5, "$id $most $worst")
      assertTrue(seen in 2500..4200, "$id $seen")
    }
  }

  @Test
  fun `地球と海王星とトリトンは、動いている間も狙った位置から離れない`() {
    for (id in listOf("mars_and_moon", "ice_giants")) {
      val (most, seen) = worst(id, 1.6..1.8, .01)
      println("$id のずれ ${"%.2f".format(most)} ブロック 同時に$seen")
      assertTrue(most < .15, "$id $most")
      assertTrue(seen in 2000..4200, "$id $seen")
    }
  }

  @Test
  fun `重ねて形を作る演目は、途中で止めても暗くなって片付く`() {
    val least =
        mapOf(
            "comet_tails" to 2500,
            "ring_occultation" to 2500,
            "saturn_shadow" to 2500,
            "jupiter_moons" to 2500,
            "mars_and_moon" to 1500,
            "ice_giants" to 1500,
        )
    for ((id, count) in least) {
      client.shown.clear()
      val show = show(id)
      val swarm = swarm(Swarm.of(show.course).single())
      // 天王星から海王星へ替わる1.2分の暗転は避ける
      val stop = show.course.tickAt(if (id == "ice_giants") .9 else 1.2)
      swarm.run(show, stop - 120..stop)
      assertTrue(client.shown.count { it.visible(stop) } > count, id)
      val still = show.course.timeAt(stop)
      for (left in Stage.FADE_OUT - 1 downTo 0) {
        val now = stop + Stage.FADE_OUT - left
        // 空の時刻を止めたまま、明るさだけを落とす
        swarm.leave(
            left,
            { ahead -> show.Scene(still, max(0, left - ahead) / Stage.FADE_OUT.toDouble()) },
            listOf(viewer.player),
        )
        client.shown.forEach { it.receive(now) }
      }
      val end = stop + Stage.FADE_OUT + Projector.LAG
      assertEquals(0, client.shown.count { it.visible(end) }, id)
      swarm.clear()
      assertEquals(0, client.alive, id)
    }
  }

  /** 天井の反対側へ回り込む星が、客席の中を突っ切ると、目の前に大きな板が現れる。 */
  @Test
  fun `板はいつも天井の近くを動き、客席を横切らない`() {
    val flying =
        listOf(
            "star_cluster",
            "aurora",
            "comet_tails",
            "ring_occultation",
            "saturn_shadow",
            "jupiter_moons",
            "mars_and_moon",
            "ice_giants",
        )
    for (id in flying) {
      client.shown.clear()
      val show = show(id)
      val swarm = swarm(Swarm.of(show.course).first())
      var nearest = 99f to ""
      swarm.run(show, 1..show.course.ticks) { now ->
        for (s in client.shown) {
          if (!s.visible(now)) continue
          val away = s.edge(now, 0f).length()
          if (away < nearest.first) nearest = away to "${show.course.timeAt(now)}分"
        }
      }
      assertTrue(nearest.first > 17, "$id $nearest")
    }
  }

  @Test
  fun `銀河は空と一緒に回る`() {
    val (worst, seen) = worst("spring_autumn", .85..1.1)
    println("銀河のずれ ${"%.2f".format(worst)} ブロック 同時に$seen")
    assertTrue(worst < .15, "$worst")
    assertTrue(seen > 700, "$seen")
  }

  @Test
  fun `オーロラは北の低い空の弧から始まり、頭上まで広がって帰る`() {
    val show = show("aurora")
    val parts = Aurora.parts()
    /** 見えている板の、高さ（度）の中ほどと、いちばん南（正が南）。 */
    fun look(t: Double): Pair<Double, Float> {
      val scene = show.Scene(t)
      val at =
          parts
              .mapNotNull { it.pose(scene) }
              .filter { it.argb ushr 24 >= Projector.MIN_ALPHA }
              .map { p ->
                corners.map { (x, y) -> corner(p.at, x, y) }.reduce { a, b -> a.add(b) }.normalize()
              }
      val heights = at.map { Math.toDegrees(Math.asin(it.y.toDouble())) }.sorted()
      return heights[heights.size / 2] to at.maxOf { it.z }
    }
    val (low, north) = look(.1)
    assertTrue(low in 3.0..25.0 && north < 0, "$low $north")
    val (high, south) = look(1.4)
    assertTrue(high > 40 && south > .5, "$high $south")
    assertTrue(look(2.25).let { (height, z) -> height < 25 && z < .1 }, "${look(2.25)}")
    // 始まって4秒で、もう見えている
    val early = parts.mapNotNull { it.pose(show.Scene(4.5 / 60)) }
    assertTrue(early.count { it.argb ushr 24 >= Projector.MIN_ALPHA } > 60, "${early.size}")
  }

  @Test
  fun `板は少しずつ出し、見せるのは観客だけで、終わればすべて片付く`() {
    val show = show("star_cluster")
    val swarm = swarm(Swarm.of(show.course).first { it.from == .0 })
    swarm.run(show, 1..1)
    assertTrue(client.shown.size in 1..50)
    swarm.run(show, 2..60)
    assertEquals(client.shown.size, client.alive)
    assertEquals(client.shown.size, viewer.visible.size)
    val scene = { _: Int -> show.Scene(.1) }
    repeat(60) { swarm.tick(scene, emptyList()) }
    assertEquals(0, viewer.visible.size)
    swarm.clear()
    assertEquals(0 to 0, client.alive to swarm.size)
  }

  @Test
  fun `使い始める時刻までは、板を出さない`() {
    val show = show("spring_autumn")
    val plan = Swarm.of(show.course).single()
    assertTrue(plan.from in .3..(.46), "${plan.from}")
    val swarm = swarm(plan)
    swarm.run(show, 1..20)
    assertEquals(0, client.shown.size)
    assertEquals(emptyList(), Swarm.of(show("main").course))
  }

  @Test
  fun `薄い板は、描かれる濃さのまま色を暗くする`() {
    assertEquals(0, Swarm.argb(0xFFFFFF, .001) ushr 24)
    val faint = Swarm.argb(0xFFFFFF, .055)
    assertTrue(faint ushr 24 >= Projector.MIN_ALPHA)
    assertEquals(127.0, (faint and 255).toDouble(), 2.0)
    assertEquals(0x80FFFFFF.toInt() ushr 24, (Swarm.argb(0xFFFFFF, .503) ushr 24))
  }
}
