package io.oyasai.worldgen.world

import io.oyasai.worldgen.config.loadRegistry
import io.oyasai.worldgen.config.saveRegistry
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.bukkit.GameMode
import org.bukkit.NamespacedKey
import org.bukkit.WorldType
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.SpawnCategory

class WorldOptionsTest {
  @Test
  fun parsesCreateOptionsAndPreservesPitchYawOrder() {
    val world = NormalWorld("arena", NamespacedKey.minecraft("arena"))
    parseWorldOptions(
        world,
        listOf(
            "--no-structures",
            "--world-type",
            "flat",
            "--seed",
            "land",
            "--generator",
            "Example:land",
            "--generator-settings",
            "{\"test\":",
            "true}",
            "--generate-bonus-chest",
            "--no-adjust-spawn",
            "--force-spawn-position",
            "1.5,64,2:30:120",
            "--properties",
            "gamemode=creative,allow-flight=true,player-limit=3",
        ),
        create = true,
    )
    assertEquals(WorldType.FLAT, world.generation.type)
    assertFalse(world.generation.structures)
    assertEquals("land".hashCode().toLong(), world.generation.seed)
    assertEquals("Example:land", world.generator)
    assertEquals("{\"test\": true}", world.generation.settings)
    assertTrue(world.generation.bonusChest)
    assertFalse(world.adjustSpawn)
    assertEquals(listOf(1.5, 64.0, 2.0, 120.0, 30.0), world.spawn)
    assertEquals(GameMode.CREATIVE, world.gameMode)
    assertTrue(world.allowFlight)
    assertEquals(3, world.playerLimit)
  }

  @Test
  fun rejectsUnsupportedImportFlagsAndInvalidValues() {
    val world = NormalWorld("arena", NamespacedKey.minecraft("arena"))
    assertFailsWith<IllegalArgumentException> {
      parseWorldOptions(world, listOf("--seed", "5"), create = false)
    }
    assertFailsWith<IllegalArgumentException> {
      parseWorldOptions(world, listOf("--skip-folder-check"), create = false)
    }
    assertFailsWith<IllegalArgumentException> {
      parseWorldOptions(world, listOf("--generator-settings", "null"), create = true)
    }
    assertFailsWith<IllegalArgumentException> {
      parseWorldOptions(world, listOf("--force-spawn-position", "1,NaN,3"), create = true)
    }
  }

  @Test
  fun roundTripsWorldPropertiesAndDottedNames() {
    val file = Files.createTempFile("normal-worlds", ".yml").toFile()
    val original =
        NormalWorld(
            ".arena",
            NamespacedKey.minecraft(".arena"),
            generation =
                WorldGeneration(WorldType.FLAT, 42L, false, "{}", "minecraft:plains", true),
            gameMode = GameMode.ADVENTURE,
            autoHeal = false,
            hidden = true,
            portalForm = "nether",
            scale = 8.0,
            spawnCategories = mapOf(SpawnCategory.AXOLOTL to false),
            gameRules = mapOf("minecraft:keep_inventory" to "true"),
        )
    try {
      val yaml = YamlConfiguration().apply { options().pathSeparator('\u0000') }
      original.writeProperties(yaml.createSection(original.name))
      yaml.saveRegistry(file)
      assertFalse(file.resolveSibling("${file.name}.tmp").exists())
      val loaded = NormalWorld(original.name, original.key)
      loaded.readProperties(checkNotNull(loadRegistry(file).getConfigurationSection(original.name)))
      assertEquals(original, loaded)
    } finally {
      file.delete()
    }
  }

  @Test
  fun unsetGameModeIsNotWrittenAndNoneClearsIt() {
    val world = NormalWorld("plain", NamespacedKey.minecraft("plain"))
    assertNull(world.gameMode)
    val yaml = YamlConfiguration().apply { options().pathSeparator('\u0000') }
    val section = yaml.createSection(world.name)
    world.writeProperties(section)
    assertFalse(section.contains("gamemode"))

    world.setProperty("gamemode", "creative")
    assertEquals(GameMode.CREATIVE, world.gameMode)
    world.setProperty("gamemode", "none")
    assertNull(world.gameMode)
    assertFailsWith<IllegalArgumentException> { world.setProperty("gamemode", "fly") }
  }
}
