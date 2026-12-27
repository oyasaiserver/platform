package io.oyasai.worldgen.config

import io.oyasai.worldgen.height.HeightSpec
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.bukkit.GameMode
import org.bukkit.configuration.file.YamlConfiguration

class HeightWorldConfigTest {
  private val logger = Logger.getAnonymousLogger().apply { level = Level.OFF }

  private fun load(text: String): OwgConfig {
    val yaml = YamlConfiguration()
    yaml.loadFromString(text.trimIndent())
    return OwgConfig.load(yaml, logger)
  }

  private fun single(declaration: String): OwgWorldConfig {
    val result = load("worlds:\n  site: {$declaration}")
    assertEquals(emptyList(), result.validationErrors)
    return result.worlds.getValue("site")
  }

  private fun rejects(declaration: String, reason: String) {
    val result = load("worlds:\n  site: {$declaration}")
    assertTrue(result.worlds.isEmpty(), declaration)
    assertEquals(setOf("site"), result.configuredWorldNames)
    assertTrue(
        result.validationErrors.single().startsWith("site: $reason"),
        result.validationErrors.toString(),
    )
  }

  @Test
  fun missingOrScalarWorldsSectionKeepsTheGlobalSwitches() {
    for (suffix in listOf("", "worlds: broken")) {
      val result = load("self-test: false\nclear-force-loaded-chunks: true\n$suffix")
      assertFalse(result.selfTest)
      assertTrue(result.clearForceLoadedChunks)
      assertTrue(result.worlds.isEmpty() && result.configuredWorldNames.isEmpty())
      assertEquals(listOf("'worlds' section is missing"), result.validationErrors)
    }
  }

  @Test
  fun aBrokenWorldDoesNotDiscardItsNeighborsAndDiagnosticsAreSortedByName() {
    val result =
        load(
            """
        worlds:
          zulu: {height: 48, generator: Absent}
          upper: {height: 32, min-y: 16, generator: ' FLAT ', allow-flight: true}
          scalar: 42
          'bad name': {height: 48}
          a_1-B: {height: 48, min-y: -48, generator: ' VOID-End ', gamemode: Spectator}
        """
        )
    assertEquals(listOf("a_1-B", "upper"), result.worlds.keys.toList())
    assertEquals(setOf("a_1-B", "upper", "zulu", "scalar", "bad name"), result.configuredWorldNames)
    assertEquals(
        listOf(
            "bad name: unsafe world name",
            "scalar: expected a configuration section",
            "zulu: unsupported generator 'absent'",
        ),
        result.validationErrors,
    )
    assertEquals(
        OwgWorldConfig("upper", OwgWorldKind.FLAT, HeightSpec(16, 32, 32), 16, null, true),
        result.worlds.getValue("upper"),
    )
    assertEquals(
        OwgWorldConfig(
            "a_1-B",
            OwgWorldKind.VOID_END,
            HeightSpec(-48, 48, 48),
            -48,
            GameMode.SPECTATOR,
            false,
        ),
        result.worlds.getValue("a_1-B"),
    )
  }

  @Test
  fun namesUseTheConfiguredAsciiAlphabet() {
    for (value in listOf("a", "Town-07", "A_b.3")) assertTrue(OwgConfig.isSafeWorldName(value))
    for (value in listOf("", " town", "日本語", "a:b", "a b", "a/b")) assertFalse(
        OwgConfig.isSafeWorldName(value)
    )
  }

  @Test
  fun missingAndNonNumericHeightCannotBecomeAUsableDimension() {
    for (input in listOf("min-y: 16", "height: '32'", "height: [16]", "height: 0", "height: -16")) {
      rejects(input, "height must be positive")
    }
  }

  @Test
  fun bothDimensionEndpointsCanReachTheSupportedLimits() {
    val site = single("min-y: -2032, height: 4064, logical-height: 256, spawn-y: 2031")
    assertEquals(HeightSpec(-2032, 4064, 256), site.heightSpec)
    assertEquals(2031, site.spawnY)
    assertEquals(-2032, site.withProperty("spawn-y", "-2032").spawnY)
  }

