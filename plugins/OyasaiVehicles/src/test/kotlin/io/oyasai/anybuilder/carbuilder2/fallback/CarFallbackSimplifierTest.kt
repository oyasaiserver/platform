package io.oyasai.anybuilder.carbuilder2.fallback

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CarFallbackSimplifierTest {
  @Test
  fun openWindowsKeepBothSteppedEdgesAndIntermediateCeiling() {
    val w = 12
    val h = 10
    val l = 24
    val grid = IntArray(w * h * l)
    fun put(x: Int, y: Int, z: Int, id: Int) {
      grid[(y * w + x) * l + z] = id
    }
    put(1, 6, 0, 1)
    put(2, 7, 1, 2)
    put(10, 6, 23, 3)
    put(9, 7, 22, 4)
    put(6, 4, 12, 5)
    put(6, 1, 12, 6)
    val keep = BooleanArray(7)
    CarFallbackSimplifier.protectCabin(w, h, l, grid, BooleanArray(h) { it == 4 }, keep)
    assertEquals(listOf(1, 2, 3, 4, 5), (1..6).filter { keep[it] })
  }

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

class ExteriorColorTest {
  @Test
  fun windowedShellOutvotesExposedInteriorPartitions() {
    val n = 24
    val grid = IntArray(n * n * n)
    for (y in 0 until n) for (x in 0 until n) for (z in 0 until n) {
      grid[(y * n + x) * n + z] =
          when {
            x == 0 && y in 6..11 && z in 6..11 -> 3
            x == n - 1 && y in 6..11 && z in 6..11 -> 0
            x == 0 || y == 0 || z == 0 || x == n - 1 || y == n - 1 || z == n - 1 -> 1
            z == 10 -> 0
            y % 2 == 0 -> 2
            else -> 0
          }
    }
    val result =
        CarFallbackSimplifier.coarsenVoxelGrid(
            n,
            n,
            n,
            grid,
            arrayOf(null, "minecraft:red_concrete", "minecraft:gray_concrete", "minecraft:glass"),
            0.037,
            FallbackDisplayMode.COMPACT,
        )
    assertEquals(6, result.stride)
    assertTrue(result.boxes.any { it.paletteId == 3 })
    val roof = result.boxes.filter { it.y + it.sizeY == result.ch }
    assertTrue(roof.isNotEmpty() && roof.all { it.paletteId == 1 })
  }

  @Test
  fun recessedLampStripSurvivesClosedCoarseShell() {
    val grid = IntArray(12 * 12 * 12) { 1 }
    for (x in 2..9) {
      grid[(6 * 12 + x) * 12 + 5] = 2
      for (z in 0..4) grid[(6 * 12 + x) * 12 + z] = 0
    }
    val result =
        CarFallbackSimplifier.coarsenVoxelGrid(
            12,
            12,
            12,
            grid,
            arrayOf(null, "minecraft:white_concrete", "minecraft:sea_lantern"),
            0.11,
            FallbackDisplayMode.COMPACT,
        )
    assertEquals(4, result.boxes.filter { it.paletteId == 2 }.sumOf { it.sizeX })
  }

  @Test
  fun mediumKeepsLargeVisiblePanelsAndRecognizesWheelAssemblies() {
    assertEquals(FallbackDisplayMode.MEDIUM, FallbackDisplayMode.parse("medium"))
    val keep = CarFallbackSimplifier.selectExterior(intArrayOf(0, 0, 3, 2, 95))
    assertEquals(listOf(false, false, false, false, true), keep.toList())
    val wheel = org.bukkit.util.BoundingBox(0.0, 0.0, 0.0, 8.0, 24.0, 24.0)
    assertTrue(CarFallbackSimplifier.canRoundWheel(wheel, 0.4, 3.5))
    assertTrue(!CarFallbackSimplifier.canRoundWheel(wheel, 0.4, 1.5))
    val track = org.bukkit.util.BoundingBox(0.0, 0.0, 0.0, 8.0, 24.0, 60.0)
    assertTrue(!CarFallbackSimplifier.canRoundWheel(track, 0.4, 3.5))
  }
}
