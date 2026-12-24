package icu.oyasai.games.planetarium

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** 床の中心ブロックからの位置。 */
data class Cell(val x: Int, val y: Int, val z: Int)

/** 入口の向き。[turns] は東向きの設計図を上から見て右へ90度ずつ回す回数。 */
enum class Entrance(val turns: Int, val label: String) {
  EAST(0, "東"),
  SOUTH(1, "南"),
  WEST(2, "西"),
  NORTH(3, "北");

  fun turn(c: Cell): Cell {
    var r = c
    repeat(turns) { r = Cell(-r.z, r.y, r.x) }
    return r
  }

  fun turn(side: Entrance): Entrance = entries[(side.turns + turns) % 4]

  val key
    get() = name.lowercase()
}

/** 標準のドームの設計図。サーバーなしで検査できるよう、ブロックは文字列で持つ。 */
object DomePlan {
  /** 内側の半径。投影はこの少し内側に映る。 */
  const val INNER = 24

  /** 建物が収まる水平の範囲（入口の前室を含む）と高さ。 */
  const val REACH = INNER + 10
  const val HEIGHT = INNER + 6

  private const val EYE = 2.12
  const val AIR = "minecraft:air"
  private const val CARPET = "minecraft:red_carpet"

  /** 投影機とボタン。ここを押すと操作パネルが開く。 */
  fun controls(entrance: Entrance) =
      listOf(Cell(0, 1, 0), Cell(0, 2, 0), Cell(1, 1, 0)).map(entrance::turn)

  /** 床の照明。先頭（内側）から順に消していく。 */
  fun lamps(entrance: Entrance): List<Cell> =
      listOf(3 to 45, 11 to 20, 15 to 12, 18 to 12)
          .flatMap { (r, step) ->
            (0 until 360 step step).map {
              val a = Math.toRadians(it + 6.0)
              Cell((sin(a) * r).roundToInt(), 0, (cos(a) * r).roundToInt())
            }
          }
          .filter { it.z != 0 }
          .distinct()
          .map(entrance::turn)

  /** 置くブロックの一覧。中の空間も空気として含む。 */
  fun blocks(entrance: Entrance): Map<Cell, String> {
    val m = LinkedHashMap<Cell, String>()
    val n = INNER + 4
    for (x in -n..n) for (z in -n..n) {
      val h = sqrt((x * x + z * z).toDouble())
      if (h < INNER + 1.3) m[Cell(x, 0, z)] = "minecraft:dark_oak_planks"
      for (y in 0..n + 1) {
        val d = sqrt(x * x + z * z + (y - EYE) * (y - EYE))
        val c = Cell(x, y, z)
        when {
          d >= INNER + 1.3 && d < INNER + 2.6 ->
              m[c] = if (y <= 3) "minecraft:stone_bricks" else "minecraft:smooth_quartz"
          y > 0 && d >= INNER && d < INNER + 1.3 -> m[c] = "minecraft:black_concrete"
          y > 0 && d < INNER -> m[c] = AIR
        }
      }
      horizon(m, x, z, h)
      seat(m, x, z, h)
    }
    // 壁の下にも土台を置く。置かないと下の草が土に変わり、取り壊しても元へ戻らない
    m.keys
        .filter { it.y == 1 && Cell(it.x, 0, it.z) !in m }
        .forEach { m[Cell(it.x, 0, it.z)] = "minecraft:stone_bricks" }
    passage(m, n)
    vestibule(m, n + 1)
    m[Cell(0, 1, 0)] = "minecraft:lodestone"
    m[Cell(0, 2, 0)] = "minecraft:heavy_core"
    m[Cell(1, 1, 0)] = button(entrance)
    val turned = LinkedHashMap<Cell, String>()
    m.forEach { (c, b) -> turned[entrance.turn(c)] = turnBlock(b, entrance) }
    lamps(entrance).forEach { turned[it] = "minecraft:redstone_lamp[lit=true]" }
    return turned
  }

