package io.oyasai.worldgen.world

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.bukkit.NamespacedKey
import org.bukkit.WorldType

class GenerationInputsTest {
  private fun world() = NormalWorld("town", NamespacedKey.minecraft("town"))

  private fun create(vararg args: String): NormalWorld =
      world().apply { parseWorldOptions(this, args.toList(), create = true) }

  @Test
  fun spawnCoordinatesPadOnlyMissingAngles() {
    val xyz = listOf("-1.25", "64", "1e3")
    assertEquals(listOf(-1.25, 64.0, 1000.0, 0.0, 0.0), parseSpawn(xyz))
    assertEquals(listOf(-1.25, 64.0, 1000.0, 45.0, 0.0), parseSpawn(xyz + "45"))
    assertEquals(listOf(-1.25, 64.0, 1000.0, 45.0, -30.0), parseSpawn(xyz + listOf("45", "-30")))
    for (size in listOf(0, 1, 2, 6)) {
      assertFailsWith<IllegalArgumentException> { parseSpawn(List(size) { "0" }) }
    }
  }

  @Test
  fun eachCoordinateAcceptsItsLimitsButNotOneStepBeyond() {
    for (axis in 0..2) {
      val values = mutableListOf("1", "2", "3")
      for (limit in listOf(-30_000_000, 30_000_000)) {
        values[axis] = limit.toString()
        assertEquals(limit.toDouble(), parseSpawn(values)[axis])
      }
      for (invalid in listOf("-30000000.01", "30000000.01")) {
        values[axis] = invalid
        assertFailsWith<IllegalArgumentException> { parseSpawn(values) }
      }
    }
  }

  @Test
  fun invalidTokensAreRejectedInEverySpawnField() {
    for (index in 0..4) for (token in listOf("NaN", "Infinity", "-Infinity", "", "west")) {
      val args = MutableList(5) { "0" }
      args[index] = token
      assertFailsWith<IllegalArgumentException>("field $index: $token") { parseSpawn(args) }
    }
  }

  @Test
  fun anglesMustRemainFiniteAfterNarrowingToFloat() {
    val xyz = listOf("0", "0", "0")
    assertEquals(1e32, parseSpawn(xyz + "1e32")[3])
    for (angles in listOf(listOf("1e39"), listOf("0", "-1e39"))) {
      assertFailsWith<IllegalArgumentException> { parseSpawn(xyz + angles) }
    }
  }

  @Test
  fun forcedSpawnAllowsBareCoordinatesOrBothAngles() {
    val option = "--force-spawn-position"
    assertEquals(listOf(2.0, 3.0, -4.0, 0.0, 0.0), create(option, "2,3,-4").spawn)
    for (bad in listOf("1,2", "1,2,3,4", "1,2,3:4", "1,2,3:4:5:6", "1,2,3::2", "1,2,3:4:")) {
      assertFailsWith<IllegalArgumentException>(bad) { create(option, bad) }
    }
  }

  @Test
  fun signedSeedsKeepTheFullLongRangeAndTextSeedsPreserveWordBreaks() {
    for (n in listOf(Long.MIN_VALUE, 0L, Long.MAX_VALUE)) {
      assertEquals(n, create("--seed", n.toString()).generation.seed)
    }
    // Java's string hash for "a b" is 94,307.
    assertEquals(94_307L, create("--seed", "a", "b").generation.seed)
    assertEquals(create("--seed", "a b").generation, create("--seed", "a", "b").generation)
  }

  @Test
  fun propertiesKeepEmbeddedEqualsAndNormalizeNamesAndWhitespace() {
    val entry = create("--properties", "Alias= North", "Gate=3 , PVP = false , Scale=2.5")
    assertEquals("North Gate=3", entry.alias)
    assertFalse(entry.pvp)
    assertEquals(2.5, entry.scale)
    val cleared = create("--properties", "alias=Town,player-limit=0,portal-form=END")
    assertEquals("", cleared.alias)
    assertEquals(0, cleared.playerLimit)
    assertEquals("end", cleared.portalForm)
  }

  @Test
  fun invalidPropertyValuesDoNotSilentlyBecomeDefaults() {
    for (bad in
        listOf(
            "scale=NaN",
            "scale=Infinity",
            "scale=0",
            "scale=-1",
            "player-limit=-2",
            "player-limit=2147483648",
            "pvp=yes",
            "portal-form=overworld",
            "name",
            "unrecognized=1",
        )) {
      assertFailsWith<IllegalArgumentException>(bad) { create("--properties", bad) }
    }
  }

  @Test
  fun duplicateValueAndFlagOptionsAreBothRejected() {
    for (args in
        listOf(
            listOf("--seed", "8", "--seed", "9"),
            listOf("--generate-bonus-chest", "--generate-bonus-chest"),
            listOf("--generator", "flat", "--generator", "other"),
            listOf("--no-structures", "--world-type", "FLAT", "--no-structures"),
        )) {
      val error =
          assertFailsWith<IllegalArgumentException> { parseWorldOptions(world(), args, true) }
      assertTrue(error.message.orEmpty().contains("重複"))
    }
  }

  @Test
  fun valuedOptionsNeverConsumeTheFollowingFlagAsTheirArgument() {
    for (option in
        listOf(
            "--generator",
            "--generator-settings",
            "--biome",
            "--world-type",
            "--seed",
            "--force-spawn-position",
            "--properties",
        )) {
      for (suffix in listOf(emptyList(), listOf("--no-structures"))) {
        val error =
            assertFailsWith<IllegalArgumentException> {
              parseWorldOptions(world(), listOf(option) + suffix, true)
            }
        assertTrue(error.message.orEmpty().startsWith(option))
      }
    }
  }

  @Test
  fun generatorSettingsRequireAnObjectAndPreserveTheJoinedSource() {
    for (bad in listOf("[]", "true", "3", "\"text\"", "{\"unclosed\":")) {
      assertFailsWith<IllegalArgumentException>(bad) { create("--generator-settings", bad) }
    }
    val plan = create("--generator-settings", "{\"layers\":", "[1,", "2]}", "--world-type", "Flat")
    assertEquals("{\"layers\": [1, 2]}", plan.generation.settings)
    assertEquals(WorldType.FLAT, plan.generation.type)
    assertFailsWith<IllegalArgumentException> { create("--world-type", "unknown") }
  }

  @Test
  fun importingAWorldRetainsGenerationChoicesNotOverriddenByTheImport() {
    val world = world()
    val before = WorldGeneration(WorldType.FLAT, 170L, structures = false, settings = "{}")
    world.generation = before
    parseWorldOptions(
        world,
        listOf(
            "--generator",
            "City",
            "Grid",
            "--no-adjust-spawn",
            "--generator-settings",
            "{\"size\":16}",
        ),
        create = false,
    )
    assertEquals(before.copy(settings = "{\"size\":16}"), world.generation)
    assertEquals("City Grid", world.generator)
    assertFalse(world.adjustSpawn)
    for (flag in
        listOf(
            "--no-structures",
            "--generate-bonus-chest",
            "--world-type",
            "--properties",
            "--force-spawn-position",
        )) {
      val error =
          assertFailsWith<IllegalArgumentException> {
            parseWorldOptions(
                NormalWorld("empty", NamespacedKey.minecraft("empty")),
                listOf(flag),
                false,
            )
          }
      assertTrue(error.message.orEmpty().contains("不明なオプション"))
    }
  }
}
