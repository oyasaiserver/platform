package icu.oyasai.games.tank

import kotlin.random.Random
import kotlin.test.*

class TankBotTest {
  private val self = BotVehicle(1, BotPoint(0.5, 0.0, 0.5), 0.0, TankRules.spec("medium")!!, 2.0)
  private val enemy = self.copy(id = 2, position = BotPoint(0.5, 0.0, 60.5))
  private val goal = BotPoint(0.5, 0.0, 20.5)
  private val flat = TankTerrain { _, y, _ -> y < 0 }

  private fun bot(style: BotStyle = BotStyle.CAUTIOUS) =
      TankBot(BotDifficulty.HARD.defaults, style, Random(45))

  private fun TankBot.step(
      me: BotVehicle = self,
      speed: Double = 0.0,
      friends: List<BotVehicle> = emptyList(),
      enemies: List<BotVehicle> = emptyList(),
      terrain: TankTerrain = flat,
      clear: (BotPoint, BotPoint) -> Boolean = { _, _ -> true },
  ) = tick(me, speed, me.position.copy(y = 2.0), goal, friends, enemies, terrain, clear)

  @Test
  fun `starts within three seconds even if the far objective is inside a building`() {
    val nav = TankNavigator()
    val building = TankTerrain { _, y, z -> y < 0 || z >= 140 }
    val keys = List(60) { nav.drive(self, 0.0, goal.copy(z = 150.5), emptyList(), building) }
    assertTrue(keys.any { it.forward })
  }

  @Test
  fun `stalled hull can reverse off a single step`() {
    val nav = TankNavigator()
    val rubble = TankTerrain { _, y, z -> y < 0 || (z == 2 && y == 0) }
    val atop = self.copy(position = self.position.copy(y = 1.0))
    nav.backUp(12)
    assertTrue(nav.drive(atop, 0.0, goal, emptyList(), rubble).backward)
  }

  @Test
  fun `stalled hull backs out and replans even if the yaw cannot change`() {
    val bot = bot()
    val controls = List(75) { bot.step().controls }
    val first = controls.indexOfFirst { it.forward }
    val reverse = controls.indexOfFirst { it.backward }
    assertTrue(first >= 0 && reverse > first)
    assertTrue(controls.drop(reverse).any { it.forward })
  }

  @Test
  fun `brakes for an ally that moves into the stopping distance then resumes`() {
    val bot = bot()
    repeat(7) { bot.step() }
    val friend = enemy.copy(position = self.position.copy(z = 12.5))
    assertTrue(bot.step(speed = 0.25, friends = listOf(friend)).controls.backward)
    assertFalse(bot.step(friends = listOf(friend)).controls.forward)
    assertTrue(List(24) { bot.step().controls }.any { it.forward })
  }

  @Test
  fun `cautious driver holds fire through cover then retreats after an actual shot`() {
    val bot = bot()
    val targets = listOf(enemy)
    val aim = assertNotNull(List(12) { bot.step(enemies = targets) }.last().aim)
    assertTrue(aim.ready)
    bot.fired(aim)
    val retreat = bot.step(enemies = targets)
    assertTrue(retreat.controls.backward)
    assertNull(bot.step(enemies = targets) { _, _ -> false }.aim)
  }

  @Test
  fun `retreat cannot back into a friendly tank or go over a cliff`() {
    val bot = bot()
    val aim = assertNotNull(List(12) { bot.step(enemies = listOf(enemy)) }.last().aim)
    bot.fired(aim)
    val friend = enemy.copy(id = 3, position = self.position.copy(z = -8.0))
    assertFalse(bot.step(friends = listOf(friend)).controls.backward)
    bot.fired(aim)
    assertFalse(bot.step(terrain = TankTerrain { _, y, z -> z >= -3 && y < 0 }).controls.backward)
  }

  @Test
  fun `cautious driver seeks a covered position off to the side`() {
    val bot = bot()
    val aim = assertNotNull(List(12) { bot.step(enemies = listOf(enemy)) }.last().aim)
    bot.fired(aim)
    val controls = List(12) { bot.step { from, _ -> from.x < 5 }.controls }
    assertTrue(controls.any { it.left })
    assertFalse(controls.any { it.backward })
  }

  @Test
  fun `flanker uses a lateral waypoint and loses aim immediately when occluded`() {
    val bot = bot(BotStyle.FLANKER)
    val targets = listOf(enemy)
    // 正面の敵まで 60。24 進んだ交差点で横道へ入る。
    repeat(18) { bot.step(enemies = targets) }
    val orders =
        (0..96).map { i ->
          bot.step(
              me = self.copy(position = self.position.copy(z = 0.5 + i * 0.25)),
              enemies = targets,
          )
        } + bot.step(me = self.copy(position = self.position.copy(z = 24.5)), enemies = targets)
    assertTrue(orders.any { it.controls.left || it.controls.right })
    assertNull(bot.step(enemies = targets) { _, _ -> false }.aim)
  }

  @Test
  fun `drives alongside an ally outside the swept width`() {
    val bot = bot()
    val friend = enemy.copy(position = BotPoint(8.5, 0.0, 1.5))
    assertTrue(List(15) { bot.step(friends = listOf(friend)) }.any { it.controls.forward })
  }

  @Test
  fun `backs straight into cover behind the hull without turning around`() {
    val bot = bot()
    val aim = assertNotNull(List(12) { bot.step(enemies = listOf(enemy)) }.last().aim)
    bot.fired(aim)
    val keys = bot.step { from, _ -> from.z >= -5 }.controls
    assertTrue(keys.backward)
    assertFalse(keys.left || keys.right)
  }

  @Test
  fun `blocked flanking waypoints do not prevent advancing down the road`() {
    val bot = bot(BotStyle.FLANKER)
    val street = TankTerrain { x, y, _ -> y < 0 || kotlin.math.abs(x) > 10 }
    assertTrue(
        List(20) { bot.step(enemies = listOf(enemy), terrain = street) }.any { it.controls.forward }
    )
  }

  @Test
  fun `small destination changes allow incremental search to finish`() {
    val bot = bot()
    val keys =
        List(20) { tick ->
          bot.tick(
                  self,
                  0.0,
                  self.position,
                  goal.copy(z = 60.5 + tick / 4),
                  emptyList(),
                  emptyList(),
                  flat,
              ) { _, _ ->
                true
              }
              .controls
        }
    assertTrue(keys.any { it.forward })
  }
}
