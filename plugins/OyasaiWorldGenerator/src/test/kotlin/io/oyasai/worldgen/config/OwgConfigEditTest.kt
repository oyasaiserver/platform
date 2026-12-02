package io.oyasai.worldgen.config

import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import org.bukkit.GameMode
import org.bukkit.configuration.file.YamlConfiguration

class OwgConfigEditTest {
  @Test
  fun rejectsHeightAndGeneratorChanges() {
    val world = OwgConfig.defaultWorld("exhibit", OwgWorldKind.FLAT)
    for (property in listOf("min-y", "height", "logical-height", "generator")) {
      val error = assertFailsWith<IllegalArgumentException> { world.withProperty(property, "16") }
      assertEquals("SSH で config.yml を編集して完全再起動してください", error.message)
    }
    assertFailsWith<IllegalArgumentException> { world.withProperty("spawn-y", "2032") }
    assertEquals(2031, world.withProperty("spawn-y", "2031").spawnY)
  }

  @Test
  fun newWorldsKeepThePlayersGameModeUntilOneIsSet() {
    val world = OwgConfig.defaultWorld("exhibit", OwgWorldKind.FLAT)
    assertNull(world.gameMode)
    val creative = world.withProperty("gamemode", "Creative")
    assertEquals(GameMode.CREATIVE, creative.gameMode)
    assertNull(creative.withProperty("gamemode", "none").gameMode)
    assertFailsWith<IllegalArgumentException> { world.withProperty("gamemode", "fly") }
  }

  @Test
  fun configWithoutGameModeDoesNotFixOne() {
    val config =
        YamlConfiguration().apply {
          for (name in listOf("plain", "fixed", "broken")) {
            set("worlds.$name.generator", "flat")
            set("worlds.$name.min-y", 0)
            set("worlds.$name.height", 2032)
            set("worlds.$name.logical-height", 256)
            set("worlds.$name.spawn-y", 64)
          }
          set("worlds.fixed.gamemode", "adventure")
          set("worlds.broken.gamemode", "fly")
        }
    val loaded = OwgConfig.load(config, Logger.getLogger(javaClass.name))
    assertNull(loaded.worlds.getValue("plain").gameMode)
    assertEquals(GameMode.ADVENTURE, loaded.worlds.getValue("fixed").gameMode)
    assertEquals(setOf("plain", "fixed"), loaded.worlds.keys)
    assertEquals(listOf("broken: unknown gamemode 'fly'"), loaded.validationErrors)
  }
}
