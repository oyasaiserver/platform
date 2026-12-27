package icu.oyasai.citiesskymine.facade

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import org.bukkit.Material

class FacadePaletteTest {
  @Test
  fun paletteNamesSelectTheExpectedWallRegardlessOfCase() {
    for ((name, wall) in
        mapOf(
            "CREAM" to Material.SMOOTH_SANDSTONE,
            "Grey" to Material.SMOOTH_QUARTZ,
            "bRoWn" to Material.SMOOTH_RED_SANDSTONE,
            "red" to Material.RED_TERRACOTTA,
        )) {
      assertEquals(wall, FacadePalette.from(name).mats().wall, name)
    }
  }

  @Test
  fun missingOrUnknownPaletteFallsBackToTheWholeCreamScheme() {
    for (name in listOf("", "gray", "redstone", " red ")) {
      assertEquals(FacadePalette.CREAM.mats(), FacadePalette.from(name).mats(), name)
    }
  }

  @Test
  fun onlyGreyUsesThePrismarineRoofWhileGlazingAndRailsStayNeutral() {
    for (palette in FacadePalette.entries) {
      val materials = palette.mats()
      val roof =
          if (palette == FacadePalette.GREY) Material.DARK_PRISMARINE to Material.PRISMARINE_BRICKS
          else Material.GRAY_CONCRETE to Material.LIGHT_GRAY_CONCRETE
      assertEquals(roof, materials.roofDark to materials.roofLight)
      assertEquals(Material.GLASS, materials.glass)
      assertEquals(Material.IRON_BARS, materials.rail)
      assertNotEquals(materials.wall, materials.ground)
      assertNotEquals(materials.pilaster, materials.trim)
    }
  }
}
