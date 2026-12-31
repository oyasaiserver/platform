package icu.oyasai.games.planetarium

import java.time.ZonedDateTime
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.joml.Vector3f

/** 彗星の頭と尾が、字幕で言う向きに見えるか。角度は度。 */
class CometTailsTest {
  private val show =
      Show(
          TestCourses.library.all.single { it.cosmos == Cosmos.COMET },
          ZonedDateTime.parse("2026-12-27T21:00+09:00"),
      )
  private val parts = show.course.swarms.single().parts

  private fun azimuth(p: Vector3f) =
      Math.toDegrees(atan2(p.x.toDouble(), -p.z.toDouble())).mod(360.0)

  private fun apart(a: Vector3f, b: Vector3f) =
      Math.toDegrees(
          acos(Vector3f(a).normalize().dot(Vector3f(b).normalize()).coerceIn(-1f, 1f).toDouble())
      )

  /** [s] 秒に見えている板。 */
  private fun lit(s: Double) =
      parts
          .mapNotNull { it.pose(show.Scene(s / 60)) }
          .filter {
            it.argb ushr 24 >= Projector.MIN_ALPHA
          }

  /** 板の色が、青い尾・金色の尾のどちらに近いか。 */
  private fun Swarm.Pose.blue() = (argb and 255) > (argb shr 16 and 255) + 40

  private fun Swarm.Pose.gold() = (argb shr 16 and 255) > (argb and 255) + 40

  private fun List<Swarm.Pose>.near(p: Vector3f, degrees: Double) = filter {
    apart(it.middle(), p) < degrees
  }

  @Test
  fun `頭は4秒で灯り、南東から南を通って南西へ動く`() {
    // いちばん濃い芯の板
    val core = lit(4.0).maxBy { it.argb ushr 24 }
    assertTrue(core.argb ushr 24 > 200, "${core.argb ushr 24}")
    assertTrue(apart(core.middle(), CometTails.head(4.0)) < .5)
    for ((s, want) in listOf(.0 to 135.0, 72.0 to 180.0, 144.0 to 225.0)) {
      assertEquals(want, azimuth(CometTails.head(s)), 2.0, "$s 秒")
    }
    assertEquals(0, lit(.5).size)
  }

  @Test
  fun `青い尾は天頂を越え、金色の尾とは先で大きく開く`() {
    val (blue, gold) = CometTails.ion(72.0, 1.0) to CometTails.dust(72.0, 1.0)
    // 南にある頭から天頂を越えて、北側へ入る
    assertTrue(CometTails.head(72.0).z > 0 && blue.z < 0, "$blue")
    assertTrue(apart(blue, gold) in 22.0..25.0, "${apart(blue, gold)}")
    val plates = lit(72.0)
    // 光る板が、どちらの尾の中心線にも途切れず並ぶ
    for (k in 1..16) {
      val u = k / 20.0
      assertTrue(plates.near(CometTails.ion(72.0, u), 1.5).any { it.blue() }, "青 $u")
      assertTrue(plates.near(CometTails.dust(72.0, u), 2.0).any { it.gold() }, "金 $u")
    }
    assertTrue(plates.any { it.blue() && it.middle().z < 0 })
    // 先端ほど淡い
    fun light(u: Double) = plates.near(CometTails.ion(72.0, u), 1.5).maxOf { it.argb ushr 24 }
    assertTrue(light(.2) > light(.85), "${light(.2)} ${light(.85)}")
  }

  @Test
  fun `青い尾が先に西へ振れ、金色の尾が後を追う`() {
    val (head, blue) = CometTails.head(96.0) to CometTails.ion(96.0, 1.0)
    assertTrue(blue.x < head.x - .1, "$blue $head")
    assertTrue(CometTails.dust(96.0, 1.0).x > blue.x + .1)
    val west = lit(96.0).filter { it.blue() && Vector3f(it.middle()).normalize().x < head.x - .1 }
    assertTrue(west.size > 100, "${west.size}")
  }

  @Test
  fun `金の粒、青い糸、頭の順に消え、星だけが残る`() {
    val (gold, blue) = lit(131.0).let { all -> all.count { it.gold() } to all.count { it.blue() } }
    // 金色で残るのは太陽の目印だけ
    assertTrue(gold <= LAYERS && blue > 100, "$gold $blue")
    assertTrue(lit(137.0).let { it.isNotEmpty() && it.size <= 40 }, "${lit(137.0).size}")
    assertEquals(0, lit(142.0).size)
    assertTrue(Projector.visibleStars(show.Scene(142.0 / 60)) > 100)
    assertEquals(1.0, show.Scene(142.0 / 60).catalogLight, 1e-9)
  }

  @Test
  fun `両方の尾が開く間は、曲の盛り上がりと重なる`() {
    for (s in 65..102 step 4) {
      val plates = lit(s.toDouble())
      assertTrue(plates.count { it.blue() } > 300, "$s 秒 青")
      assertTrue(plates.count { it.gold() } > 300, "$s 秒 金")
    }
  }
}
