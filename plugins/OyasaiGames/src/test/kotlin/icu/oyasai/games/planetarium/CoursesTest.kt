package icu.oyasai.games.planetarium

import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.log10
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.joml.Vector3d
import org.joml.Vector3f

/** 見せ方の違うコースが、字幕で言うとおりの空を見せるか。 */
class CoursesTest {
  private val now = ZonedDateTime.parse("2026-12-25T21:00+09:00")

  private fun show(id: String) = Show(TestCourses.library.all.first { it.id == id }, now)

  private fun star(name: String) = Catalog.named.getValue(name)

  private fun Show.see(name: String, t: Double) = Projector.direction(Scene(t), star(name).body)

  private fun altitude(p: Vector3f) = Math.toDegrees(Math.asin(p.y.toDouble()))

  private fun apart(a: Vector3f, b: Vector3f) =
      Math.toDegrees(acos(a.dot(b).toDouble().coerceIn(-1.0, 1.0)))

  private fun Show.visible(name: String, t: Double) =
      Projector.position(Scene(t), star(name)) != null

  private val pole = Sky.horizontal(0.0, 35.0)

  @Test
  fun `星の光跡は、跡を残す間に7時間ぶん回り、始まってすぐ動き出す`() {
    val show = show("trails_and_time")
    val span = checkNotNull(show.course.trails)
    fun turned(from: Double, to: Double) = apart(show.see("ミンタカ", from), show.see("ミンタカ", to))
    assertEquals(7.0 * 15, turned(span.from, 1.02), 2.0)
    assertTrue(turned(span.from, .2) > 10)
    assertEquals(0.0, turned(1.03, 1.09), .1)
  }

  @Test
  fun `年を早めると、ベガが真北に近づいたあと、軸はちょうどひと回りする`() {
    val show = show("trails_and_time")
    assertEquals("西暦約1万4千年　真北の近くにベガ", show.caption(1.31))
    assertTrue(apart(show.see("北極星", 1.1), pole) < 1)
    assertTrue(apart(show.see("ベガ", 1.31), pole) < 7)
    assertTrue(apart(show.see("北極星", 1.31), pole) > 40)
    for (name in listOf("北極星", "リゲル", "アルカイド")) {
      assertTrue(apart(show.see(name, 1.1), show.see(name, 1.57)) < 2, name)
    }
  }

  @Test
  fun `百万年で馴染みの星座は崩れ、最後は今の空へ戻る`() {
    val show = show("trails_and_time")
    assertEquals(998_000.0, show.Scene(2.28).view.years, 1.0)
    assertEquals("西暦約100万年　今の星座は　ほとんど残らない", show.caption(2.28))
    // 駆け抜ける近くの星と、ほとんど動かない遠くの星
    fun moved(name: String) = apart(show.see(name, 1.58), show.see(name, 2.28))
    for (name in listOf("アルクトゥルス", "シリウス", "プロキオン", "ポルックス")) {
      assertTrue(moved(name) > 65, "$name ${moved(name)}")
    }
    assertTrue(moved("リゲル") < 3)
    // 星座の中の星どうしの間隔が、大きく変わる
    fun gap(a: String, b: String, t: Double) = apart(show.see(a, t), show.see(b, t))
    for ((a, b) in
        listOf(
            "ドゥベー" to "メラク", // 北斗七星
            "アルカイド" to "ミザール",
            "シェダル" to "カフ", // カシオペヤ座
            "レグルス" to "アルギエバ", // しし座
            "カストル" to "ポルックス", // ふたご座
        )) {
      val change = abs(gap(a, b, 2.28) - gap(a, b, 1.58))
      assertTrue(change > 10, "$a $b $change")
    }
    val shoulder = gap("ベテルギウス", "ベラトリックス", 2.28)
    assertTrue(abs(shoulder - gap("ベテルギウス", "ベラトリックス", 1.58)) > 3, "$shoulder")
    // 今の空へ戻る
    assertTrue(show.Scene(2.55).view.plain)
    assertTrue(apart(show.see("アルクトゥルス", 1.09), show.see("アルクトゥルス", 2.54)) < .1)
  }

  @Test
  fun `固有運動のあとも、星座線の端は星の今の位置にある`() {
    val view = show("trails_and_time").Scene(2.28).view
    val stars = Catalog.stars.associateBy { it.body }
    var moved = 0
    for (s in Catalog.segments.filter { it.constellation == "UMa" }) {
      for (end in listOf(s.a, s.b)) {
        val star = stars[end] ?: continue
        assertEquals(view.direction(star.body), view.direction(end))
        if (apart(view.direction(end), end.direction) > 10) moved++
      }
    }
    assertTrue(moved > 10)
  }

