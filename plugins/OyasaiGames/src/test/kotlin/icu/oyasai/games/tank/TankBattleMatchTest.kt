package icu.oyasai.games.tank

import icu.oyasai.games.tank.BattleTeam.BLUE
import icu.oyasai.games.tank.BattleTeam.RED
import java.util.UUID
import kotlin.test.*
import org.bukkit.configuration.file.YamlConfiguration

class TankBattleMatchTest {
  private val yaml =
      checkNotNull(javaClass.classLoader.getResourceAsStream("config.yml")).bufferedReader().use {
        YamlConfiguration.loadConfiguration(it)
      }

  private fun setup(vararg changes: Pair<String, Any>): TankBattleMatch {
    for ((key, value) in changes) yaml.set("tank.battle.$key", value)
    val config = TankBattleConfig.read(yaml)
    vehicles = config.vehicles
    return TankBattleMatch(config)
  }

  private lateinit var vehicles: Map<String, BattleVehicle>

  private fun TankBattleMatch.player(team: BattleTeam?, key: String = "light"): UUID {
    val id = UUID.randomUUID()
    val vehicle = vehicles.getValue(key)
    assertTrue(join(id, assertNotNull(place(team, vehicle)), vehicle))
    return id
  }

  private fun TankBattleMatch.launch() {
    assertTrue(start())
    for (id in rules.members.keys - bots) assertTrue(rules.deploy(id))
    dispatchBots(::home) { id, index -> assertEquals(home(id), index) }
    assertTrue(rules.members.values.all { it.alive })
  }

  private fun TankBattleMatch.advance(ticks: Int) = repeat(ticks) { tick { null } }

  @Test
  fun `preview follows changes and bot replacements without committing the lineup`() {
    with(setup()) {
      val id = player(RED)
      assertTrue(requestStart(id, false))
      val early = preview()
      assertEquals(6, early.size)
      assertEquals(1, rules.members.size)
      assertTrue(bots.isEmpty())
      assertTrue(rules.select(id, vehicles.getValue("heavy")))
      val other = player(BLUE, "sherman")
      val changed = preview()
      assertNotEquals(early, changed)
      leave(other)
      val final = preview()
      assertNotEquals(changed, final)
      assertEquals(15, countdownSeconds)
      assertFalse(rules.running)
      launch()
      val config = TankBattleConfig.read(yaml)
      val deployed =
          rules.members
              .map { (key, member) ->
                config.spawnPoints.getValue(member.team)[home(key)] to member.vehicle.spec
              }
              .toMap()
      assertEquals(deployed, final)
    }
  }

  @Test
  fun `only participants and admins can schedule one start with the final roster`() {
    with(setup()) {
      assertFalse(requestStart(null, true))
      val first = player(RED)
      assertFalse(requestStart(UUID.randomUUID(), false))
      assertTrue(requestStart(first, false))
      assertEquals(15, countdownSeconds)
      repeat(100) { assertFalse(countdown()) }
      assertFalse(requestStart(null, true))
      assertEquals(10, countdownSeconds)
      val next = player(BLUE)
      leave(first)
      assertTrue(rules.select(next, vehicles.getValue("heavy")))
      repeat(199) { assertFalse(countdown()) }
      assertFalse(rules.running)
      assertTrue(countdown())
      assertFalse(countdown())
      launch()
      assertTrue(rules.members.getValue(next).vehicle.heavy)
      assertFalse(requestStart(next, false))
    }
  }

  @Test
  fun `empty lobby cancels countdown and invalid final lineup may retry`() {
    with(setup("fill-bots" to false, "min-team-size" to 1)) {
      val first = player(RED)
      assertTrue(requestStart(null, true))
      leave(first)
      val second = player(RED)
      repeat(300) { assertFalse(countdown()) }
      assertTrue(requestStart(second, false))
      repeat(300) { countdown() }
      assertFalse(start())
      assertTrue(requestStart(null, true))
    }
  }

  @Test
  fun `without autofill a vacant seat never becomes a bot`() {
    with(setup("fill-bots" to false, "min-team-size" to 1, "max-team-size" to 2)) {
      assertFalse(start())
      val first = player(RED)
      assertFalse(start())
      val second = player(RED)
      assertNull(place(RED, vehicles.getValue("light")))
      player(null)
      assertFalse(start())
      player(null)
      launch()
      assertTrue(bots.isEmpty())
      leave(first)
      assertEquals(1, rules.missing(RED))
      assertTrue(bots.isEmpty())
      assertNull(place(null, vehicles.getValue("light")))
      leave(second)
      assertTrue(rules.finished)
      assertEquals(BLUE, rules.winner)
    }
  }

  @Test
  fun `failed heavy limit validation rolls back only the bots and keeps the original homes`() {
    with(setup()) {
      assertFalse(start())
      val first = player(RED, "heavy")
      val second = player(RED, "heavy")
      assertFalse(start())
      assertTrue(bots.isEmpty())
      assertEquals(setOf(first, second), rules.members.keys)
      assertEquals(listOf(0, 1), listOf(home(first), home(second)))
      assertTrue(rules.select(second, vehicles.getValue("light")))
      launch()
      assertFalse(start())
      for (team in BattleTeam.entries) {
        val ids = rules.members.filterValues { it.team == team }.keys
        assertEquals(setOf(0, 1, 2), ids.map(::home).toSet())
        assertEquals(1, ids.count { rules.members.getValue(it).vehicle.heavy })
      }
    }
  }

