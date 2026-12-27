package icu.oyasai.citiesskymine.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.bukkit.Material

class MaterialLookupTest {
  @Test
  fun legacyNamesAreUnknownBeforeBlockChecksOrKeyAccess() {
    for (raw in listOf("legacy_stone", "LEGACY_STONE", "minecraft:legacy_stone", "legacy stone")) {
      assertNull(matchModernMaterial(raw)?.key, raw)
    }
  }

  @Test
  fun modernNamesKeepBukkitMatchingAndLeaveBlockChecksToTheCaller() {
    assertEquals(Material.STONE, matchModernMaterial("minecraft:StOnE"))
    assertEquals(Material.GRASS_BLOCK, matchModernMaterial("grass block"))
    assertEquals(Material.AIR, matchModernMaterial("air"))
    assertEquals(Material.STICK, matchModernMaterial("stick"))
    assertNull(matchModernMaterial("unknown_panel"))
  }
}
