package icu.oyasai.games.planetarium

import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.joml.Vector3d
import org.joml.Vector3f

/** 土星と木星の、見せ場ごとの並びと形。 */
class GiantsTest {
  private fun poses(kind: Cosmos, second: Double): List<Swarm.Pose> {
    val show =
        Show(
            TestCourses.library.all.single { it.cosmos == kind },
            ZonedDateTime.parse("2026-12-27T21:00+09:00"),
        )
    val scene = show.Scene(second / 60)
    return show.course.swarms.single().parts.mapNotNull { it.pose(scene) }
  }

  /** 板の真ん中の向き。 */
  private val Swarm.Pose.toward: Vector3d
    get() {
      val p = at.rightRotation.transform(Vector3f(.0125f, .125f, 0f)).mul(at.scale)
      return Vector3d(at.leftRotation.transform(p).add(at.translation)).normalize()
    }

  private fun Swarm.Pose.channel(shift: Int) = argb shr shift and 255

  /** 向き [d] の先の、環の面での半径と、影の中心から測った角度。面に届かなければ null。 */
  private fun onRing(f: Sight, d: Vector3d): Pair<Double, Double>? {
    val v = f.toBody(d)
    val far = -f.eye.z / v.z
    if (far <= 0) return null
    val (x, y) = f.eye.x + v.x * far to f.eye.y + v.y * far
    val around = atan2(y, x) - PI
    return hypot(x, y) to abs(around - 2 * PI * Math.round(around / (2 * PI)))
  }

  @Test
  fun `環の面を、決めた時刻に北から南へ抜ける`() {
    assertTrue(Saturn.sight(Saturn.CROSSING - 4).eye.z > 0)
    assertTrue(Saturn.sight(Saturn.CROSSING + 4).eye.z < 0)
    assertTrue(abs(Saturn.sight(Saturn.CROSSING).eye.z) < .02)
  }

  @Test
  fun `土星の本体は、手前の環と奥の環の間に挟まる`() {
    val f = Saturn.sight(70.0)
    val (front, back) =
        poses(Cosmos.SATURN, 70.0)
            .filter { p -> onRing(f, p.toward)?.first?.let { it in 1.55..2.2 } == true }
            .partition { f.ahead.angle(it.toward) < f.disc * .8 && it.at.translation.length() < 24 }
    assertTrue(front.size > 20, "腹を横切る環 ${front.size}")
    assertTrue(back.any { it.at.translation.length() > 26 }, "裏へ回る環")
  }

  @Test
  fun `夜の側では、本体の影の中に明るい環が残らない`() {
    for (s in listOf(118.0, 130.0, 145.0)) {
      val f = Saturn.sight(s)
      var lit = 0
      for (p in poses(Cosmos.SATURN, s)) {
        // 氷の青白い光だけを数える
        if (p.channel(0) < 60 || p.channel(0) < p.channel(16)) continue
        val (r, around) = onRing(f, p.toward) ?: continue
        if (r !in 1.53..2.27) continue
        lit++
        assertTrue(around > Saturn.shadow(r) - .05, "$s 秒 半径 $r")
      }
      assertTrue(lit > 200, "$s 秒 $lit")
    }
  }

  @Test
  fun `大赤斑は、決めた時刻に木星の正面を通る`() {
    val f = Jupiter.sight(Jupiter.SPOT_TIME)
    val red =
        poses(Cosmos.JUPITER, Jupiter.SPOT_TIME).filter {
          it.at.translation.length() < 24.7 && it.channel(16) > 2 * it.channel(8)
        }
    assertTrue(red.size > 100, "${red.size}")
    val middle = red.fold(Vector3d()) { sum, p -> sum.add(p.toward) }.normalize()
    val (spot, front) = f.ground(middle) to f.eye
    assertTrue(abs(atan2(spot.y, spot.x) - atan2(front.y, front.x)) < Math.toRadians(8.0))
    assertTrue(Math.toDegrees(asin(spot.z)) in -26.0..-17.0, "大赤斑は南半球にある")
  }

  @Test
  fun `月の影が2つ以上、同時に雲の上へ落ちる`() {
    val f = Jupiter.sight(88.0)
    val spots = ArrayList<Vector3d>()
    for (p in poses(Cosmos.JUPITER, 88.0)) {
      if (p.argb and 0xFFFFFF != 0x070405) continue
      assertTrue(p.toward.angle(f.ahead) < f.disc, "影が木星の外に出ている")
      if (spots.none { it.angle(p.toward) < .03 }) spots += p.toward
    }
    assertTrue(spots.size >= 2, "${spots.size}")
  }

  @Test
  fun `夜の側では、両方の極にオーロラがともる`() {
    val f = Jupiter.sight(133.0)
    val (north, south) =
        poses(Cosmos.JUPITER, 133.0)
            .filter {
              it.channel(0) > 120 &&
                  it.channel(0) > 1.5 * it.channel(16) &&
                  abs(it.toward.angle(f.ahead) - f.disc) < .3 * f.disc
            }
            .partition { f.toBody(it.toward).z > f.toBody(Vector3d(f.ahead)).z }
    assertTrue(north.size > 40 && south.size > 40, "${north.size} ${south.size}")
  }

  @Test
  fun `月は、手前と奥の両方を通る`() {
    for (m in listOf(Jupiter.Moon.IO, Jupiter.Moon.EUROPA)) {
      val sides =
          (56..104)
              .mapNotNull { s ->
                Jupiter.moon(m, s.toDouble())?.let {
                  it.distance * m.size < Jupiter.sight(s.toDouble()).distance
                }
              }
              .toSet()
      assertEquals(setOf(true, false), sides, "$m")
    }
    assertNotNull(Jupiter.moon(Jupiter.Moon.GANYMEDE, 86.0))
  }
}
