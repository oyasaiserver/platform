package icu.oyasai.games.pvp

import java.io.File
import java.math.BigDecimal
import java.util.logging.Handler
import java.util.logging.LogRecord
import java.util.logging.Logger
import kotlin.test.*
import org.bukkit.configuration.file.YamlConfiguration
import org.junit.jupiter.api.io.TempDir

class PvpEconomyMigrationTest {
  private fun sample(folder: File, name: String): File =
      File(folder, "$name.yml").also {
        it.writeText(javaClass.getResource("/pvp/economy/$name.yml")!!.readText())
      }

  @Test
  fun `all four schemas migrate once with original backup and logs`(@TempDir folder: File) {
    for ((name, win) in
        mapOf(
            "structured-classic" to 3000L,
            "structured-sumo" to 100L,
            "flat-arena" to 0L,
            "flat-snipe" to 4000L,
        )) {
      val file = sample(folder, name)
      val original = file.readBytes()
      val messages = mutableListOf<String>()
      val logger =
          Logger.getAnonymousLogger().apply {
            useParentHandlers = false
            addHandler(
                object : Handler() {
                  override fun publish(record: LogRecord) {
                    messages += record.message
                  }

                  override fun flush() {}

                  override fun close() {}
                }
            )
          }
      val c = ArenaConfig.load(file, logger)
      assertTrue(c.has("Economy"))
      assertFalse(c.has("Vault"))
      assertFalse(c.has("Vaultre"))
      assertFalse(c.yaml.contains("modules.vault"))
      assertEquals(win, c.yaml.get("modules.economy.reward.win"))
      val backup = File(folder, "${file.name}.bak-pre-economy")
      assertContentEquals(original, backup.readBytes())
      assertEquals(1, messages.count { "移行した" in it })
      if (name.startsWith("flat")) {
        assertTrue(messages.any { "permfactors" in it })
        assertFalse(c.yaml.contains("modules.economy.reward.playerWin"))
        // Structured keys win over the older flat keys when both are present.
        assertEquals(if (name == "flat-arena") 60 else 5, c.int("modules.economy.bet.time"))
        assertEquals(0L, c.yaml.getLong("modules.economy.conditions.entryFee"))
        assertEquals(
            if (name == "flat-arena") 0L else 1000L,
            c.yaml.getLong("modules.economy.bet.minAmount"),
        )
      } else {
        assertEquals(BigDecimal("1.4"), c.betWinFactor)
        assertEquals(500L, c.yaml.get("modules.economy.bet.minAmount"))
        assertEquals(false, c.yaml.get("modules.economy.conditions.winFeePot"))
        assertEquals(0L, c.yaml.get("modules.economy.reward.score"))
      }
      val migrated = file.readBytes()
      val modified = file.lastModified()
      val count = messages.size
      ArenaConfig.load(file, logger)
      assertContentEquals(migrated, file.readBytes())
      assertEquals(modified, file.lastModified())
      assertContentEquals(original, backup.readBytes())
      assertEquals(count, messages.size)
    }
  }

  @Test
  fun `flat keys fill only items missing from the structured sections`(@TempDir folder: File) {
    val file = sample(folder, "flat-snipe")
    val y =
        YamlConfiguration().apply {
          load(file)
          set("modules.vault.conditions.entryFee", null)
          set("modules.vault.reward.win", null)
        }
    file.writeText(y.saveToString())
    val c = ArenaConfig.load(file)
    assertEquals(2000L, c.yaml.getLong("modules.economy.conditions.entryFee"))
    assertEquals(8000L, c.yaml.getLong("modules.economy.reward.win"))
    assertEquals(1000L, c.yaml.getLong("modules.economy.bet.minAmount"))
  }

  @Test
  fun `legacy import migrates only the staging copy`(@TempDir folder: File) {
    val source = File(folder, "legacy")
    val arenas = File(source, "arenas").apply { mkdirs() }
    val file = sample(arenas, "structured-sumo")
    val selected = File(arenas, "sumo.yml")
    file.renameTo(selected)
    val original = selected.readBytes()
    val destination = File(folder, "pvp")
    assertEquals(1, importLegacy(destination, source, Logger.getAnonymousLogger()))
    assertContentEquals(original, selected.readBytes())
    assertFalse(File(arenas, "sumo.yml.bak-pre-economy").exists())
    assertTrue(ArenaConfig.load(File(destination, "arenas/sumo.yml")).has("Economy"))
    assertContentEquals(original, File(destination, "arenas/sumo.yml.bak-pre-economy").readBytes())
  }

  @Test
  fun `fractional nonfinite negative and overflowing amounts leave files untouched`(
      @TempDir folder: File
  ) {
    for (key in
        listOf(
            "conditions.entryFee",
            "bet.minAmount",
            "bet.maxAmount",
            "reward.death",
            "reward.kill",
            "reward.score",
            "reward.win",
            "reward.winFactor",
        )) {
      for (amount in listOf("1.5", ".NaN", ".inf", "-1.0", "9223372036854775808")) {
        val file = sample(folder, "structured-classic")
        val y = YamlConfiguration().apply { load(file) }
        y.set(
            "modules.vault.$key",
            YamlConfiguration().apply { loadFromString("value: $amount") }.get("value"),
        )
        file.writeText(y.saveToString())
        val original = file.readBytes()
        val error = assertFailsWith<IllegalArgumentException> { ArenaConfig.load(file) }
        assertTrue(key in error.message.orEmpty(), error.message)
        assertContentEquals(original, file.readBytes())
        assertFalse(File(folder, "${file.name}.bak-pre-economy").exists())
      }
    }
  }

  @Test
  fun `flat amounts and overridden structured amounts are validated before saving`(
      @TempDir folder: File
  ) {
    for (key in
        listOf(
            "entryfee",
            "killreward",
            "winreward",
            "minbet",
            "maxbet",
            "winFactor",
            "reward.win",
        )) {
      val file = sample(folder, "flat-snipe")
      val y =
          YamlConfiguration().apply {
            load(file)
            set("modules.vault.$key", 0.5)
          }
      file.writeText(y.saveToString())
      val original = file.readBytes()
      val error = assertFailsWith<IllegalArgumentException> { ArenaConfig.load(file) }
      assertTrue("modules.vault.$key" in error.message.orEmpty())
      assertContentEquals(original, file.readBytes())
      assertFalse(File(folder, "${file.name}.bak-pre-economy").exists())
    }
  }

  @Test
  fun `backup failure does not replace original file`(@TempDir folder: File) {
    val file = sample(folder, "structured-sumo")
    val original = file.readBytes()
    File(folder, "${file.name}.bak-pre-economy").mkdir()
    assertFails { ArenaConfig.load(file) }
    assertContentEquals(original, file.readBytes())
  }

  @Test
  fun `existing backup is preserved and conflicting or invalid arenas are not saved`(
      @TempDir folder: File
  ) {
    val file = sample(folder, "flat-snipe")
    val backup = File(folder, "${file.name}.bak-pre-economy").apply { writeText("first original") }
    ArenaConfig.load(file)
    assertEquals("first original", backup.readText())
    for (extra in listOf("modules.economy.reward.win" to 1, "general.goal" to "invalid")) {
      sample(folder, "flat-snipe")
      val y =
          YamlConfiguration().apply {
            load(file)
            set(extra.first, extra.second)
          }
      file.writeText(y.saveToString())
      val original = file.readBytes()
      assertFails { ArenaConfig.load(file) }
      assertContentEquals(original, file.readBytes())
    }
  }
}