  @Test
  fun minimumAndPhysicalHeightMustStartOnSectionBoundaries() {
    for (min in listOf(-65, -63, 1, 15)) rejects(
        "min-y: $min, height: 32",
        "min-y must be a multiple of 16",
    )
    for (height in listOf(1, 15, 17, 33)) rejects(
        "min-y: -16, height: $height",
        "height must be a multiple of 16",
    )
    assertEquals(HeightSpec(-16, 16, 16), single("min-y: -16, height: 16").heightSpec)
  }

  @Test
  fun limitsCheckTheEntireDimensionIncludingTheBottom() {
    rejects("min-y: -2048, height: 32", "min-y must be >= -2032")
    rejects("min-y: -2080, height: 16", "max height is below")
    rejects("min-y: 2016, height: 32", "min-y + height must be <= 2032")
    assertEquals(2016, single("min-y: 2016, height: 16").spawnY)
  }

  @Test
  fun anOverflowingSumIsRejectedWithItsActualUpperBound() {
    rejects("min-y: 64, height: 2147483632", "min-y + height must be <= 2032 (was 2147483696)")
  }

  @Test
  fun logicalHeightMayBeShorterThanASectionButCannotExceedPhysicalHeight() {
    for (logical in listOf(1, 15, 32)) {
      val spec = single("height: 32, logical-height: $logical, spawn-y: 31").heightSpec
      assertEquals(HeightSpec(0, 32, logical), spec)
    }
    for (logical in listOf(-1, 0)) rejects(
        "height: 32, logical-height: $logical",
        "logical-height must be positive",
    )
    rejects("height: 32, logical-height: 33", "logical-height must be <= height")
  }

  @Test
  fun spawnUsesTheSameHalfOpenHeightRangeInYamlAndRuntimeEdits() {
    val fields = "min-y: -64, height: 96"
    val original = single(fields)
    for (y in listOf(-64, -1, 0, 31)) {
      assertEquals(single("$fields, spawn-y: $y"), original.withProperty("spawn-y", y.toString()))
    }
    for (y in listOf(-65, 32)) {
      rejects("$fields, spawn-y: $y", "spawn-y $y is outside [-64, 32)")
      assertFailsWith<IllegalArgumentException> { original.withProperty("spawn-y", y.toString()) }
    }
    for (bad in listOf("31.0", "", "2147483648")) {
      assertFailsWith<IllegalArgumentException> { original.withProperty("spawn-y", bad) }
    }
    assertEquals(-64, original.spawnY)
  }

  @Test
  fun changingFlightPreservesWorldIdentityAndRequiresAnExplicitBoolean() {
    val original = single("height: 80, spawn-y: 70, gamemode: Creative")
    assertFalse(original.allowFlight)
    val enabled = original.withProperty("allow-flight", "TrUe")
    assertEquals(original.copy(allowFlight = true), enabled)
    assertEquals(original, enabled.withProperty("allow-flight", "FALSE"))
    for (bad in listOf("yes", "1", "allow", "")) {
      assertFailsWith<IllegalArgumentException> { original.withProperty("allow-flight", bad) }
    }
    assertFailsWith<IllegalArgumentException> { original.withProperty("flight", "true") }
  }

  @Test
  fun reloadingAChangedDeclarationReplacesNamesAndErrorsOnlyForTheNewSnapshot() {
    val yaml = YamlConfiguration()
    yaml.loadFromString("worlds:\n  old: {height: 16}\n  new: {height: 0}")
    val first = OwgConfig.load(yaml, logger)
    yaml.set("worlds.old", null)
    yaml.set("worlds.new.height", 64)
    val second = OwgConfig.load(yaml, logger)
    assertEquals(setOf("new"), second.worlds.keys)
    assertEquals(setOf("new"), second.configuredWorldNames)
    assertTrue(second.validationErrors.isEmpty())
    assertEquals(setOf("old"), first.worlds.keys)
    assertEquals(setOf("old", "new"), first.configuredWorldNames)
    assertEquals(listOf("new: height must be positive"), first.validationErrors)
  }
}
