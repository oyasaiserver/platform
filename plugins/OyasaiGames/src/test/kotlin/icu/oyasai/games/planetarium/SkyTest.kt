package icu.oyasai.games.planetarium

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SkyTest {
  /** 教科書の時角の式で求めた方位・高度と、回転で求めた向きが一致する。 */
  @Test
  fun `回転は時角の式と一致する`() {
    for (lat in listOf(-35.0, 0.0, 35.0)) for (lst in listOf(0.3, 4.8, 12.6, 19.0)) {
      for (ra in 0 until 360 step 30) for (dec in -75..75 step 25) {
        val h = Math.toRadians(lst * 15 - ra)
        val d = Math.toRadians(dec.toDouble())
        val p = Math.toRadians(lat)
        val altitude = asin(sin(d) * sin(p) + cos(d) * cos(p) * cos(h))
        val azimuth = atan2(-cos(d) * sin(h), sin(d) * cos(p) - cos(d) * sin(p) * cos(h))
        val expected = Sky.horizontal(Math.toDegrees(azimuth), Math.toDegrees(altitude))
        val actual = Sky.rotation(lst, lat).transform(Sky.equatorial(ra.toDouble(), dec.toDouble()))
        assertEquals(0f, expected.distance(actual), 1e-5f, "緯度$lat 恒星時$lst 赤経$ra 赤緯$dec")
      }
    }
  }

  @Test
  fun `北極星は北の空に緯度の高さで見える`() {
    val v = Sky.rotation(3.0, 35.0).transform(Sky.equatorial(37.95, 89.26))
    assertEquals(35.0, Math.toDegrees(asin(v.y.toDouble())), 1.0)
    assertTrue(v.z < -.8f)
  }

  @Test
  fun `床の下だけを隠す`() {
    assertTrue(Projector.isBelowFloor(-10f, .3f))
    assertFalse(Projector.isBelowFloor(-1.6f, .3f), "床の高さではもう出ている")
    assertFalse(Projector.isBelowFloor(-10f, 8f), "長い線は一部でも床の上に出ていれば残す")
  }
}
