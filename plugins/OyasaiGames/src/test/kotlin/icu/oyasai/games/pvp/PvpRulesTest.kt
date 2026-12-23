package icu.oyasai.games.pvp

import java.io.File
import java.math.BigDecimal
import kotlin.test.*
import org.junit.jupiter.api.io.TempDir

class PvpRulesTest {
  @Test
  fun `unqualified bets select only one matching arena`() {
    val targets = mapOf("first" to listOf("red", "blue"), "second" to listOf("alpha", "beta"))
    assertEquals("first", resolveBetArena("RED", targets))
    assertEquals("second", resolveBetArena("alp", targets))
    assertNull(resolveBetArena("missing", targets))
    assertNull(resolveBetArena("red", targets + ("third" to listOf("red"))))
  }

  @Test
  fun `spawn protection includes radius boundary and excludes other worlds`() {
    val spawn = Point("arena", 0.0, 0.0, 0.0)
    assertTrue(spawn.near(Point("arena", 3.0, 4.0, 0.0), 5))
    assertFalse(spawn.near(Point("arena", 3.0, 4.0, 1.0), 5))
    assertFalse(spawn.near(Point("other", 0.0, 0.0, 0.0), 5))
    assertFalse(spawn.near(spawn, 0))
  }

  @Test
  fun `names are case insensitive and ambiguous shortcuts cannot join`() {
    val names = listOf("Duel_v2", "Duel_side", "Battle")
    assertEquals("Duel_v2", resolveName("DUEL_V2", names))
    assertEquals("Duel_v2", resolveName("duel", names))
    assertNull(resolveName("du", names))
    assertNull(resolveName("duel", listOf("Duel_v2", "Duel_new")))
    assertEquals("Duel", resolveName("duel", listOf("Duel", "Duel_v2")))
    assertEquals("Duel_v2", resolveName("v2", names))
    assertEquals("Battle", resolveName("batt", names))
    assertNull(resolveName("", names))
  }

  @Test
  fun `each goal ends for the correct side and deaths are idempotent after elimination`() {
    for (goal in Goal.entries) {
      val rules = MatchRules(goal, 1)
      rules.add("alpha", "red")
      rules.add("beta", "blue")
      rules.death("beta", "alpha")
      assertEquals(setOf(if (goal.teams) "red" else "alpha"), rules.winners())
      if (!goal.kills) {
        rules.death("beta", "alpha")
        assertEquals(1, rules.fighters.getValue("beta").deaths)
      }
    }
  }

  @Test
  fun `team lives are shared and individual team lives eliminate only one player`() {
    val shared = MatchRules(Goal.TeamLives, 2)
    val individual = MatchRules(Goal.TeamPlayerLives, 1)
    for (rules in listOf(shared, individual)) {
      rules.add("one", "red")
      rules.add("two", "red")
      rules.add("three", "blue")
      rules.death("one", null)
      assertNull(rules.winners())
    }
    assertFalse(individual.fighters.getValue("one").active)
    assertTrue(individual.fighters.getValue("two").active)
    shared.death("two", null)
    assertEquals(setOf("blue"), shared.winners())
  }

  @Test
  fun `zero lives means elimination on first death and friendly kills do not score`() {
    val rules = MatchRules(Goal.TeamPlayerLives, 0)
    rules.add("one", "red")
    rules.add("two", "blue")
    rules.death("one", null)
    assertEquals(setOf("blue"), rules.winners())
    val kills = MatchRules(Goal.TeamDeathMatch, 3)
    kills.add("one", "red")
    kills.add("two", "red")
    kills.add("three", "blue")
    kills.death("two", "one")
    assertEquals(0, kills.fighters.getValue("one").kills)
    assertNull(kills.winners())
  }

  @Test
  fun `timed match scores and ties preserve all winners`() {
    val rules = MatchRules(Goal.PlayerDeathMatch, 20)
    rules.add("one", "free")
    rules.add("two", "free")
    assertEquals(emptySet(), rules.winners(true))
    rules.death("two", "one")
    assertEquals(setOf("one"), rules.winners(true))
  }