  /** 地平線の凹凸（星より手前）。 */
  private fun horizon(m: MutableMap<Cell, String>, x: Int, z: Int, h: Double) {
    if (h < 19.5 || h >= 20.6) return
    val az = floor(Math.toDegrees(atan2(x.toDouble(), -z.toDouble())) / 7).toInt()
    for (y in 1..1 + Math.floorMod(az * 7919, 5) / 2) m[Cell(x, y, z)] = "minecraft:black_concrete"
  }

  /** 中心を空けた2列の座席。背もたれは外側。 */
  private fun seat(m: MutableMap<Cell, String>, x: Int, z: Int, h: Double) {
    val r = h.roundToInt()
    if (r != 5 && r != 8 || x == 0 || z == 0) return
    val side =
        if (abs(x) > abs(z)) if (x > 0) Entrance.EAST else Entrance.WEST
        else if (z > 0) Entrance.SOUTH else Entrance.NORTH
    m[Cell(x, 1, z)] = stairs(side)
  }

  /** 東の出入り口と、中心までの絨毯。 */
  private fun passage(m: MutableMap<Cell, String>, n: Int) {
    for (x in 18..n) for (z in -3..3) for (y in 0..4) {
      when {
        y == 0 -> m[Cell(x, 0, z)] = "minecraft:dark_oak_planks"
        abs(z) <= 1 && y <= 3 -> m[Cell(x, y, z)] = AIR
        x >= INNER && abs(z) <= 2 -> m[Cell(x, y, z)] = "minecraft:black_concrete"
      }
    }
    for (x in 2..n) m[Cell(x, 1, 0)] = CARPET
  }

  /**
   * 出入り口の前の部屋。外の光は1ブロック進むごとに1ずつ弱まるので、左右の入口から折れ曲がって入らせ、 ドームの中まで15ブロック以上にして消す。
   *
   * [wall] は出入り口側の壁の x。外側へ壁・通路3列・壁・正面の順に並ぶ。
   */
  private fun vestibule(m: MutableMap<Cell, String>, wall: Int) {
    val front = wall + 5
    for (x in wall..front) for (z in -10..10) for (y in 0..5) {
      val side = abs(z)
      m[Cell(x, y, z)] =
          when {
            y == 0 -> "minecraft:dark_oak_planks"
            y <= 3 && side <= 1 && x == wall -> AIR
            y <= 3 && side <= 9 && x in wall + 1..wall + 3 -> AIR
            y <= 3 && side in 7..9 && x > wall -> AIR
            x == front && (side == 6 || side == 10 || y == 5) -> "minecraft:dark_oak_log"
            x == front && side > 6 -> "minecraft:dark_oak_planks"
            x == front && Cell(0, y, z) in DIPPER -> "minecraft:sea_lantern"
            x == front -> "minecraft:black_concrete"
            y == 5 -> continue
            side == 10 || y == 4 -> "minecraft:dark_oak_planks"
            else -> "minecraft:black_concrete"
          }
    }
    for (z in -8..8) m[Cell(wall + 2, 1, z)] = CARPET
    for (x in wall + 1..wall + 2) m[Cell(x, 1, 0)] = CARPET
    m[Cell(wall, 1, 0)] = CARPET
    for (z in listOf(-8, 8)) {
      for (x in wall + 2..front) m[Cell(x, 1, z)] = CARPET
      // 夜や上映中も足元が見えるように。ドームの中までは届かない明るさにする
      m[Cell(wall + 2, 3, z)] = "minecraft:light[level=7]"
    }
  }

  /** 正面の壁に光る北斗七星（右が -z）。 */
  private val DIPPER =
      listOf(5 to 3, 3 to 4, 1 to 4, -1 to 3, -2 to 2, -4 to 2, -5 to 3)
          .map { (z, y) -> Cell(0, y, z) }
          .toSet()

  private fun stairs(side: Entrance) = "minecraft:mangrove_stairs[facing=${side.key}]"

  private fun button(side: Entrance) =
      "minecraft:polished_blackstone_button[face=wall,facing=${side.key}]"

  private fun turnBlock(block: String, entrance: Entrance): String =
      if (block.startsWith("minecraft:mangrove_stairs")) {
        stairs(entrance.turn(Entrance.entries.first { block.endsWith("=${it.key}]") }))
      } else {
        block
      }
}
