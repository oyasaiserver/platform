package icu.oyasai.games.planetarium

import java.io.File
import java.util.logging.Logger
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

class DomePlanTest {
  @Test
  fun `どの向きでも同じ数のブロックで、範囲に収まる`() {
    val sizes = Entrance.entries.map { DomePlan.blocks(it) }
    assertEquals(1, sizes.map { it.size }.distinct().size)
    for (c in sizes.flatMap { it.keys }) {
      assertTrue(
          abs(c.x) <= DomePlan.REACH && abs(c.z) <= DomePlan.REACH && c.y in 0..DomePlan.HEIGHT
      )
    }
  }

  @Test
  fun `入口から投影機まで歩いて通れる`() {
    for (e in Entrance.entries) {
      val blocks = DomePlan.blocks(e)
      // 中心から前室の中央へ、そこから左右の入口へ
      val turn = DomePlan.REACH - 3
      val path =
          (2..turn).map { it to 0 } +
              (-8..8).map { turn to it } +
              (turn..DomePlan.REACH).flatMap { listOf(it to 8, it to -8) }
      for ((x, z) in path) {
        assertEquals("minecraft:red_carpet", blocks[e.turn(Cell(x, 1, z))], "$e $x $z")
        assertEquals(DomePlan.AIR, blocks[e.turn(Cell(x, 2, z))], "$e $x $z")
      }
    }
  }

  /** 設計図の外はどこも明るさ15の日なたとして、ゲームと同じく1ブロックごとに1ずつ弱めて広げる。 */
  @Test
  fun `照明を消せば外の光は客席まで届かない`() {
    val blocks = DomePlan.blocks(Entrance.EAST)
    val clear = setOf("air", "red_carpet", "mangrove_stairs", "polished_blackstone_button", "light")
    fun opaque(c: Cell) =
        c.y < 0 ||
            blocks[c]?.let { it.removePrefix("minecraft:").substringBefore("[") !in clear } == true
    val light = HashMap<Cell, Int>()
    val queue = ArrayDeque<Cell>()
    val n = DomePlan.REACH + 1
    for (x in -n..n) for (y in 0..DomePlan.HEIGHT + 1) for (z in -n..n) {
      val c = Cell(x, y, z)
      val b = blocks[c]
      if (b == null) light[c] = 15
      else if (b.startsWith("minecraft:light")) light[c] = b.filter(Char::isDigit).toInt()
      if (c in light) queue += c
    }
    // ドームの中の空洞も設計図に含まれるので、含まれない所は必ず外にある
    while (queue.isNotEmpty()) {
      val c = queue.removeFirst()
      val next = light.getValue(c) - 1
      if (next <= 0) continue
      for ((dx, dy, dz) in
          listOf(
              Cell(1, 0, 0),
              Cell(-1, 0, 0),
              Cell(0, 1, 0),
              Cell(0, -1, 0),
              Cell(0, 0, 1),
              Cell(0, 0, -1),
          )) {
        val to = Cell(c.x + dx, c.y + dy, c.z + dz)
        if (to in blocks && !opaque(to) && next > (light[to] ?: 0)) {
          light[to] = next
          queue += to
        }
      }
    }
    val lit =
        light.keys.filter { it.x * it.x + it.z * it.z < 24 * 24 && it.y in 1..24 && it in blocks }
    assertEquals(emptyList(), lit.filter { light.getValue(it) > 0 }.take(5))
    assertTrue(light.any { (c, l) -> c.x == DomePlan.REACH - 3 && c.y == 2 && l > 5 }, "前室には光が入る")
  }

  @Test
  fun `地面に触れる壁の下には必ず土台がある`() {
    val blocks = DomePlan.blocks(Entrance.EAST)
    assertTrue(blocks.keys.filter { it.y == 1 }.all { Cell(it.x, 0, it.z) in blocks })
  }

  @Test
  fun `ボタンは投影機から入口のほうを向く`() {
    for (e in Entrance.entries) {
      val b = DomePlan.blocks(e).getValue(e.turn(Cell(1, 1, 0)))
      assertTrue(b.contains("facing=${e.key}"), b)
    }
    assertEquals(Cell(0, 0, 5), Entrance.SOUTH.turn(Cell(5, 0, 0)))
  }

  @Test
  fun `座席の背もたれは中心と反対にある`() {
    for (e in Entrance.entries) {
      for ((c, b) in DomePlan.blocks(e).filterValues { it.contains("stairs") }) {
        val side = Entrance.entries.first { b.contains("=${it.key}]") }
        val out = side.turn(Cell(1, 0, 0))
        assertTrue(out.x * c.x + out.z * c.z > 0, "$e $c $b")
      }
    }
  }

  private val theater = Theater("a", "A", "w", 100, 64, -200, Entrance.WEST)

  // ログを出すテストは、名前がそのまま報告書のファイル名になる。日本語だと CI の Linux で書けずに落ちる
  @Test
  fun `theaters survive a save and reload`(@TempDir folder: File) {
    val file = File(folder, "theaters.yml")
    val saved = theater.copy(built = true, controls = setOf(Cell(1, -2, 3)))
    TheaterStore(file, Logger.getAnonymousLogger()).put(saved)
    val read = TheaterStore(file, Logger.getAnonymousLogger()).apply { load() }
    assertEquals(listOf(saved), read.all.toList())
  }

  @Test
  fun `操作ブロックと重なりの判定`() {
    val lodestone = Cell(100, 65, -200)
    assertFalse(theater.isControl("w", lodestone), "建てる前は投影機がない")
    assertTrue(theater.copy(built = true).isControl("w", lodestone))
    assertFalse(theater.copy(built = true).isControl("other", lodestone))
    assertTrue(theater.overlaps("w", 150, 64, -200))
    assertFalse(theater.overlaps("w", 169, 64, -200))
    assertFalse(Theater.validId("../a"))
    assertFalse(Theater.validId("a.b"))
  }
}