  @Test
  fun `bets round half up only after multiplying by the decimal factor`() {
    assertEquals(60L, betPayout(10, 20, 60, BigDecimal("2")))
    assertEquals(30L, betPayout(10, 20, 60, BigDecimal.ONE))
    assertEquals(3L, betPayout(1, 3, 10, BigDecimal.ONE))
    assertEquals(2L, betPayout(1, 2, 3, BigDecimal.ONE))
    assertEquals(2L, betPayout(1, 2, 3, BigDecimal("1.4")))
    assertEquals(3L, betPayout(1, 3, 7, BigDecimal("1.4")))
    assertEquals(4L, betPayout(1, 2, 5, BigDecimal("1.4")))
    assertEquals(0L, betPayout(10, 20, 60, BigDecimal.ZERO))
    assertEquals(
        Long.MAX_VALUE,
        betPayout(Long.MAX_VALUE, Long.MAX_VALUE, Long.MAX_VALUE, BigDecimal.ONE),
    )
  }

  @Test
  fun `bets reject overflow and invalid inputs`() {
    assertFailsWith<ArithmeticException> { betPayout(1, 1, Long.MAX_VALUE, BigDecimal("1.4")) }
    assertFailsWith<IllegalArgumentException> { betPayout(-1, 3, 10, BigDecimal.ONE) }
    assertFailsWith<IllegalArgumentException> { betPayout(1, 0, 10, BigDecimal.ONE) }
    assertFailsWith<IllegalArgumentException> { betPayout(1, 3, 10, BigDecimal("-1")) }
    assertFailsWith<IllegalArgumentException> { betPayout(4, 3, 10, BigDecimal.ONE) }
    assertFailsWith<IllegalArgumentException> { betPayout(1, 3, 2, BigDecimal.ONE) }
    assertFailsWith<IllegalArgumentException> { betPayout(0, 1, -1, BigDecimal.ONE) }
  }

  @Test
  fun `auto classes support documented per team syntax`() {
    assertEquals("Archer", autoClass("red:Archer;blue:Guard", "red"))
    assertEquals("Guard", autoClass("red:Archer;blue:Guard", "blue"))
    assertEquals("Example", autoClass("Example", "free"))
  }

  @Test
  fun `suicide scoring awards other sides rather than reducing the victim score`() {
    val team = MatchRules(Goal.TeamDeathMatch, 1, true)
    team.add("one", "red")
    team.add("two", "blue")
    team.death("one", null)
    assertEquals(setOf("blue"), team.winners())
    val individual = MatchRules(Goal.PlayerDeathMatch, 1, true)
    individual.add("one", "free")
    individual.add("two", "free")
    individual.death("one", null)
    assertEquals(setOf("two"), individual.winners())
  }

  @Test
  fun `ready ratio checks classes teams and automatic lounge separately`() {
    fun check(
        members: List<Pair<String, Boolean>>,
        kits: Boolean = true,
        auto: Boolean = false,
        each: Boolean = false,
    ) = readyToStart(true, members, kits, 2, auto, each, true, 0.5)
    assertFalse(check(listOf("red" to true)))
    assertFalse(check(listOf("red" to true, "red" to true)))
    assertFalse(check(listOf("red" to true, "blue" to false)))
    assertTrue(check(listOf("red" to true, "blue" to true, "red" to false)))
    assertFalse(check(listOf("red" to true, "blue" to true, "red" to false), each = true))
    assertFalse(check(listOf("red" to true, "blue" to true), kits = false))
    assertTrue(check(listOf("red" to false, "blue" to false), auto = true))
  }

  @Test
  fun `standard lounge joins during a running match still route through lounge`() {
    assertFalse(autoReadyJoin(battlefieldJoin = false, standardLounge = true, quickLounge = false))
    assertEquals(
        "lounge",
        joinSpawnKind(
            "running",
            battlefieldJoin = false,
            standardLounge = true,
            quickLounge = false,
        ),
    )
    assertFalse(autoReadyJoin(battlefieldJoin = true, standardLounge = true, quickLounge = false))
    assertEquals(
        "lounge",
        joinSpawnKind(
            "running",
            battlefieldJoin = true,
            standardLounge = true,
            quickLounge = false,
        ),
    )
    assertTrue(autoReadyJoin(battlefieldJoin = false, standardLounge = false, quickLounge = true))
    assertEquals(
        "lounge",
        joinSpawnKind(
            "waiting",
            battlefieldJoin = false,
            standardLounge = false,
            quickLounge = true,
        ),
    )
    assertEquals(
        "fight",
        joinSpawnKind(
            "running",
            battlefieldJoin = false,
            standardLounge = false,
            quickLounge = true,
        ),
    )
    assertTrue(autoReadyJoin(battlefieldJoin = true, standardLounge = false, quickLounge = false))
    assertEquals(
        "fight",
        joinSpawnKind(
            "waiting",
            battlefieldJoin = true,
            standardLounge = false,
            quickLounge = false,
        ),
    )
    assertEquals(
        "fight",
        joinSpawnKind(
            "running",
            battlefieldJoin = true,
            standardLounge = false,
            quickLounge = false,
        ),
    )
  }

