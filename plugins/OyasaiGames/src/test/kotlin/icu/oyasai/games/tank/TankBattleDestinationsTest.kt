package icu.oyasai.games.tank

import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.bukkit.configuration.file.YamlConfiguration

class TankBattleDestinationsTest {
  private fun defaults() =
      checkNotNull(javaClass.classLoader.getResourceAsStream("config.yml")).bufferedReader().use {
        YamlConfiguration.loadConfiguration(it)
      }

  private fun assignments(config: TankBattleConfig, team: BattleTeam, count: Int) =
      List(count) { index ->
        battleDestination(config, team, index, count, config.spawnPoints.getValue(team)[index])
      }

  @Test
  fun `both teams have distinct goals and leave sentries beyond the monument`() {
    val config = TankBattleConfig.read(defaults())
    // 人1人と自動操縦5両のときのように、両軍で自動操縦の台数が異なっても重複しない。
    for (red in 1..5) for (blue in 1..5) {
      val west = assignments(config, BattleTeam.RED, red)
      val east = assignments(config, BattleTeam.BLUE, blue)
      val goals = (west + east).map { it.goal }
      assertEquals(red + blue, goals.distinct().size)
      for (group in listOf(west, east)) {
        assertEquals(
            listOf(0, 1, 1, 2, 2)[group.size - 1],
            group.count { !config.inBase(it.goal.x, it.goal.z) },
        )
        assertEquals(group.size, group.map { it.waypoints }.distinct().size)
        for (route in group) {
          assertTrue(route.waypoints.isNotEmpty())
          for (p in route.waypoints + route.goal) {
            assertTrue(config.contains(p.x, p.z))
            assertTrue(abs(p.x) > 8 || abs(p.z) > 13)
            assertEquals(64.0, p.y)
          }
        }
      }
    }
  }

  @Test
  fun `a single guard shares the same flank across teams and respawns`() {
    val config = TankBattleConfig.read(defaults())
    val seen = mutableSetOf<Boolean>()
    for (seed in 0..15) {
      val match = TankBattleMatch(config, Random(seed))
      val north = match.guardNorth
      seen.add(north)
      for (team in BattleTeam.entries) for (count in 2..3) {
        for (from in config.spawnPoints.getValue(team)) {
          val guard = battleDestination(config, team, count - 1, count, from, match.guardNorth)
          assertTrue(guard.guard)
          assertEquals(north, guard.goal.z < 0)
          assertTrue(guard.waypoints.any { if (north) it.z <= -60 else it.z >= 60 })
          assertTrue(config.inBase(guard.support.x, guard.support.z))
        }
      }
    }
    assertEquals(setOf(true, false), seen)
  }

  @Test
  fun `town assignments use mirrored block columns and separate the guards`() {
    val config = TankBattleConfig.read(defaults())
    for (count in 1..5) {
      val west = assignments(config, BattleTeam.RED, count)
      val east = assignments(config, BattleTeam.BLUE, count)
      assertEquals(count, west.map { it.support.cell() }.distinct().size)
      if (count >= 4)
          assertEquals(setOf(true, false), west.filter { it.guard }.map { it.goal.z < 0 }.toSet())
      for ((a, b) in west.zip(east)) {
        assertTrue(config.contains(a.support.x, a.support.z))
        if (a.guard) assertTrue(config.inBase(a.support.x, a.support.z))
        assertEquals(a.waypoints.size, b.waypoints.size)
        for ((p, q) in (a.waypoints + a.goal + a.support).zip(b.waypoints + b.goal + b.support)) {
          assertEquals(p.cell().copy(x = -p.cell().x), q.cell())
        }
      }
    }
  }

  @Test
  fun `three attackers spread before reaching the centre tank in the square`() {
    val config = TankBattleConfig.read(defaults())
    for (team in BattleTeam.entries) {
      val count = 5
      val (north, middle, south) = assignments(config, team, count)
      for (order in listOf(north, south)) {
        val turn = order.waypoints.last()
        assertFalse(config.inBase(turn.x, turn.z))
        assertTrue(abs(turn.x) < abs(middle.waypoints.last().x))
        assertTrue(turn.z * order.goal.z > 0)
        assertTrue(abs(turn.z - middle.goal.z) >= 8.0)
      }
    }
  }

