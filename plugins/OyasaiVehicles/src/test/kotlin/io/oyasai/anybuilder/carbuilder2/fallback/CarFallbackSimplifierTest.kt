package io.oyasai.anybuilder.carbuilder2.fallback

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CarFallbackSimplifierTest {
  @Test
  fun defaultModeIsCompactAndParseHandlesAllModes() {
    assertEquals(FallbackDisplayMode.COMPACT, CarFallbackSimplifier.mode)
    assertEquals(FallbackDisplayMode.FULL, FallbackDisplayMode.parse("full"))
    assertEquals(FallbackDisplayMode.COMPACT, FallbackDisplayMode.parse("COMPACT"))
    assertEquals(FallbackDisplayMode.LITE, FallbackDisplayMode.parse("lite"))
    assertEquals(null, FallbackDisplayMode.parse("unknown"))
  }

  @Test
  fun coarsenVoxelGridPreservesLampsGlassAndCutsBoxesUnderBudget() {
    // 24x16x48 synthetic curved vehicle shell with headlights, brake lights, winkers, and glass.
    val w = 24
    val h = 16
    val l = 48
    val palette =
        arrayOf(
            null,
            "minecraft:white_concrete",
            "minecraft:gray_concrete",
            "minecraft:light_gray_stained_glass",
            "minecraft:pearlescent_froglight",
            "minecraft:redstone_block",
            "minecraft:orange_terracotta",
        )
    val grid = IntArray(w * h * l)
    fun set(x: Int, y: Int, z: Int, pid: Int) {
      grid[(y * w + x) * l + z] = pid
    }
    for (y in 0 until h) {
      for (x in 0 until w) {
        for (z in 0 until l) {
          // Sloped hood/roof silhouette producing staircase boxes at stride=1
          val maxY =
              when {
                z < 12 -> 6 + z / 2
                z < 34 -> h - 1 - (if (x < 3 || x >= w - 3) 2 else 0)
                else -> 10 + (l - 1 - z) / 3
              }
          if (y <= maxY) {
            val pid =
                when {
                  y > 8 && z in 12..18 -> 3 // windshield glass
                  y in 3..5 && z == 0 && (x in 2..5 || x in w - 6..w - 3) -> 4 // headlights
                  y in 4..6 && z == l - 1 && (x in 2..5 || x in w - 6..w - 3) -> 5 // brake lights
                  y in 4..5 && z == 0 && (x in 0..1 || x in w - 2..w - 1) -> 6 // winkers
                  (x + z) % 3 == 0 -> 2
                  else -> 1
                }
            set(x, y, z, pid)
          }
        }
      }
    }

    val compact =
        CarFallbackSimplifier.coarsenVoxelGrid(
            w,
            h,
            l,
            grid,
            palette,
            fixWidth = 0.08,
            mode = FallbackDisplayMode.COMPACT,
        )
    val lite =
        CarFallbackSimplifier.coarsenVoxelGrid(
            w,
            h,
            l,
            grid,
            palette,
            fixWidth = 0.08,
            mode = FallbackDisplayMode.LITE,
        )

    assertTrue(compact.boxes.size <= FallbackDisplayMode.COMPACT.targetBodyBoxes)
    assertTrue(lite.boxes.size <= FallbackDisplayMode.LITE.targetBodyBoxes)
    assertTrue(lite.boxes.size <= compact.boxes.size)

    // Verify lamps and glass survived coarsening in both modes
    for (res in listOf(compact, lite)) {
      val usedPids = res.boxes.mapTo(HashSet()) { it.paletteId }
      assertTrue(3 in usedPids, "Glass should be preserved")
      assertTrue(4 in usedPids, "Headlight should be preserved")
      assertTrue(5 in usedPids, "Brake light should be preserved")
      assertTrue(6 in usedPids, "Winker should be preserved")
    }
  }
}

class ThinPanelTest {
  @Test
  fun oneVoxelWindowsAndSmallLampsSurviveSparsePanels() {
    val grid = IntArray(16 * 8 * 8)
    for (x in 0 until 16) for (y in 0 until 8) grid[(y * 16 + x) * 8] = if (x < 8) 1 else 2
    grid[0] = 3
    val result =
        CarFallbackSimplifier.coarsenVoxelGrid(
            16,
            8,
            8,
            grid,
            arrayOf(
                null,
                "minecraft:white_concrete",
                "minecraft:glass",
                "minecraft:redstone_block",
            ),
            0.05,
            FallbackDisplayMode.COMPACT,
        )
    assertEquals(setOf(1, 2, 3), result.boxes.map { it.paletteId }.toSet())
  }
}
