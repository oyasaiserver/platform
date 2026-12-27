package icu.oyasai.citiesskymine.rooftop

import icu.oyasai.citiesskymine.util.CuboidBounds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RooftopRequestTest {
  @Test
  fun strictOptionsAndDefaults() {
    assertEquals(
        RooftopRequest(Preset.OFFICE, Density.MEDIUM, 0L),
        RooftopRequest.parse(arrayOf("Office")),
    )
    for (preset in Preset.entries) for (density in Density.entries) {
      val args = arrayOf(preset.name.lowercase(), density.name, Long.MIN_VALUE.toString())
      assertEquals(RooftopRequest(preset, density, Long.MIN_VALUE), RooftopRequest.parse(args))
    }
    for (args in
        listOf(
            emptyArray(),
            arrayOf("x"),
            arrayOf("office", "1"),
            arrayOf("office", "low", "9223372036854775808"),
            arrayOf("office", "high", "5", "extra"),
        )) {
      assertNull(RooftopRequest.parse(args))
    }
  }

  @Test
  fun dimensionsCheckedBeforeAllocation() {
    val box = CuboidBounds(-30, 49, -64, -33, 1, 78)
    val roof = assertNotNull(box.roofSnapshot(-64, 320, 0))
    assertEquals(199_680, roof.cells.size)
    assertNull(box.roofSnapshot(-64, 320, 199_679))
    assertNull(box.copy(maxZ = 79).roofSnapshot(-64, 320, 0))
    assertNull(box.copy(minX = Int.MIN_VALUE, maxX = Int.MAX_VALUE).roofSnapshot(-64, 320, 0))
    assertNull(box.copy(minZ = Int.MIN_VALUE, maxZ = Int.MAX_VALUE).roofSnapshot(-64, 320, 0))
    assertNull(box.copy(minY = Int.MIN_VALUE, maxY = Int.MAX_VALUE).roofSnapshot(-64, 320, 0))
    assertNull(box.copy(minX = 50).roofSnapshot(-64, 320, 0))
    assertNull(box.copy(minY = -65, maxY = -34).roofSnapshot(-64, 320, 0))
    assertNull(box.copy(minY = 319, maxY = 320).roofSnapshot(-64, 320, 0))
    assertNull(box.copy(minY = 319, maxY = 319).roofSnapshot(-64, 320, 0))
    assertNotNull(box.copy(minY = 318, maxY = 319).roofSnapshot(-64, 320, 0))
  }

  @Test
  fun finalCheckRejectsLostSupportsFilledTargetsAndObstructedAisles() {
    val roof = Roof(32, 12, 32, ByteArray(32 * 32 * 12) { if (it < 1024) 1 else 0 })
    val plan = RooftopPlanner.generate(roof, Preset.OFFICE, Density.MEDIUM, 42L)
    fun usable() =
        plan.stillClear(roof) { x, y, z -> roof.cells[(y * roof.depth + z) * roof.width + x] }
    fun changed(x: Int, y: Int, z: Int, value: Byte) {
      val i = (y * roof.depth + z) * roof.width + x
      val old = roof.cells[i]
      roof.cells[i] = value
      assertFalse(usable(), "($x, $y, $z)")
      roof.cells[i] = old
    }
    assertTrue(usable())
    val unit = plan.equipment.first()
    changed(unit.x, 0, unit.z, 0)
    changed(unit.x - 1, 1, unit.z, 2)
    val top = plan.blocks.maxBy { it.y }
    changed(top.x, top.y, top.z, 1)
    val pipe = plan.pipes.first()
    changed(pipe.x, 0, pipe.z, 0)
    changed(pipe.x, 3, pipe.z, 2)
    assertTrue(usable())
  }
}
