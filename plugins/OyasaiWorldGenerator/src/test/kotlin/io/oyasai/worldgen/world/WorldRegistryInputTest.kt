package io.oyasai.worldgen.world

import io.oyasai.worldgen.config.loadRegistry
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.bukkit.NamespacedKey
import org.bukkit.configuration.InvalidConfigurationException
import org.junit.jupiter.api.io.TempDir

class WorldRegistryInputTest {
  @TempDir lateinit var root: Path

  @Test
  fun namespaceAndSubdirectoriesRemainDistinctWithoutCreatingFolders() {
    val key = assertNotNull(NamespacedKey.fromString("city:rail/east.v2"))
    val target = normalWorldFolder(root.resolve("level/."), key)
    assertEquals(root.resolve("level/dimensions/city/rail/east.v2").toFile(), target)
    assertEquals(
        root.resolve("level/dimensions/minecraft/rail/east.v2").toFile(),
        normalWorldFolder(root.resolve("level"), NamespacedKey.minecraft("rail/east.v2")),
    )
    assertFalse(Files.exists(root.resolve("level")))
  }

  @Test
  fun aKeyResolvingOutsideTheDimensionsDirectoryIsRejected() {
    val key = NamespacedKey.minecraft("../../sibling")
    assertNull(normalWorldFolder(root, key))
    assertFalse(Files.exists(root.resolve("sibling")))
  }

  @Test
  fun legacyLocationMarkersAreIgnoredWithoutSplittingNamesAtDots() {
    val file = root.resolve("worlds.yml").toFile()
    val source =
        """
        city.test:
          spawn:
            ==: UnavailableLocation
            world: city.test
            x: -4.5
          alias: "==: literal"
        city:
          alias: other
        """
            .trimIndent()
    file.writeText(source)
    val config = loadRegistry(file)
    assertEquals(setOf("city.test", "city"), config.getKeys(false))
    val dotted = assertNotNull(config.getConfigurationSection("city.test"))
    assertEquals("==: literal", dotted.getString("alias"))
    val spawn = assertNotNull(dotted.getConfigurationSection("spawn"))
    assertEquals(setOf("world", "x"), spawn.getKeys(false))
    assertEquals("city.test", spawn.getString("world"))
    assertEquals(-4.5, spawn.getDouble("x"))
    assertEquals(source, file.readText())
  }

  @Test
  fun malformedRegistryIsReportedWithoutReplacingTheOriginalWithDefaults() {
    val file = root.resolve("bad.yml").toFile()
    val broken = "world: [1, 2"
    file.writeText(broken)
    assertFailsWith<InvalidConfigurationException> { loadRegistry(file) }
    assertEquals(broken, file.readText())
  }

  @Test
  fun successiveReadsOfOneFileDoNotShareWorldEntries() {
    val file = root.resolve("worlds.yml").toFile()
    file.writeText("original: {enabled: true}")
    val original = loadRegistry(file)
    file.writeText("replacement: {enabled: false}")
    val replacement = loadRegistry(file)
    assertEquals(setOf("original"), original.getKeys(false))
    assertEquals(setOf("replacement"), replacement.getKeys(false))
  }
}
