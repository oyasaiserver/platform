package icu.oyasai.games.planetarium

import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.joml.Vector3f

/** 環がどの席からも惑星を囲んで見え、シリウスが見えるとおりに隠れて戻るか。時刻は秒。 */
class RingOccultationTest {
  private val show =
      Show(
          TestCourses.library.all.single { it.cosmos == Cosmos.RINGS },
          ZonedDateTime.parse("2026-12-27T21:00+09:00"),
      )
  private val parts = show.course.swarms.single().parts
  private val sirius = Catalog.named.getValue("シリウス")

  /** 中央の席と、中央から離れた席。 */
  private val seats =
      listOf(Vector3f(), Vector3f(4f, 1f, 0f), Vector3f(-5f, 1f, 0f), Vector3f(0f, 1f, -5f))

  private fun scene(s: Double) = show.Scene(s / 60.0)

  private fun toward(s: Double) = Projector.direction(scene(s), sirius.body)

  private fun lit(s: Double) = parts.mapNotNull { it.pose(scene(s)) }

  /** シリウスのにじみを除いた、惑星の板と環の板。 */
  private fun split(s: Double): Pair<List<Swarm.Pose>, List<Swarm.Pose>> {
    val center = Vector3f(RingOccultation.center(s))
    return lit(s)
        .filter {
          val p = it.middle()
          p.length() > 21.45f || Vector3f(p).normalize().dot(toward(s)) < .9995f
        }
        .partition { it.middle().distance(center) < 1.1 * RingOccultation.SIZE }
  }

  @Test
  fun `シリウスは環で弱まり、すき間で戻り、環と惑星に隠れ、反対側では逆の順に戻る`() {
    fun veil(s: Double) = RingOccultation.veil(toward(s), s)
    val clear = listOf(20.0, 50.0, 67.0, 130.0, 145.0, 161.0)
    val dim = listOf(60.0, 136.0)
    val hidden = listOf(74.0, 95.0, 100.0, 105.0, 124.0)
    for (s in clear) assertEquals(1.0, veil(s), 1e-6, "$s 秒")
    for (s in dim) assertTrue(veil(s) in .2..(.4), "$s 秒 ${veil(s)}")
    for (s in hidden) assertEquals(.0, veil(s), 1e-6, "$s 秒")
    for (s in clear) assertNotNull(Projector.position(scene(s), sirius), "$s 秒")
    for (s in hidden) assertNull(Projector.position(scene(s), sirius), "$s 秒")
    // すき間では、星の向きが細いすき間の中にある
    for (s in listOf(67.0, 130.0)) {
      assertTrue(assertNotNull(RingOccultation.radius(toward(s), s)) in 1.93..2.09, "$s 秒")
    }
    assertTrue(assertNotNull(RingOccultation.miss(toward(100.0), 100.0)) < .3)
  }

  @Test
  fun `隠れた星は選べず、戻れば選べる`() {
    fun pick(s: Double) = Projector.starAt(scene(s), Vector3f(), toward(s))
    for (s in listOf(50.0, 67.0, 130.0, 145.0)) assertEquals(sirius, pick(s), "$s 秒")
    for (s in listOf(74.0, 100.0, 124.0)) assertNotEquals(sirius, pick(s), "$s 秒")
  }

  @Test
  fun `輪郭の外とすき間の星は隠さず、濃い環と惑星の裏の星は隠す`() {
    var (gap, hidden) = 0 to 0
    for (s in 20..148 step 4) {
      for (star in Catalog.stars) {
        val p = Projector.direction(scene(s.toDouble()), star.body)
        val veil = RingOccultation.veil(p, s.toDouble())
        val r = RingOccultation.radius(p, s.toDouble()) ?: 9.0
        val miss = RingOccultation.miss(p, s.toDouble()) ?: 9.0
        when {
          miss < .99 || r in 1.53..1.90 -> {
            assertEquals(.0, veil, 1e-6, "$s 秒 $r $miss")
            hidden++
          }
          miss > 1.05 && (r > 2.52 || r < 1.26) -> assertEquals(1.0, veil, 1e-6, "$s 秒 $r $miss")
          miss > 1.05 && r in 1.94..2.08 -> {
            assertEquals(1.0, veil, 1e-6, "$s 秒 $r $miss")
            gap++
          }
        }
      }
    }
    assertTrue(gap > 5 && hidden > 50, "$gap $hidden")
    assertEquals(1.0, RingOccultation.veil(toward(100.0).negate(), 100.0))
    // 環が現れる前と消えた後は、どこも隠さない
    for (t in listOf(1.0, 161.0)) {
      assertTrue(
          Catalog.stars.all {
            RingOccultation.veil(Projector.direction(scene(t), it.body), t) == 1.0
          }
      )
    }
  }

