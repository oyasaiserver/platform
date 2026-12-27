package icu.oyasai.citiesskymine.rooftop

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class RooftopPlannerTest {
  private fun roof(width: Int, depth: Int, height: Int = 14, floor: Int = 2): Roof {
    val cells = ByteArray(width * depth * height)
    cells.fill(1, width * depth * floor, width * depth * (floor + 1))
    return Roof(width, height, depth, cells)
  }

  private fun Roof.put(x: Int, y: Int, z: Int, type: Byte) {
    cells[(y * depth + z) * width + x] = type
  }

  private fun Roof.at(x: Int, y: Int, z: Int) = cells[(y * depth + z) * width + x].toInt()

  @Test
  fun repeatablePlansRespectWalkwaysAndExistingBlocks() {
    val rectangle = roof(37, 28)
    val lShape =
        roof(35, 25).apply {
          for (z in 0..15) for (x in 16 until width) put(x, 2, z, 0)
        }
    val stepped =
        roof(38, 29).apply {
          for (z in 0 until depth) for (x in 0..12) put(x, 3, z, 1)
        }
    val built =
        roof(34, 34).apply {
          for (x in 0 until width) put(x, 3, 0, 1)
          for (z in 9..18) for (x in 9..18) for (y in 3..8) put(x, y, z, 1)
          for (z in 5..15) put(23, 2, z, 0)
          for (x in 5..24) put(x, 11, 24, 2)
        }
    for (surface in listOf(rectangle, lShape, roof(3, 3), roof(80, 80), stepped, built)) {
      val original = surface.cells.copyOf()
      for (preset in Preset.entries) for (density in Density.entries) {
        for (seed in listOf(36L, -2987L)) {
          val plan = RooftopPlanner.generate(surface, preset, density, seed)
          assertEquals(2, plan.floor)
          if (surface.width > 3) assertTrue(plan.equipment.isNotEmpty())
          assertGeometry(surface, plan)
          val replay = RooftopPlanner.generate(surface, preset, density, seed)
          assertEquals(plan.blocks, replay.blocks)
        }
      }
      assertContentEquals(original, surface.cells)
    }
  }

  private fun assertGeometry(surface: Roof, plan: Plan) {
    val owner = mutableMapOf<Cell, Int>()
    plan.equipment.forEachIndexed { id, (part, left, top) ->
      for (x in left until left + part.width) for (z in top until top + part.depth) {
        assertEquals(null, owner.put(Cell(x, z), id))
      }
    }

    // 配置結果から占有面を再構成し、元の高さと空気層、角を含む点検通路を調べる。
    for (cell in owner.keys + plan.pipes) {
      for (x in cell.x - 1..cell.x + 1) for (z in cell.z - 1..cell.z + 1) {
        assertTrue(x in 0 until surface.width && z in 0 until surface.depth)
        assertEquals(1, surface.at(x, plan.floor, z))
        for (y in plan.floor + 1 until surface.height) assertEquals(0, surface.at(x, y, z))
        val adjacent = owner[Cell(x, z)]
        if (cell in owner && adjacent != null) assertEquals(owner[cell], adjacent)
      }
    }

    val positions = mutableSetOf<Triple<Int, Int, Int>>()
    val pipes = mutableSetOf<Cell>()
    assertTrue(plan.blocks.size <= 12_000)
    for ((x, y, z, state) in plan.blocks) {
      assertTrue(x in 0 until surface.width && z in 0 until surface.depth)
      assertTrue(y in plan.floor + 1 until surface.height)
      assertEquals(0, surface.at(x, y, z))
      assertTrue(positions.add(Triple(x, y, z)))
      val cell = Cell(x, z)
      if (cell !in owner) {
        assertEquals(plan.floor + 3, y)
        assertEquals(Kit.PIPE, state)
        pipes += cell
      }
    }
    assertEquals(plan.pipes, pipes)
    assertEquals(plan.equipment.sumOf { it.part.blocks.size } + pipes.size, positions.size)
    if (pipes.isNotEmpty()) {
      val ports =
          plan.equipment.mapNotNull { placed ->
            placed.part.port?.let { Cell(placed.x + it.x, placed.z - 1) }
          }
      assertTrue(ports.first() in pipes && ports.count { it in pipes } >= 2)
      val pending = ArrayDeque<Cell>()
      pending.add(ports.first())
      while (pending.isNotEmpty()) {
        val cell = pending.removeFirst()
        if (!pipes.remove(cell)) continue
        pending.add(Cell(cell.x + 1, cell.z))
        pending.add(Cell(cell.x - 1, cell.z))
        pending.add(Cell(cell.x, cell.z + 1))
        pending.add(Cell(cell.x, cell.z - 1))
      }
      assertTrue(pipes.isEmpty(), "立上げ口につながらない配管がある")
    }
  }

  @Test
  fun densityChangesCoverageAndLargeRoofsHaveAConnectedHub() {
    val surface = roof(96, 96)
    val plans = Density.entries.map { RooftopPlanner.generate(surface, Preset.FACTORY, it, 74) }
    val areas = plans.map { it.equipment.sumOf { (part) -> part.width * part.depth } }
    assertTrue(areas[0] < areas[1] && areas[1] < areas[2])
    for (plan in plans) {
      assertEquals(Kind.PENTHOUSE, plan.equipment.first().part.kind)
      assertTrue(plan.pipes.isNotEmpty())
      assertGeometry(surface, plan)
    }
    val other = RooftopPlanner.generate(surface, Preset.FACTORY, Density.LOW, 75)
    assertNotEquals(plans.first().blocks, other.blocks)
  }

  @Test
  fun shallowSelectionUsesHatchAndRejectsTallEquipment() {
    val surface = roof(28, 28, height = 4, floor = 0)
    val plan = RooftopPlanner.generate(surface, Preset.FACTORY, Density.HIGH, 0)
    assertEquals(Kind.HATCH, plan.equipment.first().part.kind)
    assertGeometry(surface, plan)
  }

  @Test
  fun noExposedFloorOrHeadroomProducesNoEdits() {
    for (value in listOf<Byte>(0, 1, 2)) {
      val surface = Roof(8, 4, 8, ByteArray(256) { value })
      val plan = RooftopPlanner.generate(surface, Preset.OFFICE, Density.HIGH, 0)
      assertEquals(-1, plan.floor)
      assertTrue(plan.blocks.isEmpty())
    }
  }

  @Test
  fun unsafeDimensionsAndTruncatedInputFailBeforeScanning() {
    assertFailsWith<IllegalArgumentException> {
      Roof(Int.MAX_VALUE, 32, Int.MAX_VALUE, byteArrayOf())
    }
    assertFailsWith<IllegalArgumentException> { Roof(96, 32, 96, ByteArray(96 * 32 * 96)) }
    assertFailsWith<IllegalArgumentException> { Roof(12, 3, 3, ByteArray(107)) }
    assertFailsWith<IllegalArgumentException> { Roof(-1, 2, -1, ByteArray(2)) }
  }
}
