package icu.oyasai.games.tank

import java.util.UUID
import kotlin.test.*

class TankBattleHudTest {
  @Test
  fun forecastUsesStrictOvertakeAndCeilAtTheTimeBoundary() {
    assertEquals("敵が占領中！7秒で逆転・30秒で敗北", forecast(152, 140, false, false, 30, 200, 2))
    assertContains(forecast(153, 140, false, false, 31, 200, 2), "7秒で逆転")
    assertContains(forecast(139, 140, false, false, 30, 200, 2), "あと30秒で敗北")
    assertContains(forecast(151, 151, true, false, 25, 200, 2), "あと25秒で勝利")
    assertContains(forecast(151, 151, false, false, 25, 200, 2), "あと25秒で敗北")
  }

  @Test
  fun projectionHandlesBothSidesAndStoppedScores() {
    assertContains(forecast(152, 140, false, false, 6, 200, 2), "引き分け")
    assertContains(forecast(152, 140, false, false, 5, 200, 2), "勝利")
    assertContains(forecast(152, 140, false, false, 7, 200, 2), "敗北")
    assertContains(forecast(140, 152, true, false, 6, 200, 2), "引き分け")
    for (lead in listOf(-1, 0, 1)) {
      for (contested in listOf(false, true)) {
        val hint = forecast(100 + lead, 100, null, contested, 10, 200, 2)
        assertFalse("秒" in hint)
        assertContains(hint, if (contested) "争奪中" else "無人")
        assertContains(hint, if (lead == 0) "同点" else "1点")
      }
    }
    assertFalse("秒" in forecast(100, 99, true, false, 300, 200, 0))
    assertFalse("秒" in forecast(100, 99, false, false, 300, 200, -2))
  }

  @Test
  fun newestThreeKillsExpireIndividuallyAndOnlyParticipantsAreHighlighted() {
    val feed = BattleFeed()
    val (a, b, c) = List(3) { UUID.randomUUID() }
    repeat(4) {
      feed.add(a, b, it.toString())
      feed.advance()
    }
    assertEquals(listOf("§f3", "§f2", "§f1"), feed.lines(c))
    assertTrue(feed.lines(a).all { "★" in it })
    assertEquals(feed.lines(a), feed.lines(b))
    repeat(197) { feed.advance() }
    assertEquals(2, feed.lines(c).size)
    repeat(2) { feed.advance() }
    assertTrue(feed.lines(c).isEmpty())
  }
}
