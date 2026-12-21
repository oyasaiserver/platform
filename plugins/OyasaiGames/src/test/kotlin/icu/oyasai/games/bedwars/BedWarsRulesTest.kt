package icu.oyasai.games.bedwars

import kotlin.test.*

class BedWarsRulesTest {
  @Test
  fun `final kill reward is suppressed while other configured rewards are preserved`() {
    assertEquals(0L, bedWarsRewardAmount("final-kill", 13L))
    assertEquals(0L, bedWarsRewardAmount("final-kill", 0L))
    assertEquals(7L, bedWarsRewardAmount("kill", 7L))
    assertEquals(31L, bedWarsRewardAmount("win", 31L))
    assertEquals(11L, bedWarsRewardAmount("bed-destroy", 11L))
    assertEquals(0L, bedWarsRewardAmount("kill", 0L))
  }

  @Test
  fun `starting inventory follows configured items without an implicit compass`() {
    val fictionalKit = listOf("WOODEN_AXE", "LEATHER_BOOTS")
    assertEquals(fictionalKit, gameStartMaterials(true, fictionalKit))
    assertEquals(listOf("COMPASS"), gameStartMaterials(true, listOf("COMPASS")))
    assertTrue(gameStartMaterials(false, fictionalKit).isEmpty())
    assertFalse("COMPASS" in gameStartMaterials(true, emptyList()))
  }

  @Test
  fun `team assignment balances in configured order and enforces capacity`() {
    val capacities = linkedMapOf("red" to 2, "blue" to 2)
    val members = linkedMapOf<String, String>()
    for ((i, expected) in listOf("red", "blue", "red", "blue").withIndex()) {
      assertEquals(expected, chooseTeam(capacities, members))
      members["player$i"] = expected
    }
    assertNull(chooseTeam(capacities, members))
  }

  @Test
  fun `bed death respawns once and final death gives one kill`() {
    val r =
        BwRules().apply {
          add("first", "red")
          add("second", "blue")
        }
    assertFalse(r.destroyBed("red", "red"))
    assertEquals(false, r.die("first", "second"))
    assertNull(r.die("first", "second"))
    assertEquals(1, r.fighters.getValue("second").kills)
    assertNull(r.winner())
    assertTrue(r.respawn("first"))
    assertFalse(r.respawn("first"))
    assertTrue(r.destroyBed("red", "blue"))
    assertFalse(r.destroyBed("red", "blue"))
    assertEquals(true, r.die("first", "second"))
    assertNull(r.die("first", "second"))
    assertEquals(1, r.fighters.getValue("second").finalKills)
    assertEquals("blue", r.winner())
    assertTrue(r.canFinish())
  }

  @Test
  fun `respawning teammates stay alive until eliminated and same team gets no credit`() {
    val r =
        BwRules().apply {
          add("one", "red")
          add("two", "red")
          add("three", "blue")
        }
    r.die("one", "two")
    assertEquals(0, r.fighters.getValue("two").kills)
    r.eliminate("three")
    assertEquals("red", r.winner())
    r.eliminate("one")
    r.eliminate("two")
    assertTrue(r.canFinish())
    assertNull(r.winner())
    assertFails { r.add("one", "red") }
  }

  @Test
  fun `generator timings scale with level and support case-insensitive timed boundaries`() {
    assertEquals(50L, generatorIntervalTicks(2.5, 1.0))
    assertEquals(25L, generatorIntervalTicks(2.5, 2.0))
    assertEquals(400L, generatorIntervalTicks(30.0, 1.5))
    assertEquals(1L, generatorIntervalTicks(0.001, 1.0))
    assertFails { generatorIntervalTicks(Double.NaN, 1.0) }
    assertFails { generatorIntervalTicks(1.0, 0.0) }
    val schedule = mapOf("diamond-ii" to 30, "Diamond-III" to 70, "EMERALD-II" to 60)
    assertEquals(1, timedGeneratorLevel("diamond", 29, schedule))
    assertEquals(2, timedGeneratorLevel("diamond", 30, schedule))
    assertEquals(3, timedGeneratorLevel("diamond", 70, schedule))
    assertEquals(1, timedGeneratorLevel("emerald", 59, schedule))
    assertEquals(2, timedGeneratorLevel("emerald", 60, schedule))
    assertEquals(defaultGeneratorSchedule, effectiveGeneratorSchedule(emptyMap()))
    assertEquals(schedule, effectiveGeneratorSchedule(schedule))
    assertEquals("diamond-ii" to 20, nextGeneratorEvent(10, schedule))
    assertNull(nextGeneratorEvent(70, schedule))
  }