  @Test
  fun `metadata conversion preserves modifiers names lore and custom data without changing input`() {
    val modifiers = listOf(mapOf("amount" to 1.5, "operation" to 0, "key" to "example:fictional"))
    val input =
        mapOf(
            "attribute-modifiers" to mapOf("GENERIC_ATTACK_DAMAGE" to modifiers),
            "enchants" to mapOf("DAMAGE_ALL" to 2),
            "display-name" to "fictional",
            "PublicBukkitValues" to mapOf("example:key" to "value"),
        )
    val result = normalizeMetadata(input)
    assertEquals(mapOf("minecraft:attack_damage" to modifiers), result["attribute-modifiers"])
    assertEquals(mapOf("minecraft:sharpness" to 2), result["enchants"])
    assertEquals(input["display-name"], result["display-name"])
    assertEquals(input["PublicBukkitValues"], result["PublicBukkitValues"])
    assertEquals(mapOf("DAMAGE_ALL" to 2), input["enchants"])
  }

  @Test
  fun `legacy item identifiers become current registry keys`() {
    assertEquals("minecraft:power", enchantKey("ARROW_DAMAGE"))
    assertEquals("minecraft:sharpness", enchantKey("minecraft:sharpness"))
    assertEquals("minecraft:attack_speed", attributeKey("GENERIC_ATTACK_SPEED"))
    assertEquals("minecraft:jump_strength", attributeKey("minecraft:jump_strength"))
  }

  @Test
  fun `spawn keys match only exact name or numeric suffixes`() {
    assertTrue(isSpawnKeyFor("red_fight", "red_fight"))
    assertTrue(isSpawnKeyFor("red_fight1", "red_fight"))
    assertTrue(isSpawnKeyFor("red_fight12", "red_fight"))
    assertFalse(isSpawnKeyFor("red_fight_extra", "red_fight"))
    assertFalse(isSpawnKeyFor("red_fightA", "red_fight"))
    assertFalse(isSpawnKeyFor("blue_fight1", "red_fight"))
  }

  @Test
  fun `aftermatch time parses valid non-negative integers and rejects invalid values`() {
    assertEquals(120, parseAfterMatchTime("time:120"))
    assertEquals(0, parseAfterMatchTime("TIME: 0"))
    assertNull(parseAfterMatchTime(""))
    assertNull(parseAfterMatchTime("time:abc"))
    assertNull(parseAfterMatchTime("time:-5"))
    assertNull(parseAfterMatchTime("lives:3"))
  }

  @Test
  fun `win reward eligibility counts total match fighters and elapsed time`() {
    assertTrue(
        winRewardEligible(fighterCount = 2, elapsedSeconds = 30, minPlayers = 2, minPlayTime = 30)
    )
    assertFalse(
        winRewardEligible(fighterCount = 1, elapsedSeconds = 30, minPlayers = 2, minPlayTime = 30)
    )
    assertFalse(
        winRewardEligible(fighterCount = 2, elapsedSeconds = 29, minPlayers = 2, minPlayTime = 30)
    )
  }

  @Test
  fun `durable writer replaces file and leaves previous version on failure`(@TempDir folder: File) {
    val file = File(folder, "journal")
    durableWrite(file, "original".toByteArray())
    durableWrite(file, "replacement".toByteArray())
    assertEquals("replacement", file.readText())
    assertFalse(File(folder, "journal.tmp").exists())
    File(folder, "journal.tmp").mkdir()
    assertFails { durableWrite(file, "lost".toByteArray()) }
    assertEquals("replacement", file.readText())
  }
}