  @Test
  fun `街明かりが消えるほど星が増え、消えきってから天の川が出る`() {
    val show = show("lost_and_light")
    val counts = listOf(.06, .25, .4, .6).map { Projector.visibleStars(show.Scene(it)) }
    assertTrue(counts[0] in 10..20, "$counts")
    assertEquals(counts.sorted(), counts)
    assertTrue(counts.last() > 400, "$counts")
    assertEquals("街明かりの下の空　見えている星　${counts[0]}個", show.caption(.06))
    for (i in 0..230) {
      val scene = show.Scene(i / 100.0)
      // 天の川も霞も不透明な板なので、霞が見えているうちは天の川を出さない
      if (scene.cityLight > .05) assertEquals(0.0, scene.milkyWay, 1e-9)
    }
    assertEquals(1.0, show.Scene(.8).milkyWay)
  }

  @Test
  fun `いちど闇に戻った空へ、近い星から順に灯る`() {
    val show = show("lost_and_light")
    assertEquals(0, Projector.visibleStars(show.Scene(.95)))
    assertEquals(0.0, show.Scene(.95).milkyWay)
    assertEquals(1, Projector.visibleStars(show.Scene(1.09)))
    val order = listOf("シリウス", "プロキオン", "アルデバラン", "ベテルギウス", "リゲル")
    val times = order.map { name -> (95..230).first { show.visible(name, it / 100.0) } / 100.0 }
    assertEquals(times.sorted(), times)
    // 字幕が出ている間に、その星が見える
    for (c in show.course.captions) {
      val name = order.firstOrNull { it in c.text } ?: continue
      assertTrue(show.visible(name, c.at + .06), c.text)
    }
    assertEquals(1.0, show.Scene(2.21).milkyWay)
    assertEquals("南東の空", Show.direction(show.see("シリウス", 1.05)))
    assertEquals("東の空", Show.direction(show.see("プロキオン", 1.18)))
    assertEquals(42.8, star("カペラ").body.lightYears)
    assertEquals(66.6, star("アルデバラン").body.lightYears)
  }

  @Test
  fun `流星嵐は、しし座の昇る東から全天へ広がり、静まってから明ける`() {
    val show = show("meteor_storm")
    val shower = show.course.showers.single()
    val rates = listOf(.13, .5, .95, 1.5, 2.05, 2.2).map(shower::perMinute)
    assertTrue(rates[0] in 39.0..50.0 && rates[1] in 150.0..250.0, "$rates")
    assertEquals(listOf(900.0, 6000.0, 0.0), listOf(rates[2], rates[3], rates[5]))
    // 毎分4500個以上の嵐が、40秒ほど続く
    val storm = (0..240).count { shower.perMinute(it / 100.0) >= 4500 } * .6
    assertTrue(storm in 38.0..45.0, "$storm")
    // 嵐の間、放射点は高い空にある
    for (t in listOf(1.17, 1.5, 1.86)) {
      assertTrue(altitude(show.Scene(t).rotation.transform(Vector3f(shower.radiant))) > 45, "$t")
    }
    assertEquals(4, show.course.captions.size)
    assertTrue(show.course.streaks.first().at * 60 <= 4.0)
    assertTrue(show.course.streaks.last().at > shower.rate.last().at)
  }

  @Test
  fun `星団への旅は、中心を通って地球へ帰る`() {
    val show = show("star_cluster")
    val cluster = checkNotNull(show.course.cluster)
    fun away(t: Double) = show.Scene(t).position.distance(Vector3d(cluster.center))
    assertEquals(
        "東の空",
        Show.direction(show.Scene(.1).rotation.transform(Vector3f(cluster.center).normalize())),
    )
    assertTrue(away(1.2) < 1.5, "${away(1.2)}")
    // 「中心の10光年」と言う間はその中に、「外縁へ」と言う頃は星のまばらな所にいる
    for (t in listOf(1.2, 1.35, 1.5)) assertTrue(away(t) < 10, "$t ${away(t)}")
    assertTrue(away(.9) in 72.0..200.0, "${away(.9)}")
    assertTrue(show.Scene(2.45).view.plain)
    assertEquals(0.0, show.Scene(2.35).galaxies)
    assertTrue(show.Scene(2.55).galaxies > .9)
    assertEquals("地球から2万2千光年　星団の外縁へ", show.caption(.86))
  }