  @Test
  fun `環の板は惑星の中心を通るひとつの面にあり、すき間にも外にもはみ出さない`() {
    for (s in listOf(30.0, 67.0, 100.0, 135.0)) {
      val center = Vector3f(RingOccultation.center(s))
      val rings = split(s).second
      assertTrue(rings.size > 1800, "$s 秒 ${rings.size}")
      for (pose in rings) {
        // きらめきは面を向かないので、真ん中だけを見る
        for (q in
            if (pose.at.scale.y > .1f && pose.at.scale.x > .1f) pose.corners()
            else listOf(pose.middle())) {
          val r = q.distance(center) / RingOccultation.SIZE
          assertTrue(r in 1.24..1.955 || r in 2.065..2.54, "$s 秒 $r")
          // 視線が面に当たる所と、板のある所が同じなら、面の上にある
          val seen = assertNotNull(RingOccultation.radius(Vector3f(q).normalize(), s))
          assertEquals(seen, r, .12, "$s 秒")
        }
      }
    }
  }

  @Test
  fun `どの席からも惑星は円く、手前の環は前を、奥の環は裏を通る`() {
    val s = 100.0
    val center = Vector3f(RingOccultation.center(s))
    val (body, rings) = split(s)
    for (seat in seats) {
      val ahead = Vector3f(center).sub(seat)
      val disc = asin(RingOccultation.SIZE / ahead.length())
      val x = Vector3f(0f, 1f, 0f).cross(ahead).normalize()
      val y = Vector3f(ahead).cross(x).normalize()
      // 輪郭を36に分け、どの向きでも同じ半径まで届くか
      val reach = DoubleArray(36)
      for (q in body.flatMap { it.corners() }) {
        val v = Vector3f(q).sub(seat)
        val k = ((atan2(v.dot(y), v.dot(x)) / (2 * PI) + 1) * 36).toInt() % 36
        reach[k] = max(reach[k], v.angle(ahead) / disc)
      }
      assertTrue(reach.all { it in .92..1.06 }, "$seat ${reach.min()} ${reach.max()}")
      // 重なる順は、板の真ん中までの遠さで決まる
      val depths = body.map { it.middle().distance(seat) }
      val (near, far) = depths.min() to depths.max()
      val over = rings.filter { it.middle().sub(seat).angle(ahead) < .85 * disc }
      val (front, back) = over.partition { it.middle().distance(seat) < ahead.length() }
      assertTrue(front.size > 15 && back.size > 30, "$seat ${front.size} ${back.size}")
      assertTrue(front.all { it.middle().distance(seat) < near }, "$seat 手前")
      assertTrue(back.all { it.middle().distance(seat) > far }, "$seat 奥")
      // 暗い下地は、表面のどの板よりも奥
      val (core, skin) = body.partition { it.argb ushr 24 > 220 }
      assertTrue(
          core.minOf { it.middle().distance(seat) } > skin.maxOf { it.middle().distance(seat) },
          "$seat 下地",
      )
    }
  }

  @Test
  fun `奥の環には惑星の影が落ち、手前の環は途切れない`() {
    val s = 60.0
    val center = Vector3f(RingOccultation.center(s))
    val ahead = Vector3f(center).normalize()
    val x = Vector3f(0f, 1f, 0f).cross(ahead).normalize()
    val counts = Array(2) { IntArray(12) }
    for (pose in split(s).second) {
      val q = pose.middle().sub(center)
      val back = q.dot(ahead) > 0
      val along = ((q.dot(x) / RingOccultation.SIZE + 2.4) / 4.8 * 12).toInt().coerceIn(0, 11)
      counts[if (back) 1 else 0][along]++
    }
    assertTrue(counts[0].all { it > 20 }, counts[0].toList().toString())
    assertTrue(counts[1].any { it < 8 }, counts[1].toList().toString())
  }

  @Test
  fun `環は手前の弧から現れ、星空だけに戻る`() {
    assertEquals(0, lit(.5).size)
    val early = split(7.0).second
    val ahead = Vector3f(RingOccultation.center(7.0)).normalize()
    val center = Vector3f(RingOccultation.center(7.0))
    assertTrue(early.size > 200, "${early.size}")
    assertTrue(early.all { it.middle().sub(center).dot(ahead) < 0 })
    assertTrue(lit(20.0).size > 3000)
    assertTrue(split(160.5).let { it.first.isEmpty() && it.second.isEmpty() })
    assertNotNull(Projector.position(scene(161.0), sirius))
  }

  @Test
  fun `星の名前は、隠れる前に消えて最後に戻る`() {
    assertEquals(1.0, scene(41.0).starNames)
    for (s in 48..150 step 6) assertEquals(.0, scene(s.toDouble()).starNames, "$s 秒")
    assertEquals(1.0, scene(155.0).starNames)
  }
}

/** 板の4つの角。 */
internal fun Swarm.Pose.corners() =
    listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1).map { (x, y) ->
      val corner = Vector3f(Projector.PLATE_CENTER).add(x / 16f, y / 8f, 0f)
      at.rightRotation.transform(corner).mul(at.scale)
      at.leftRotation.transform(corner).add(at.translation)
    }