  @Test
  fun `a circular base with the town diameter has all support points inside`() {
    val yaml = defaults()
    yaml.set("tank.battle.base", listOf(0, 0, 14))
    val config = TankBattleConfig.read(yaml)
    for (team in BattleTeam.entries) for (plan in assignments(config, team, 5)) {
      assertTrue(config.inBase(plan.support.x, plan.support.z))
      assertTrue(plan.waypoints.isEmpty())
    }
  }

  @Test
  fun `a shifted circular arena uses its own bounds and no town waypoints`() {
    val yaml = defaults()
    yaml.set("tank.battle.bounds", listOf(510, 710, 100, 300))
    yaml.set("tank.battle.base", listOf(610, 200, 12))
    for ((color, x) in listOf("red" to 550, "blue" to 670)) {
      yaml.set("tank.battle.$color-spawns", List(5) { listOf(x, 80, 180 + 10 * it, 0) })
    }
    val config = TankBattleConfig.read(yaml)
    for (team in BattleTeam.entries) {
      val orders = assignments(config, team, 5)
      assertEquals(3, orders.count { config.inBase(it.goal.x, it.goal.z) })
      assertTrue(orders.all { it.waypoints.isEmpty() })
      assertTrue(orders.all { config.contains(it.goal.x, it.goal.z) && it.goal.y == 80.0 })
    }
  }

  @Test
  fun `sentries use separate flanks even when the base touches the south boundary`() {
    val yaml = defaults()
    yaml.set("tank.battle.base", listOf(-14, 14, 72, 100))
    val config = TankBattleConfig.read(yaml)
    val goals = BattleTeam.entries.flatMap { assignments(config, it, 5) }.map { it.goal }
    assertEquals(10, goals.distinct().size)
    assertTrue(goals.all { config.contains(it.x, it.z) })
    assertEquals(4, goals.count { !config.inBase(it.x, it.z) })
  }

  @Test
  fun `the heavy route planner can pass all assigned junctions on the town streets`() {
    val config = TankBattleConfig.read(defaults())
    val spec = config.vehicles.getValue("heavy").spec
    // 町の主要な障害物だけを左右対称に置く。実ワールドの凹凸・動く車両は含めない。
    val streets = TankTerrain { x, y, z ->
      val u = abs(x)
      y < 64 ||
          u > 150 ||
          abs(z) > 100 ||
          u in 126..130 && abs(z) in 9..16 ||
          u in 127..128 && abs(z) in 34..52 ||
          u in 25..53 && z in -52..-10 ||
          u in 67..112 && z in -52..-10 ||
          u in 62..112 && z in 10..42 ||
          u in 25..48 && z in 10..40 ||
          u in 32..48 && z in 50..70 ||
          u in 28..44 && z in -67..-53 ||
          u in 14..18 && z in 30..52 ||
          u <= 12 && z in -52..-22 ||
          u <= 4 && abs(z) <= 9 ||
          u in 17..20 && z in 12..20
    }
    for (team in BattleTeam.entries) {
      assignments(config, team, 5).forEachIndexed { index, plan ->
        val spawn = config.spawnPoints.getValue(team)[index]
        val at = BotPoint(spawn.x, spawn.y, spawn.z)
        for ((start, end) in
            (listOf(at) + plan.waypoints + plan.goal + plan.support + plan.goal).zipWithNext()) {
          val route = TankRoute(spec, start.cell(), spawn.yaw.toDouble(), end.cell(), streets)
          var found: List<RouteCell>? = null
          for (step in 1..256) {
            found = route.advance(16)
            if (found != null) break
          }
          assertFalse(found.isNullOrEmpty(), "$team $start -> $end")
        }
      }
    }
  }
}