  @Test
  fun `星団の中心では、マイナス等級の星が全天に散らばる`() {
    val cluster = checkNotNull(show("star_cluster").course.cluster)
    val seen =
        cluster.members.map { m ->
          m.offset.normalize(Vector3d()) to m.magnitude + 5 * log10(m.offset.length() / 32.616)
        }
    val bright = seen.filter { it.second < 0 }
    assertTrue(bright.size > 500, "${bright.size}")
    // どちらを向いても明るい星がある
    for (x in listOf(-1, 1)) for (y in listOf(-1, 1)) for (z in listOf(-1, 1)) {
      assertTrue(bright.count { (d, _) -> d.x * x > 0 && d.y * y > 0 && d.z * z > 0 } > 40)
    }
    // 種は固定なので、作り直しても同じ
    val again = Cluster(cluster.center, cluster.members.size).members
    assertEquals(cluster.members.map { it.magnitude }, again.map { it.magnitude })
    // 金色が多数で、青白い星が混ざる
    val blue = cluster.members.count { (it.color and 255) > (it.color shr 16) }
    assertTrue(blue.toDouble() / cluster.members.size in .15..(.35), "$blue")
  }

  @Test
  fun `春と秋の空は、字幕で言う方角に見える`() {
    val show = show("spring_autumn")
    fun there(ra: Double, dec: Double, t: Double) =
        show.Scene(t).rotation.transform(Sky.equatorial(ra, dec))
    fun galactic(t: Double) = altitude(show.Scene(t).rotation.transform(Sky.galactic(0.0, 90.0)))
    // 銀河の北極・南極が高いほど、天の川は地平線へ退く
    assertTrue(galactic(.1) > 60, "${galactic(.1)}")
    assertTrue(galactic(1.13) < 45, "${galactic(1.13)}")
    assertTrue(galactic(1.6) < -10, "${galactic(1.6)}")
    assertTrue(altitude(show.see("レグルス", .36)) > 45 && altitude(show.see("スピカ", .36)) > 25)
    assertEquals("南の高い空", "南の高い空".takeIf { it in show.caption(.35).orEmpty() })
    assertTrue(altitude(there(187.7, 12.4, .7)) > 55)
    // 「ほぼ真上」の四辺形
    assertTrue(altitude(there(0.0, 22.0, 1.55)) > 70)
    assertTrue(altitude(there(10.685, 41.269, 1.7)) > 70)
    // 夏の天の川の字幕が出ている間、こと座とわし座が高い
    for (name in listOf("ベガ", "アルタイル")) assertTrue(altitude(show.see(name, 1.2)) > 40, name)
  }

  @Test
  fun `銀河は天の川を避け、おとめ座の向きに集まる`() {
    fun latitude(g: Galaxies.Galaxy) = abs(90 - apart(g.direction, Sky.galactic(0.0, 90.0)))
    assertTrue(Galaxies.all.size > 600)
    val low = Galaxies.all.count { latitude(it) < 15 }
    assertTrue(low < Galaxies.all.size * .08, "$low")
    fun near(ra: Double, dec: Double) =
        Galaxies.all.count { apart(it.direction, Sky.equatorial(ra, dec)) < 10 }
    assertTrue(near(187.7, 12.4) > 60, "${near(187.7, 12.4)}")
    assertTrue(near(187.7, 12.4) > 8 * near(270.0, -20.0))
    // 明るいものから灯る
    val (bright, faint) = Galaxies.all.minBy { it.magnitude } to Galaxies.all.maxBy { it.magnitude }
    assertTrue(Galaxies.light(bright, .4) > .9 && Galaxies.light(faint, .4) == 0.0)
    assertEquals(listOf(0.0, 1.0), listOf(Galaxies.light(bright, 0.0), Galaxies.light(faint, 1.0)))
  }

  @Test
  fun `新しい4本は2分半前後で、始まって6秒以内に大きく変わる`() {
    for (id in listOf("meteor_storm", "star_cluster", "aurora", "spring_autumn")) {
      val show = show(id)
      assertTrue(show.course.minutes in 2.3..2.6, id)
      assertEquals(null, show.course.sunset, id)
      val first =
          listOfNotNull(
                  show.course.streaks.firstOrNull()?.at,
                  show.course.figures.values.flatten().minOfOrNull { it.from },
                  show.course.aurora.firstOrNull { it.light > 0 }?.at,
              )
              .min()
      assertTrue(first * 60 <= 6, "$id $first")
    }
  }

  @Test
  fun `距離の境目の星は薄く出す`() {
    val scene = show("lost_and_light").Scene(1.5)
    assertEquals(100.0, scene.horizon, 1e-6)
    assertEquals(listOf(1.0, 1.0, 0.0), listOf(8.6, 100.0, 116.0).map(scene::reached))
    assertEquals(.5, scene.reached(107.5), 1e-9)
    assertEquals(1.0, show("main").Scene(1.0).reached(1e7))
  }
}
