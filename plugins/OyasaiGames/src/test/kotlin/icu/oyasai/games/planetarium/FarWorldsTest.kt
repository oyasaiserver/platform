package icu.oyasai.games.planetarium

import icu.oyasai.games.planetarium.TrappistHarmony.Planet
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.joml.Vector3d
import org.joml.Vector3f

/** 光速の旅と TRAPPIST-1 の、見せ場ごとの並びと色。 */
class FarWorldsTest {
  private val ahead = Sky.horizontal(176.0, 62.0)
  private val sun = Vector3d(Sky.horizontal(233.5, 12.5))

  private fun apart(a: Vector3f, b: Vector3f) =
      Math.toDegrees(acos(a.dot(b).toDouble().coerceIn(-1.0, 1.0)))

  private fun Planet.seen(s: Double) = TrappistHarmony.body(this, s).sight

  @Test
  fun `速くなるほど真横の星は前へ寄り、減速すると元の位置へ戻る`() {
    val side = Vector3f(ahead).cross(0f, 1f, 0f).normalize()
    // 光速の50%で60度、90%で約26度、いちばん速いところで約13度
    for ((s, want) in listOf(5.0 to 90.0, 36.0 to 60.0, 72.0 to 25.8, 124.0 to 12.7)) {
      assertEquals(want, apart(ahead, RelativisticFlight.lens(side, s)), .5, "$s 秒")
    }
    for (azimuth in 0 until 360 step 15) {
      val p = Sky.horizontal(azimuth.toDouble(), 20.0)
      assertTrue(apart(p, RelativisticFlight.lens(Vector3f(p), 155.0)) < .1)
    }
  }

  @Test
  fun `前の光は青く、後ろの光は赤くなって消える`() {
    val back = Vector3f(ahead).negate()
    for (s in listOf(72.0, 100.0, 124.0)) {
      val front = RelativisticFlight.color(.6, ahead, s)
      val rear = RelativisticFlight.color(.6, back, s)
      assertTrue(front and 255 > front shr 16 and 255, "$s 秒 前")
      assertTrue(rear shr 16 and 255 > 2 * (rear and 255), "$s 秒 後ろ")
      assertTrue(RelativisticFlight.veil(back, s) < .1, "$s 秒 後ろは見えない")
    }
    assertEquals(1.0, RelativisticFlight.veil(back, 5.0), 1e-9)
  }

  @Test
  fun `惑星が太陽の前を通り、円盤の内側に収まる`() {
    val c = Planet.C.seen(TrappistHarmony.ECLIPSE)
    assertTrue(TrappistHarmony.body(Planet.C, TrappistHarmony.ECLIPSE).distance < 1)
    assertTrue(c.ahead.angle(sun) + c.disc < TrappistHarmony.SUN_SIZE)
    assertTrue(TrappistHarmony.covered(TrappistHarmony.ECLIPSE) > .9)
  }

  @Test
  fun `最後は6つの惑星が太陽から一筋の弧に並び、どれも重ならない`() {
    for (s in listOf(TrappistHarmony.ALIGNED, 135.0, 150.0)) {
      val row = Planet.entries.map { it.seen(s) }.sortedBy { it.ahead.angle(sun) }
      for ((a, b) in row.zipWithNext()) {
        assertTrue(a.ahead.angle(b.ahead) > a.disc + b.disc, "$s 秒")
      }
      // 太陽と両端の惑星を通る大円から外れない
      val pole = Vector3d(sun).cross(row[2].ahead).normalize()
      assertTrue(row.all { abs(asin(it.ahead.dot(pole))) < Math.toRadians(.5) }, "$s 秒")
      assertTrue(row.all { it.ahead.y > .2 }, "$s 秒")
      assertTrue(row.last().ahead.angle(sun) > Math.toRadians(100.0), "$s 秒")
    }
  }

  @Test
  fun `兄弟の惑星は、地球から見る満月よりずっと大きく、5つ以上が同時に浮かぶ`() {
    val up = Planet.entries.map { it.seen(36.0) }.filter { it.ahead.y > .1 }
    assertTrue(up.size >= 5, "${up.size}")
    // 満月の見かけの半径は約0.26度
    assertTrue(up.all { it.disc > Math.toRadians(4.0) })
  }
}
