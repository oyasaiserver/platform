package io.oyasai.anybuilder.schematic

import io.oyasai.anybuilder.common.spawn.BuilderSpawnSupport
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ClientCullingAndCompressionTest {
  @Test
  fun `hidden interior block inside 3x3x3 opaque shell is culled while exterior faces stay identical`() {
    val w = 3
    val h = 3
    val l = 3
    val grid = IntArray(w * h * l) { 1 } // palette 1 = outer opaque shell
    grid[(1 * w + 1) * l + 1] = 2 // palette 2 = completely hidden center block
    val opaque = booleanArrayOf(false, true, true)

    val baseline = SchematicToData.compressGrid(w, h, l, grid, opaque, cullHidden = false)
    val culled = SchematicToData.compressGrid(w, h, l, grid, opaque, cullHidden = true)

    assertTrue(culled.size < baseline.size, "Expected fewer boxes after culling hidden center")
    assertTrue(culled.none { it.paletteId == 2 }, "Completely hidden center box should be dropped")
    assertVisibleFacesEqual(w, h, l, grid, opaque, culled)
  }

  @Test
  fun `hollow cube with non-opaque window keeps interior blocks visible`() {
    val w = 3
    val h = 3
    val l = 3
    val grid = IntArray(w * h * l) { 1 }
    grid[(1 * w + 1) * l + 0] = 2 // palette 2 = stained glass window on z=0
    grid[(1 * w + 1) * l + 1] = 3 // palette 3 = interior seat visible through window
    val opaque = booleanArrayOf(false, true, false, true)

    val culled = SchematicToData.compressGrid(w, h, l, grid, opaque, cullHidden = true)
    assertTrue(culled.any { it.paletteId == 3 }, "Interior block visible through glass must remain")
    assertVisibleFacesEqual(w, h, l, grid, opaque, culled)
  }

  @Test
  fun `detail viewRange preserves close-up detail and culls micro details at distance`() {
    assertEquals(0.45f, BuilderSpawnSupport.computeDetailViewRange(0.05))
    assertEquals(0.60f, BuilderSpawnSupport.computeDetailViewRange(0.15))
    assertEquals(0.75f, BuilderSpawnSupport.computeDetailViewRange(0.25))
    assertEquals(1.0f, BuilderSpawnSupport.computeDetailViewRange(0.50))
  }

  private fun assertVisibleFacesEqual(
      w: Int,
      h: Int,
      l: Int,
      original: IntArray,
      opaque: BooleanArray,
      boxes: List<SchematicToData.CompressedBox>,
  ) {
    val rebuilt = IntArray(w * h * l)
    for (b in boxes) {
      for (y in b.y until b.y + b.sizeY) {
        for (x in b.x until b.x + b.sizeX) {
          for (z in b.z until b.z + b.sizeZ) {
            rebuilt[(y * w + x) * l + z] = b.paletteId
          }
        }
      }
    }
    val hiddenOrig = SchematicToData.computeHiddenMask(w, h, l, original, opaque)
    for (i in original.indices) {
      if (!hiddenOrig[i]) {
        assertEquals(original[i], rebuilt[i], "Visible voxel mismatch at index $i")
      }
    }
  }
}