  @Test
  fun `bots use configured vehicles only and cannot evade the heavy limit`() {
    fun roster(key: String, heavy: Boolean) =
        listOf(mapOf("key" to key, "respawn-seconds" to 3, "heavy" to heavy))
    with(setup("vehicles" to roster("heavy", true))) {
      player(RED, "heavy")
      player(BLUE, "heavy")
      assertFalse(start())
      assertTrue(bots.isEmpty())
      assertEquals(2, rules.members.size)
    }
    with(setup("vehicles" to roster("t34", false))) {
      player(RED, "t34")
      player(BLUE, "t34")
      launch()
      assertEquals(4, bots.size)
      assertTrue(bots.all { rules.members.getValue(it).vehicle.spec.key == "t34" })
    }
  }

  @Test
  fun `automatic team choice counts people even if both teams have bots`() {
    with(setup()) {
      player(RED)
      val second = player(null)
      assertEquals(BLUE, rules.members.getValue(second).team)
      player(RED)
      launch()
      assertNotNull(place(RED, vehicles.getValue("light")))
      val joining = player(null)
      assertEquals(BLUE, rules.members.getValue(joining).team)
      assertEquals(2, bots.size)
    }
  }

  @Test
  fun `an empty team gets mixed styles and one heavy and yields its places to people`() {
    with(setup()) {
      repeat(4) { player(RED) }
      launch()
      assertEquals(4, bots.size)
      assertEquals(4, rules.teamSize)
      assertTrue(bots.all { rules.members.getValue(it).team == BLUE })
      val keys = bots.map { rules.members.getValue(it).vehicle.spec.key }
      assertEquals(1, keys.count { it == "heavy" })
      assertTrue(keys.containsAll(listOf("light", "sherman")))
      for (kind in BotStyle.entries) assertEquals(2, bots.count { style(it) == kind })

      val heavy = vehicles.getValue("heavy")
      val seat = assertNotNull(place(null, heavy))
      val old = assertNotNull(seat.replaces)
      assertTrue(rules.members.getValue(old).vehicle.heavy)
      val human = player(null, "heavy")
      assertEquals(BLUE, rules.members.getValue(human).team)
      assertEquals(seat.home, home(human))
      assertFalse(old in rules.members)
      assertFalse(join(UUID.randomUUID(), seat, heavy))
      assertEquals(3, bots.size)
      repeat(3) { player(null) }
      assertTrue(bots.isEmpty())
      assertNull(place(null, heavy))
    }
  }

  @Test
  fun `a destroyed bot switches to an available vehicle after its heavy slot is taken`() {
    with(setup()) {
      val red = player(RED)
      val blue = player(BLUE)
      launch()
      val bot = bots.single {
        val member = rules.members.getValue(it)
        member.team == RED && member.vehicle.heavy
      }
      rules.destroy(bot, blue)
      rules.destroy(red, blue)
      advance(100)
      assertTrue(rules.select(red, vehicles.getValue("heavy")))
      assertTrue(rules.deploy(red))
      advance(140)
      dispatchBots({ null }) { _, _ -> fail("出撃地点が空いていません") }
      assertFalse(rules.members.getValue(bot).alive)
      val spawned = mutableListOf<UUID>()
      repeat(2) { dispatchBots(::home) { id, _ -> spawned += id } }
      assertEquals(listOf(bot), spawned)
      assertFalse(rules.members.getValue(bot).vehicle.heavy)
      assertEquals(1, rules.members.values.count { it.team == RED && it.alive && it.vehicle.heavy })
    }
  }

  @Test
  fun `a handoff in either direction preserves the home and the remaining cooldown`() {
    with(setup()) {
      player(RED, "heavy")
      val leaving = player(RED, "sherman")
      player(RED)
      val blue = player(BLUE)
      launch()
      val index = home(leaving)
      fun substitute() = bots.single { rules.members.getValue(it).team == RED }
      leave(leaving)
      assertFalse(leaving in rules.members)
      assertEquals(140, rules.members.getValue(substitute()).waitTicks)
      assertNull(place(RED, vehicles.getValue("heavy")))
      advance(30)
      val joining = player(RED)
      assertEquals(index, home(joining))
      assertEquals(110, rules.members.getValue(joining).waitTicks)
      advance(109)
      assertFalse(rules.deploy(joining))
      advance(1)
      assertTrue(rules.deploy(joining))
      rules.destroy(joining, blue)
      advance(25)
      leave(joining)
      val replacement = substitute()
      assertEquals(index, home(replacement))
      assertEquals(75, rules.members.getValue(replacement).waitTicks)
      advance(74)
      assertFalse(rules.deploy(replacement))
      advance(1)
      assertTrue(rules.deploy(replacement))
    }
  }

  @Test
  fun requestsYieldHeavyOnNextLifeOnly() {
    with(setup()) {
      val driver = player(RED)
      val other = player(RED)
      val heavy = vehicles.getValue("heavy")
      assertFalse(reserve(driver, heavy, 2))
      assertFalse(reserve(driver, heavy, 0))
      assertTrue(reserve(driver, vehicles.getValue("light"), 3))
      assertEquals(2, home(driver))
      assertEquals(3, point(driver))
      launch()
      deployed(driver)
      assertNull(point(driver))
      val bot = bots.first { rules.members.getValue(it).team == RED }
      assertTrue(rules.members.getValue(bot).vehicle.heavy)
      rules.destroy(driver, null)
      assertTrue(reserve(driver, heavy, 2))
      assertEquals(100, rules.members.getValue(driver).waitTicks)
      assertTrue(rules.members.getValue(bot).alive)
      advance(100)
      assertTrue(rules.deploy(driver))
      rules.destroy(other, null)
      assertFalse(reserve(other, heavy, null))
      rules.destroy(bot, null)
      advance(1)
      assertEquals("sherman", rules.members.getValue(bot).vehicle.spec.key)
      assertEquals(239, rules.members.getValue(bot).waitTicks)
    }
  }
}
