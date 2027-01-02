package icu.oyasai.games.planetarium

import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.joml.Vector3d
import org.joml.Vector3f

/** 冥王星の空と、土星の環の中の、見せ場ごとの並びと形。 */
class IceWorldsTest {
  private fun show(kind: Cosmos) =
      Show(
          TestCourses.library.all.single { it.cosmos == kind },
          ZonedDateTime.parse("2026-12-27T21:00+09:00"),
      )

  private fun Show.at(second: Double) = Scene(second / 60)

  private fun poses(kind: Cosmos, second: Double): List<Swarm.Pose> {
    val show = show(kind)
    val scene = show.at(second)
    return show.course.swarms.single().parts.mapNotNull { it.pose(scene) }
  }

  private val Swarm.Pose.toward
    get() = Vector3d(middle()).normalize()

  private fun Swarm.Pose.channel(shift: Int) = argb shr shift and 255

  private val Swarm.Pose.bright
    get() = (channel(16) + channel(8) + channel(0)) / 3

  private fun Swarm.Pose.isBlue() = channel(0) > 60 && channel(0) > 1.5 * channel(16)

  /** カロンの円盤を作る板。地面や太陽は含まない。 */
  private fun charon(second: Double) =
      poses(Cosmos.PLUTO, second).filter {
        it.toward.angle(PlutoCharon.charonAt) < PlutoCharon.CHARON * .97 &&
            it.middle().length() in 20.4f..20.8f
      }

  @Test
  fun `星空が2周しても、カロンは空の一点から動かない`() {
    val first = charon(30.0).map { it.middle() }
    assertTrue(first.size > 1000, "${first.size}")
    for (s in listOf(45.0, 60.0, 78.0, 92.0)) {
      val now = charon(s).map { it.middle() }
      assertEquals(first.size, now.size, "$s 秒")
      for ((a, b) in first.zip(now)) assertTrue(a.distance(b) < 1e-3f, "$s 秒")
    }
    val sky = show(Cosmos.PLUTO).course.sky
    val hours = sky.last { it.at < 1.58 }.hour - sky.first().hour
    assertTrue(hours > 48, "$hours 時間")
  }

  @Test
  fun `カロンは同じ場所で満ち欠けをくり返す`() {
    val light = (30..90 step 2).map { s -> charon(s.toDouble()).map { it.bright }.average() }
    val turns = (1 until light.size - 1).map { light.subList(it - 1, it + 2) }
    val full = turns.count { (a, b, c) -> b > a && b >= c && b > 90 }
    val dark = turns.count { (a, b, c) -> b < a && b <= c && b < 45 }
    assertTrue(full >= 2 && dark >= 1, "$light")
  }

  @Test
  fun `太陽は、日食のときにだけカロンの裏へ入る`() {
    val show = show(Cosmos.PLUTO)
    fun away(s: Double) = PlutoCharon.sun(show.at(s)).angle(PlutoCharon.charonAt)
    for (s in 0..90) assertTrue(away(s.toDouble()) > PlutoCharon.CHARON, "$s 秒")
    for (s in 97..107) assertTrue(away(s.toDouble()) < PlutoCharon.CHARON * .97, "$s 秒")
  }

  @Test
  fun `青い輪は冥王星を途切れず一周し、カロンの縁には付かない`() {
    val f = PlutoCharon.pluto(128.0)
    val right = Vector3d(f.ahead).cross(.0, 1.0, .0).normalize()
    val top = Vector3d(right).cross(f.ahead)
    val sides = HashSet<Int>()
    for (p in poses(Cosmos.PLUTO, 128.0).filter { it.isBlue() }) {
      assertTrue(p.toward.angle(f.ahead) / f.disc in .93..1.35, "輪の外に青い光がある")
      val a = atan2(p.toward.dot(top), p.toward.dot(right))
      sides += Math.floorMod((a / (2 * PI) * 36).toInt(), 36)
    }
    assertTrue(sides.size >= 35, "$sides")
    for (s in listOf(20.0, 91.0, 100.0)) {
      val rim =
          poses(Cosmos.PLUTO, s).filter { it.toward.angle(PlutoCharon.charonAt) in .18..(.26) }
      assertEquals(0, rim.count { it.isBlue() }, "$s 秒")
    }
  }

  @Test
  fun `星空は、冥王星の北極を中心に回る`() {
    val show = show(Cosmos.PLUTO)
    val pole = Sky.equatorial(132.99, -6.16)
    for (s in 30..90 step 10) {
      val now = show.at(s.toDouble()).rotation.transform(Vector3f(pole))
      assertTrue(now.angle(Sky.horizontal(.0, 28.0)) < .01f, "$s 秒")
    }
  }

  @Test
  fun `ダフニスの波は、内側では先へ、外側では後ろへ続き、静かな側には立たない`() {
    val s = 116.0
    val moon = InsideRings.moon(s)
    fun most(side: Double, ahead: IntRange) = ahead.maxOf {
      abs(InsideRings.swell(side, .0, moon + it, s))
    }
    assertTrue(most(-1.0, 4..40) > 2.5 && most(1.0, -40..-4) > 2.5)
    assertEquals(.0, most(-1.0, -40..-1))
    assertEquals(.0, most(1.0, 1..40))
    // 縁から離れるほど低い
    fun high(d: Double) = (4..40).maxOf { abs(InsideRings.swell(-1.0, d, moon + it, s)) }
    assertTrue(high(.0) > high(6.0) && high(6.0) > high(16.0))
  }

  @Test
  fun `波は日なたと長い影に分かれる`() {
    val v = InsideRings.view(110.0)
    val sheet =
        poses(Cosmos.INSIDE, 110.0).filter {
          it.middle().length() in 20.9f..23.3f &&
              it.argb ushr 24 == 255 &&
              it.middle().y > 4 &&
              it.toward.angle(v.saturn.ahead) > v.saturn.disc * 1.1
        }
    val (dark, light) = sheet.count { it.bright < 70 } to sheet.count { it.bright > 200 }
    assertTrue(dark > 40 && light > 40, "暗い面 $dark 明るい面 $light")
  }
}
