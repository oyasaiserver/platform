package icu.oyasai.games.tank

import icu.oyasai.games.tank.BattleTeam.BLUE
import icu.oyasai.games.tank.BattleTeam.RED
import java.util.UUID
import kotlin.test.*

class TankBattleRulesTest {
  private val red = List(6) { UUID(1, it.toLong()) }
  private val blue = List(6) { UUID(2, it.toLong()) }
  private val light = BattleVehicle(TankRules.spec("light")!!, 5, false)
  private val heavy = BattleVehicle(TankRules.spec("heavy")!!, 12, true)

  private fun lobby(
      size: Int,
      scoring: BattleScoring = BattleScoring(),
      limits: List<Int> = listOf(1, 1, 1, 2, 2),
  ) =
      TankBattleRules(scoring, limits, minTeamSize = 1).apply {
        repeat(size) {
          assertTrue(join(red[it], RED, light))
          assertTrue(join(blue[it], BLUE, light))
        }
      }

  private fun TankBattleRules.launch() {
    assertTrue(start())
    members.keys.forEach { assertTrue(deploy(it)) }
  }

  private fun TankBattleRules.second(vararg inside: UUID) = repeat(20) { tick(inside.toSet()) }

  @Test
  fun `only equally sized teams of one to five can start`() {
    with(lobby(0)) {
      assertFalse(start())
      assertTrue(join(red[0], RED, light))
      assertFalse(join(red[0], BLUE, heavy))
      assertFalse(start())
      assertFalse(deploy(red[0]))
      leave(red[0])
      assertTrue(members.isEmpty())
    }
    for (size in 1..5) {
      with(lobby(size)) {
        if (size == 5) assertFalse(join(red[5], RED, light))
        launch()
        assertFalse(start())
        assertFalse(join(red[5], RED, light))
        assertFalse(select(red[0], heavy))
        assertFalse(deploy(red[0]))
      }
    }
  }

  @Test
  fun `unfilled slots prevent starting and both sides match the bigger team`() {
    val limits = listOf(1, 1, 1, 2, 2)
    with(TankBattleRules(BattleScoring(), limits)) {
      assertEquals(3, teamSize)
      assertEquals(3, missing(RED))
      assertFalse(start())
      repeat(2) {
        assertTrue(join(red[it], RED, light))
        assertTrue(join(blue[it], BLUE, light))
      }
      assertEquals(1, missing(RED))
      assertEquals(1, missing(BLUE))
      assertFalse(start())
      assertTrue(join(blue[2], BLUE, light))
      assertTrue(join(blue[3], BLUE, light))
      assertEquals(4, teamSize)
      assertEquals(2, missing(RED))
      assertEquals(0, missing(BLUE))
      assertFalse(start())
      assertTrue(join(red[2], RED, light))
      assertTrue(join(red[3], RED, light))
      launch()
      assertEquals(0, missing(RED))
    }
    with(TankBattleRules(BattleScoring(), limits, minTeamSize = 1, maxTeamSize = 1)) {
      assertTrue(join(red[0], RED, light))
      assertFalse(join(red[1], RED, light))
      assertTrue(join(blue[0], BLUE, light))
      launch()
    }
  }

  @Test
  fun `replacement inherits delay even if the vacancy is filled later`() {
    with(lobby(3)) {
      assertTrue(select(red[0], heavy))
      launch()
      leave(red[0])
      destroy(red[1], blue[0])
      second()
      leave(red[1])
      second()
      assertEquals(2, missing(RED))
      assertEquals(0, missing(BLUE))
      assertFalse(join(red[3], BLUE, light))
      assertFalse(join(red[2], RED, light))
      assertTrue(join(red[3], RED, heavy))
      assertEquals(3, members.getValue(red[3]).waitSeconds)
      assertTrue(join(red[4], RED, light))
      assertEquals(10, members.getValue(red[4]).waitSeconds)
      assertEquals(0, missing(RED))
      assertFalse(join(red[5], RED, light))
      repeat(59) { tick(emptySet()) }
      assertFalse(deploy(red[3]))
      tick(emptySet())
      assertTrue(deploy(red[3]))
      assertFalse(deploy(red[4]))
      repeat(140) { tick(emptySet()) }
      assertTrue(deploy(red[4]))
    }
  }

  @Test
  fun `only empty and contested ticks during play are counted`() {
    with(lobby(1, BattleScoring(seconds = 2))) {
      second()
      launch()
      repeat(7) { tick(setOf(red[0])) }
      repeat(22) { tick(setOf(red[0], blue[0])) }
      repeat(11) { tick(emptySet()) }
      assertTrue(finished)
      assertNull(winner)
      second()
      assertEquals(22, contestedTicks)
      assertEquals(11, emptyTicks)
    }
  }

