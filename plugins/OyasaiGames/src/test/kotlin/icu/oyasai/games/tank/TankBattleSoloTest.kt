package icu.oyasai.games.tank

import icu.oyasai.games.tank.BattleTeam.BLUE
import icu.oyasai.games.tank.BattleTeam.RED
import java.util.UUID
import kotlin.random.Random
import kotlin.test.*
import org.bukkit.configuration.file.YamlConfiguration

class TankBattleSoloTest {
  private val config =
      checkNotNull(javaClass.classLoader.getResourceAsStream("config.yml")).bufferedReader().use {
        TankBattleConfig.read(YamlConfiguration.loadConfiguration(it))
      }
  private val match = TankBattleMatch(config, Random(76))
  private val rules = match.rules
  private val human = UUID(0, 1)
  private val light = config.vehicles.getValue("light")
  private val positions = mutableMapOf<UUID, BotPoint>()

  private fun spawn(id: UUID, index: Int) {
    val p = config.spawnPoints.getValue(rules.members.getValue(id).team)[index]
    positions[id] = BotPoint(p.x, p.y, p.z)
  }

  private fun launch() {
    assertTrue(match.join(human, assertNotNull(match.place(RED, light)), light))
    assertTrue(match.start())
    assertTrue(rules.deploy(human))
    spawn(human, match.home(human))
    match.dispatchBots(match::home, ::spawn)
    assertEquals(5, match.bots.size)
    assertEquals(6, positions.size)
    for (side in BattleTeam.entries) {
      val ids = rules.members.filterValues { it.team == side }.keys
      assertEquals(3, ids.size)
      assertEquals(1, ids.count { rules.members.getValue(it).vehicle.heavy })
      assertEquals(BotStyle.entries.toSet(), ids.filter { it != human }.map(match::style).toSet())
    }
  }

  private fun advance(ticks: Int) =
      repeat(ticks) {
        match.tick(positions::get)
        match.dispatchBots(match::home, ::spawn)
      }

  @Test
  fun `fill order is drawn per match independently of the common guard flank`() {
    val seen = mutableSetOf<Pair<Boolean, BattleTeam>>()
    for (seed in 0..31) {
      val game = TankBattleMatch(config, Random(seed))
      assertTrue(game.join(human, assertNotNull(game.place(RED, light)), light))
      assertTrue(game.start())
      val order = game.bots.map { game.rules.members.getValue(it).team }.distinct()
      assertEquals(game.fillOrder, order)
      seen.add(game.guardNorth to order.first())
      for (id in game.bots) {
        val side = game.rules.members.getValue(id).team
        val points = config.spawnPoints.getValue(side)
        val plan = game.destination(id, points.first())
        if (plan.guard) {
          assertEquals(game.guardNorth, plan.goal.z < 0)
          assertEquals(plan.goal, game.destination(id, points.last()).goal)
        }
      }
    }
    assertEquals(4, seen.size)
  }

  /** 車体座標と砲弾の撃破通知を入力し、既定の人数・時間・得点で1試合を通す。 */
  @Test
  fun `solo match captures loses tanks accepts a substitute and reaches a decision`() {
    launch()
    val enemy =
        match.bots.single {
          val m = rules.members.getValue(it)
          m.team == BLUE && m.vehicle.spec.key == "light"
        }
    val ally = match.bots.first { rules.members.getValue(it).team == RED }
    advance(20)
    assertEquals(20, rules.emptyTicks)
    positions[enemy] = BotPoint(10.0, 64.0, -9.0)
    advance(100)
    assertEquals(2, rules.score(BLUE))
    positions[human] = BotPoint(-10.0, 64.0, 9.0)
    advance(20)
    assertEquals(20, rules.contestedTicks)
    assertEquals(0, rules.score(RED))

    rules.destroy(enemy, human)
    positions.remove(enemy)
    advance(99)
    assertEquals(1, rules.members.getValue(enemy).waitTicks)
    assertFalse(enemy in positions)
    advance(1)
    assertEquals(0, rules.score(RED))
    assertEquals(0, rules.gauge.percent)
    assertTrue(rules.members.getValue(enemy).alive)
    assertTrue(positions.getValue(enemy).x > 100)
    rules.destroy(human, enemy)
    positions.remove(human)
    assertEquals(2, rules.score(BLUE))
    positions[ally] = BotPoint(-9.0, 64.0, 0.0)
    advance(100)
    assertTrue(rules.select(human, config.vehicles.getValue("sherman")))
    assertTrue(rules.deploy(human))
    spawn(human, 1)

    val guest = UUID(0, 2)
    val place = assertNotNull(match.place(null, light))
    assertEquals(BLUE, place.team)
    val previous = assertNotNull(place.replaces)
    assertTrue(match.join(guest, place, light))
    positions.remove(previous)
    assertFalse(previous in rules.members)
    assertTrue(rules.deploy(guest))
    spawn(guest, place.home)
    assertEquals(4, match.bots.size)
    val before = match.bots.toSet()
    match.leave(guest)
    positions.remove(guest)
    val substitute = (match.bots - before).single()
    assertEquals(5, match.bots.size)
    assertEquals(BLUE, rules.members.getValue(substitute).team)
    advance(99)
    assertFalse(substitute in positions)
    advance(1)
    assertEquals(6, positions.size)
    assertEquals(12, rules.score(RED))
    val remaining = config.scoring.target - rules.score(RED)
    advance(remaining / config.scoring.capture * 20 - 1)
    assertTrue(rules.running)
    advance(1)
    assertEquals(config.scoring.target, rules.score(RED))
    assertEquals(RED, rules.winner)
    assertTrue(rules.finished)
    assertFalse(rules.running)
  }