  @Test
  fun `generator speed multipliers and caps follow Hypixel progression`() {
    assertEquals(1.0, generatorSpeedMultiplier("diamond", 1))
    assertEquals(1.5, generatorSpeedMultiplier("diamond", 2))
    assertEquals(2.5, generatorSpeedMultiplier("diamond", 3))
    assertEquals(3.75, generatorSpeedMultiplier("diamond", 4))
    assertEquals(1.0, generatorSpeedMultiplier("emerald", 1))
    assertEquals(1.5, generatorSpeedMultiplier("emerald", 2))
    assertEquals(2.0, generatorSpeedMultiplier("emerald", 3))
    assertEquals(3.0, generatorSpeedMultiplier("emerald", 4))
    assertEquals(1.0, generatorSpeedMultiplier("iron", 1, forgeLevel = 0))
    assertEquals(1.5, generatorSpeedMultiplier("iron", 1, forgeLevel = 1))
    assertEquals(2.0, generatorSpeedMultiplier("gold", 1, forgeLevel = 2))
    assertEquals(3.0, generatorSpeedMultiplier("gold", 1, forgeLevel = 4))
    assertEquals(48, defaultGeneratorCap("iron"))
    assertEquals(16, defaultGeneratorCap("gold"))
    assertEquals(4, defaultGeneratorCap("diamond"))
    assertEquals(2, defaultGeneratorCap("emerald"))
  }

  @Test
  fun `player gear keeps armor and shears while downgrading tools by one tier down to one`() {
    val gear = BwPlayerGear(armorTier = "IRON", hasShears = true, pickaxeTier = 3, axeTier = 1)
    gear.onDeath()
    assertEquals("IRON", gear.armorTier)
    assertTrue(gear.hasShears)
    assertEquals(2, gear.pickaxeTier)
    assertEquals(1, gear.axeTier)
    gear.onDeath()
    assertEquals(1, gear.pickaxeTier)
    assertEquals(1, gear.axeTier)
    val fresh = BwPlayerGear()
    fresh.onDeath()
    assertEquals(0, fresh.pickaxeTier)
    assertEquals(0, fresh.axeTier)
  }

  @Test
  fun `chooseTeamForGroup keeps parties together when a team has room`() {
    val capacities = linkedMapOf("red" to 2, "blue" to 2, "green" to 2)
    val members = mapOf("a" to "red")
    assertEquals("blue", chooseTeamForGroup(capacities, members, 2))
    assertNull(
        chooseTeamForGroup(capacities, mapOf("a" to "red", "b" to "blue", "c" to "green"), 2)
    )
  }

  @Test
  fun `assignLobbyTeams honors player choices then groups parties then balances`() {
    val p1 = java.util.UUID(0, 1)
    val p2 = java.util.UUID(0, 2)
    val p3 = java.util.UUID(0, 3)
    val p4 = java.util.UUID(0, 4)
    val capacities = linkedMapOf("red" to 2, "blue" to 2)
    val selections =
        linkedMapOf<java.util.UUID, String?>(p1 to "red", p2 to null, p3 to null, p4 to null)
    val assigned = assignLobbyTeams(capacities, selections, listOf(listOf(p2, p3)))
    assertEquals("red", assigned[p1])
    assertEquals("blue", assigned[p2])
    assertEquals("blue", assigned[p3])
    assertEquals("red", assigned[p4])
  }

  @Test
  fun `rejoin with respawning keeps player in respawn state`() {
    val r =
        BwRules().apply {
          add("first", "red")
          add("second", "blue")
        }
    r.eliminate("first")
    assertTrue(r.rejoin("first", "red", respawning = true))
    assertTrue(r.fighters.getValue("first").respawning)
    assertTrue(r.respawn("first"))
    assertFalse(r.fighters.getValue("first").respawning)
  }

  @Test
  fun `trapPrice scales 1 to 2 to 4 and stops at queue limit`() {
    assertEquals(BedWarsPrice("diamond", 1), trapPrice(0))
    assertEquals(BedWarsPrice("diamond", 2), trapPrice(1))
    assertEquals(BedWarsPrice("diamond", 4), trapPrice(2))
    assertNull(trapPrice(3))
  }

  @Test
  fun `rejoin restores only an inactive member whose same team still has a bed`() {
    val r =
        BwRules().apply {
          add("first", "red")
          add("second", "blue")
        }
    assertFalse(r.rejoin("first", "red"))
    r.eliminate("first")
    assertFalse(r.rejoin("first", "blue"))
    assertTrue(r.rejoin("first", "red"))
    assertFalse(r.rejoin("first", "red"))
    r.eliminate("first")
    r.destroyBed("red", "blue")
    assertFalse(r.rejoin("first", "red"))
  }

  @Test
  fun `fractional generator levels increase amount using a bounded weighted draw`() {
    assertEquals(2, generatorAmount(1.25, 0.249))
    assertEquals(2, generatorAmount(1.25, 0.0))
    assertEquals(1, generatorAmount(1.25, 0.25))
    assertEquals(3, generatorAmount(3.0, 0.0))
    assertEquals(0, generatorAmount(0.0, 0.2))
    assertFails { generatorAmount(1.0, 1.0) }
    assertFails { generatorAmount(Double.NaN, 0.2) }
  }

  @Test
  fun `arena lookup rejects ambiguous names and does not guess aliases`() {
    assertEquals("Example", resolveBwName("EXAMPLE", listOf("Example")))
    assertNull(resolveBwName("Exam", listOf("Example")))
    assertNull(resolveBwName("example", listOf("Example", "example")))
  }
}
