package icu.oyasai.games.bar.config

import icu.oyasai.games.bar.model.AlcoholType
import java.io.InputStreamReader
import java.io.StringReader
import org.bukkit.configuration.file.YamlConfiguration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test

class BarSettingsTest {

  private fun load(yaml: String) =
      BarSettings.load(YamlConfiguration.loadConfiguration(StringReader(yaml)))

  @Test
  fun emptyConfigUsesDefaults() {
    val settings = load("")
    assertEquals(64L, settings.decayIntervalSeconds)
    assertEquals(1.0, settings.decayAmount)
    assertEquals(10_000L, settings.whiteWarningDurationMs)
    assertEquals(0.20, settings.deathChance)
    assertEquals(0.01, settings.moneyDropRate)
    assertEquals(false, settings.splashAffectsMobs)
    assertEquals(true, settings.defaultParticipation)
    AlcoholType.entries.forEach { assertEquals(it.price, settings.price(it)) }
  }

  @Test
  fun valuesAreReadFromConfig() {
    val settings =
        load(
            """
            blackout:
              white-warning-seconds: 2.5
            respawn-teleport:
              death-chance: 0.5
            economy:
              prices:
                beer: 250
            """
                .trimIndent()
        )
    assertEquals(2_500L, settings.whiteWarningDurationMs)
    assertEquals(0.5, settings.deathChance)
    assertEquals(250L, settings.price(AlcoholType.BEER))
    assertEquals(AlcoholType.WINE.price, settings.price(AlcoholType.WINE))
  }

  @Test
  fun invalidValuesAreCorrected() {
    val settings =
        load(
            """
            blackout:
              white-warning-seconds: -3
            economy:
              drop-rate: 5.0
              prices:
                beer: -100
            """
                .trimIndent()
        )
    assertEquals(0L, settings.whiteWarningDurationMs)
    assertEquals(1.0, settings.moneyDropRate)
    assertEquals(0L, settings.price(AlcoholType.BEER))
  }

  @Test
  fun mobEffectCanBeTurnedBackOn() {
    assertEquals(true, load("splash:\n  affect-mobs: true\n").splashAffectsMobs)
  }

  @Test
  fun participationDefaultCanBeChanged() {
    assertEquals(false, load("default-participation: false\n").defaultParticipation)
  }

  @Test
  fun disablingEconomyMakesDrinksFree() {
    val settings = load("economy:\n  enabled: false\n")
    AlcoholType.entries.forEach { assertEquals(0L, settings.price(it)) }
  }

  @Test
  fun bundledConfigMatchesDefaultPrices() {
    val stream = javaClass.classLoader.getResourceAsStream("config.yml")
    assertNotNull(stream, "config.yml が見つからない")
    val settings =
        BarSettings.load(
            YamlConfiguration.loadConfiguration(InputStreamReader(stream!!, Charsets.UTF_8))
                .getConfigurationSection("games.bar")!!
        )
    AlcoholType.entries.forEach {
      assertEquals(it.price, settings.price(it), "config.yml の ${it.id} の値段がドリンクの標準価格と違う")
    }
  }
}