  @Test
  fun `heavy limits are checked per team at start and fixed at that size`() {
    for (size in 2..5) {
      with(lobby(size)) {
        assertTrue(select(red[0], heavy))
        assertTrue(select(red[1], heavy))
        assertTrue(select(blue[0], heavy))
        if (size <= 3) {
          assertFalse(start())
          assertTrue(select(red[1], light))
        }
        launch()
        if (size == 4) leave(red[3])
        destroy(red[1], blue[0])
        assertEquals(size >= 4, select(red[1], heavy))
      }
    }
    with(lobby(1, limits = listOf(0, 0, 0, 0, 0))) {
      assertTrue(select(blue[0], heavy))
      assertFalse(start())
    }
  }

  @Test
  fun `reselection preserves delay of destroyed tank and deployment rechecks free slots`() {
    with(lobby(2)) {
      assertTrue(select(red[0], heavy))
      launch()
      repeat(19) { tick(emptySet()) }
      destroy(red[0], blue[0])
      destroy(red[1], blue[1])
      assertTrue(select(red[1], heavy))
      assertEquals(12, members.getValue(red[0]).waitSeconds)
      repeat(99) { tick(emptySet()) }
      assertEquals(1, members.getValue(red[1]).waitSeconds)
      assertFalse(deploy(red[1]))
      tick(emptySet())
      assertTrue(deploy(red[1]))
      repeat(140) { tick(emptySet()) }
      assertEquals(0, members.getValue(red[0]).waitSeconds)
      assertFalse(deploy(red[0]))
      assertTrue(select(red[0], light))
      assertTrue(deploy(red[0]))
    }
  }

  @Test
  fun `presence changes immediately but scoring requires control`() {
    with(lobby(2)) {
      launch()
      tick(setOf(red[0]))
      assertEquals(CaptureState.RED, capture)
      assertEquals(0, score(RED))
      repeat(79) { tick(setOf(red[0], red[1])) }
      assertEquals(2, score(RED))
      second(red[0], red[1], blue[0])
      assertEquals(CaptureState.CONTESTED, capture)
      assertEquals(2, score(RED))
      assertEquals(0, score(BLUE))
      destroy(red[0], null)
      leave(red[1])
      repeat(10) { second(red[0], red[1], blue[0]) }
      assertEquals(CaptureState.BLUE, capture)
      assertEquals(2, score(BLUE))
      second(red[0], red[1], blue[5])
      assertEquals(CaptureState.EMPTY, capture)
      assertEquals(2, score(RED))
      assertEquals(2, score(BLUE))
    }
  }

  @Test
  fun `destruction scores once and applies configured signed deltas`() {
    with(lobby(2, BattleScoring(capture = -1, kill = 7, loss = -2))) {
      launch()
      repeat(5) { second(red[0]) }
      destroy(red[0], blue[0])
      destroy(red[0], blue[0])
      assertEquals(-3, score(RED))
      assertEquals(7, score(BLUE))
      destroy(blue[0], blue[1])
      assertEquals(5, score(BLUE))
      destroy(blue[1], null)
      assertEquals(3, score(BLUE))
    }
  }

  @Test
  fun `capture threshold ends game once and freezes scores and winner`() {
    with(lobby(1, BattleScoring(target = 3))) {
      launch()
      repeat(5) { second(blue[0]) }
      assertTrue(running)
      second(blue[0])
      assertTrue(finished)
      assertFalse(running)
      assertEquals(BLUE, winner)
      second(red[0])
      destroy(blue[0], red[0])
      leave(blue[0])
      assertFalse(start())
      assertEquals(474, remainingSeconds)
      assertEquals(4, score(BLUE))
      assertEquals(0, score(RED))
      assertEquals(BLUE, winner)
    }
  }

  @Test
  fun `kill can end match between scoring ticks and score cannot wrap`() {
    with(lobby(1, BattleScoring(target = Int.MAX_VALUE, kill = Int.MAX_VALUE))) {
      launch()
      second(red[0])
      destroy(blue[0], red[0])
      assertTrue(finished)
      assertEquals(RED, winner)
      assertEquals(Int.MAX_VALUE, score(RED))
    }
  }

  @Test
  fun `final capture counts before deciding timeout or draw`() {
    with(lobby(1, BattleScoring(seconds = 5))) {
      launch()
      repeat(99) { tick(setOf(blue[0])) }
      assertEquals(1, remainingSeconds)
      assertFalse(finished)
      tick(setOf(blue[0]))
      assertEquals(0, remainingSeconds)
      assertTrue(finished)
      assertEquals(BLUE, winner)
    }
    with(lobby(1)) {
      launch()
      repeat(480) { second() }
      assertTrue(finished)
      assertNull(winner)
    }
  }

  @Test
  fun `a wiped team stays in the match until the last participant leaves`() {
    with(lobby(2)) {
      launch()
      destroy(red[0], blue[0])
      destroy(red[1], blue[0])
      assertEquals(0, score(BLUE))
      leave(red[0])
      assertTrue(running)
      leave(red[1])
      assertTrue(finished)
      assertEquals(BLUE, winner)
    }
  }
}
