package icu.oyasai.citiesskymine.rooftop

import java.io.File
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RooftopPreviewTest {
  private val symbols = "ABCDESUTMLVPHR"

  private fun sample(shape: String): Roof {
    val roof = Roof(48, 12, 36, ByteArray(48 * 12 * 36))
    for (z in 0 until roof.depth) for (x in 0 until roof.width) {
      if (shape == "L" && x >= 24 && z < 18) continue
      val level =
          when {
            shape == "step" && x >= 34 -> 2
            shape == "tower" && x in 20..27 && z in 14..21 -> 7
            else -> 0
          }
      for (y in 0..level) roof.cells[(y * roof.depth + z) * roof.width + x] = 1
    }
    return roof
  }

  @Test
  fun renderPlansAndSections() {
    val directory = File("build/reports/rooftop-preview").apply { mkdirs() }
    val rows =
        mutableListOf(
            "shape,preset,density,seed,roof_cells,footprint,fill_pct,equipment,kinds,pipe_length,blocks"
        )
    assertEquals(Kind.entries.size, symbols.toSet().size)
    for (shape in listOf("rectangle", "L", "step", "tower")) {
      val roof = sample(shape)
      for (preset in Preset.entries) {
        val seed = 39L
        val plan = RooftopPlanner.generate(roof, preset, Density.MEDIUM, seed)
        assertTrue(plan.equipment.isNotEmpty())
        assertTrue(
            plan.stillClear(roof) { x, y, z -> roof.cells[(y * roof.depth + z) * roof.width + x] }
        )
        val floorCells =
            (0 until roof.width * roof.depth).count { i ->
              roof.cells[i].toInt() == 1 && roof.cells[i + roof.width * roof.depth].toInt() == 0
            }
        val occupied = plan.equipment.sumOf { it.part.width * it.part.depth }
        val fill = String.format(Locale.ROOT, "%.2f", occupied * 100.0 / floorCells)
        val kinds = plan.equipment.map { it.part.kind }.distinct().size
        val id = preset.name.lowercase()
        rows +=
            "$shape,$id,medium,$seed,$floorCells,$occupied,$fill,${plan.equipment.size},$kinds,${plan.pipes.size},${plan.blocks.size}"
        val title =
            "$shape / $id / medium / seed $seed / $fill% / $kinds kinds / ${plan.pipes.size} pipe blocks"
        File(directory, "$shape-$id.txt").writeText(render(title, roof, plan))
      }
    }
    File(directory, "metrics.csv").writeText(rows.joinToString("\n", postfix = "\n"))
  }

  private fun render(title: String, roof: Roof, plan: Plan): String = buildString {
    val deck = Array(roof.depth) { CharArray(roof.width) { ' ' } }
    val cut = Array(roof.height) { CharArray(roof.width) { ' ' } }
    // Cut through the largest number of new blocks for a useful elevation.
    val slice = plan.blocks.groupingBy { it.z }.eachCount().maxBy { it.value }.key
    for (z in deck.indices) for (x in deck[z].indices) {
      for (y in cut.indices) {
        if (roof.cells[(y * roof.depth + z) * roof.width + x].toInt() == 0) continue
        deck[z][x] = if (y == plan.floor) '.' else '#'
        if (z == slice) cut[y][x] = '#'
      }
    }
    for ((part, x, z) in plan.equipment) {
      val symbol = symbols[part.kind.ordinal]
      for (block in part.blocks) {
        deck[z + block.z][x + block.x] = symbol
        if (z + block.z == slice) cut[plan.floor + block.y][x + block.x] = symbol
      }
    }
    for ((x, z) in plan.pipes) {
      deck[z][x] = '+'
      if (z == slice) cut[plan.floor + 3][x] = '+'
    }
    appendLine(title)
    appendLine("Plan   X ->   Z down")
    for (z in deck.indices) appendLine(
        "${z.toString().padStart(2)} |${deck[z].concatToString()}| ${if (z == slice) "<-- cut" else ""}"
            .trimEnd()
    )
    appendLine("Section at Z=$slice   X ->   Y up")
    for (y in cut.indices.reversed()) appendLine(
        "${y.toString().padStart(2)} |${cut[y].concatToString()}|"
    )
    appendLine("  blank = air / void   . roof   # existing   + pipe")
    for ((kind, count) in plan.equipment.groupingBy { it.part.kind }.eachCount()) {
      appendLine("  ${symbols[kind.ordinal]} $kind x$count")
    }
  }
}