  @Test
  fun `five pilots leave their spawns and reach capture on flat ground`() {
    launch()
    val bots = match.bots.toList()
    val vehicles =
        bots
            .mapIndexed { index, id ->
              val member = rules.members.getValue(id)
              val point = config.spawnPoints.getValue(member.team)[match.home(id)]
              BotVehicle(
                  index,
                  positions.getValue(id),
                  point.yaw.toDouble(),
                  member.vehicle.spec,
                  1.5,
              )
            }
            .toMutableList()
    val speed = DoubleArray(bots.size)
    val terrain = TankTerrain { x, y, z -> y < 64 || !config.contains(x.toDouble(), z.toDouble()) }
    val orders = bots.map { id ->
      val team = rules.members.getValue(id).team
      match.destination(id, config.spawnPoints.getValue(team)[match.home(id)])
    }
    val brains = bots.mapIndexed { i, id ->
      TankBot(config.difficulty.defaults, match.style(id), Random(i)).apply {
        setBattle(orders[i], false)
      }
    }
    // 射線なしの平地。実際の判断と速度・旋回式を使い、車体の表示とブロック衝突は省く。
    val moved = mutableSetOf<Int>()
    for (tick in 1..1800) {
      for ((i, id) in bots.withIndex()) {
        val self = vehicles[i]
        val team = rules.members.getValue(id).team
        val allies = vehicles.filter {
          it.id != i && rules.members.getValue(bots[it.id]).team == team
        }
        brains[i].setBattle(orders[i], rules.capture.owner?.let { it != team } == true)
        val drive =
            brains[i]
                .tick(
                    self,
                    speed[i],
                    self.position,
                    orders[i].goal,
                    allies,
                    emptyList(),
                    terrain,
                ) { _, _ ->
                  false
                }
                .controls
        speed[i] = TankRules.nextSpeed(self.spec, speed[i], drive.forward, drive.backward)
        val yaw = TankRules.nextYaw(self.spec, self.yaw, drive.left, drive.right)
        val p = self.position
        val at =
            p.copy(
                x = p.x + TankRules.forwardX(yaw) * speed[i],
                z = p.z + TankRules.forwardZ(yaw) * speed[i],
            )
        if (kotlin.math.abs(at.x) < 125) moved += i
        vehicles[i] = self.copy(position = at, yaw = yaw)
        positions[id] = at
      }
      match.tick(positions::get)
      if (moved.size == 5 && rules.contestedTicks >= 20) break
    }
    assertEquals(5, moved.size)
    assertEquals(CaptureState.CONTESTED, rules.capture)
    val previous = rules.score(RED)
    // 得点判定の間に両軍が入れば競合のまま。青を排除した後の占領点を確認する。
    for (id in bots.filter { rules.members.getValue(it).team == BLUE }) {
      rules.destroy(id, human)
      positions.remove(id)
    }
    // 出撃点に戻った青を拠点に戻さず、最大10秒の奪還と次の得点判定まで進める。
    for (i in 1..220) {
      advance(1)
      if (rules.score(RED) > previous) break
    }
    assertEquals(CaptureState.RED, rules.capture)
    assertEquals(previous + 2, rules.score(RED))
  }
}
