package icu.oyasai.games.tank

import kotlin.test.Test
import kotlin.test.assertEquals

class TankPatrolTest {
  private val entry = BotPoint(-9.5, 64.0, -9.0)
  private val corner = BotPoint(-1.5, 64.0, -13.0)
  private val capture = BattleDestination(entry, emptyList(), corner, false)
  private val guard = BattleDestination(BotPoint(-18.0, 64.0, -16.0), emptyList(), entry, true)

  @Test
  fun `both roles move after thirty quiet seconds and reset on contact`() {
    for (order in listOf(capture, guard)) {
      val patrol = BattlePatrol()
      fun next(): BotPoint {
        patrol.assign(order, false)
        return patrol.destination(order.goal, order.goal)
      }
      repeat(599) { assertEquals(order.goal, next()) }
      patrol.contact()
      repeat(599) { assertEquals(order.goal, next()) }
      assertEquals(order.support, next())
      repeat(599) { assertEquals(order.support, next()) }
      assertEquals(order.goal, next())
    }
  }

  @Test
  fun `a lost base recalls the sentry immediately without pulling the attacker away`() {
    val patrol = BattlePatrol()
    repeat(1200) {
      patrol.assign(guard, true)
      assertEquals(entry, patrol.destination(guard.goal, guard.goal))
    }
    patrol.assign(capture, true)
    assertEquals(entry, patrol.destination(entry, entry))
  }

  @Test
  fun `the quiet drive from spawn does not replace the initial route`() {
    val patrol = BattlePatrol()
    patrol.assign(guard, false)
    repeat(900) {
      assertEquals(guard.goal, patrol.destination(entry.copy(x = -100.0), guard.goal))
    }
  }
}
