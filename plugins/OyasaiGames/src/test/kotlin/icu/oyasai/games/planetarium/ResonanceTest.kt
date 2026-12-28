package icu.oyasai.games.planetarium

import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ResonanceTest {
  private val resonance = Resonance()
  private val a = UUID.randomUUID()
  private val b = UUID.randomUUID()
  private val betelgeuse = Catalog.named.getValue("ベテルギウス")
  private val rigel = Catalog.named.getValue("リゲル")
  private val sirius = Catalog.named.getValue("シリウス")

  @Test
  fun `5秒以内に別の人が同じ星か同じ星座を指すと重なる`() {
    assertNull(resonance.point(a, betelgeuse, 0))
    val match = assertNotNull(resonance.point(b, rigel, 100))
    assertSame(betelgeuse, match.first)
    assertSame(rigel, match.second)
    assertSame(rigel, assertNotNull(resonance.point(a, rigel, 130)).first)
  }

  @Test
  fun `自分だけ・遅すぎる・違う星座なら重ならない`() {
    assertNull(resonance.point(a, betelgeuse, 0))
    assertNull(resonance.point(a, rigel, 30))
    assertNull(resonance.point(b, sirius, 60))
    assertNull(resonance.point(b, betelgeuse, 131))
  }

  @Test
  fun `前に指した星は忘れ、太陽は同じ星どうしのときだけ重なる`() {
    resonance.point(a, betelgeuse, 0)
    resonance.point(a, sirius, 30)
    assertNull(resonance.point(b, rigel, 40), "a が今指しているのはシリウス")
    resonance.clear()
    resonance.point(a, Catalog.sun, 0)
    assertNotNull(resonance.point(b, Catalog.sun, 10))
  }

  @Test
  fun `続けて指すには1秒あける`() {
    resonance.point(a, betelgeuse, 50)
    assertFalse(resonance.ready(a, 69))
    assertTrue(resonance.ready(a, 70))
    assertTrue(resonance.ready(b, 51))
  }

  @Test
  fun `音はどの星でも五音音階に乗り、赤い星ほど低い`() {
    val scale = Pointing.SCALE.map { (Pointing.ROOT * it).toFloat() }
    assertEquals(scale.toSet(), Catalog.stars.map(Pointing::pitch).toSet())
    assertTrue(Pointing.pitch(betelgeuse) < Pointing.pitch(sirius))
    assertTrue(Pointing.pitch(sirius) < Pointing.pitch(rigel))
    // 重なったときの音も、同じ音階のオクターブ違い
    for (p in Pointing.HARMONY) assertTrue(scale.any { it == p || it * 2 == p }, "$p")
    for (p in scale + Pointing.HARMONY) assertTrue(p in .5f..2f)
  }
}
