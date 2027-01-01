package icu.oyasai.games.tank

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TankWaypointTest {
  private val start = BotPoint(0.5, 0.0, 0.5)
  private val east = start.copy(x = 20.5)
  private val west = start.copy(x = -19.5)
  private val goal = start.copy(z = 32.5)

  @Test
  fun `passing a junction advances only that vehicle and identical orders keep its progress`() {
    val a = TankWaypoints()
    val b = TankWaypoints()
    val second = east.copy(z = 32.5)
    a.update(listOf(east, second))
    b.update(listOf(east, second))
    assertEquals(second, a.next(east.copy(x = east.x - 4), goal, true))
    a.update(listOf(east, second))
    assertEquals(second, a.next(start, goal, true))
    assertEquals(east, b.next(start, goal, true))
    assertEquals(goal, a.next(second, goal, true))
    assertEquals(goal, a.next(start, goal, true))
    a.update(listOf(west))
    assertEquals(west, a.next(start, goal, true))
    a.update(emptyList())
    assertEquals(goal, a.next(start, goal, true))
  }

  @Test
  fun `a blocked waypoint expires after stalled driving but not during combat or progress`() {
    val path = TankWaypoints()
    path.update(listOf(east))
    assertEquals(east, path.next(start, goal, true))
    repeat(399) { assertEquals(east, path.next(start, goal, true)) }
    val closer = start.copy(x = start.x + 1.0)
    assertEquals(east, path.next(closer, goal, true))
    repeat(500) { assertEquals(east, path.next(closer, goal, false)) }
    repeat(399) { assertEquals(east, path.next(closer, goal, true)) }
    assertEquals(goal, path.next(closer, goal, true))
  }

  @Test
  fun `two crews with the same destination turn towards their own roads`() {
    val car = BotVehicle(1, start, 0.0, TankRules.spec("sherman")!!, 2.0)
    val flat = TankTerrain { _, y, _ -> y < 0 }
    fun drive(via: BotPoint): TankControls {
      val bot = TankBot(BotDifficulty.NORMAL.defaults, BotStyle.CAUTIOUS, Random(3))
      repeat(60) {
        bot.setWaypoints(listOf(via))
        val keys =
            bot.tick(car, 0.0, start, goal, emptyList(), emptyList(), flat) { _, _ -> true }
                .controls
        if (keys.left || keys.right || keys.forward || keys.backward) return keys
      }
      error("vehicle did not start")
    }
    assertTrue(drive(east).left)
    assertTrue(drive(west).right)
  }
}
