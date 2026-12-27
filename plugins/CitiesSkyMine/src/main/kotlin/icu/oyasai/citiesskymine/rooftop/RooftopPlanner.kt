package icu.oyasai.citiesskymine.rooftop

import java.util.Random

/** 選択範囲の下端を原点とし、X → Z → Y の順に並べる。0 は空気、1 は床候補、他は障害物。 */
internal data class Roof(val width: Int, val height: Int, val depth: Int, val cells: ByteArray) {
  init {
    require(width in 1..96 && height in 2..32 && depth in 1..96)
    val volume = Math.multiplyExact(Math.multiplyExact(width, depth), height)
    require(volume <= 200_000 && cells.size == volume)
  }

  /** 各列の最上面で最も広い高さ。同面積なら低い側を採り、塔屋や段差には載せない。 */
  fun floorAndInterior(): Pair<Int, BooleanArray> {
    val area = width * depth
    val tops = IntArray(area) { -1 }
    val counts = IntArray(height)
    for (i in tops.indices) {
      for (y in height - 1 downTo 0) {
        val block = cells[y * area + i].toInt()
        if (block == 0) continue
        if (block == 1 && y < height - 1) {
          tops[i] = y
          counts[y]++
        }
        break
      }
    }
    val floor = counts.indices.maxBy { counts[it] }.takeIf { counts[it] > 0 } ?: -1
    val interior = BooleanArray(area)
    if (floor >= 0) {
      // 周囲8マスを含めて同じ高さに立てる所だけを設備と配管に使う。
      for (z in 1 until depth - 1) for (x in 1 until width - 1) {
        interior[z * width + x] =
            (z - 1..z + 1).all { row ->
              (x - 1..x + 1).all { col -> tops[row * width + col] == floor }
            }
      }
    }
    return floor to interior
  }
}

internal data class Placed(val part: Part, val x: Int, val z: Int) {
  /** 架空配管の始点。設備内の接続口から外側へ1マス進める。 */
  fun outlet(): Cell? {
    val port = part.port ?: return null
    return when {
      port.z == 0 -> Cell(x + port.x, z - 1)
      port.z == part.depth - 1 -> Cell(x + port.x, z + part.depth)
      port.x == 0 -> Cell(x - 1, z + port.z)
      else -> Cell(x + part.width, z + port.z)
    }
  }
}

internal data class Plan(
    val floor: Int,
    val equipment: List<Placed>,
    val pipes: Set<Cell>,
    val blocks: List<Voxel>,
)

internal object RooftopPlanner {
  const val MAX_BLOCKS = 12_000
  private const val PIPE_RESERVE = 2_000

  fun generate(roof: Roof, preset: Preset, density: Density, seed: Long): Plan {
    val (floor, interior) = roof.floorAndInterior()
    if (interior.none { it }) return Plan(floor, emptyList(), emptySet(), emptyList())

    val random = Random(seed)
    val anchors = interior.indices.filter { interior[it] }.toMutableList()
    java.util.Collections.shuffle(anchors, random)
    // 設備を追加すると候補は減る一方なので、種類ごとに一度ずつ調べればよい。
    val cursors = mutableMapOf<Kind, Iterator<Int>>()
    val available = interior.copyOf()
    val equipment = mutableListOf<Placed>()
    val blocks = mutableListOf<Voxel>()
    val width = roof.width
    var occupied = 0
    val percent =
        when (density) {
          Density.LOW -> 9
          Density.MEDIUM -> 18
          Density.HIGH -> 29
        }
    val target = (anchors.size * percent + 99) / 100

    fun place(kind: Kind): Boolean {
      val part = Kit.parts.getValue(kind)
      if (blocks.size + part.blocks.size > MAX_BLOCKS - PIPE_RESERVE) return false
      if (part.blocks.any { it.y + floor >= roof.height }) return false
      val cursor = cursors.getOrPut(kind) { anchors.iterator() }
      while (cursor.hasNext()) {
        val i = cursor.next()
        val x = i % width
        val z = i / width
        if (x + part.width >= width || z + part.depth >= roof.depth) continue
        val rows = z until z + part.depth
        val columns = x until x + part.width
        if (rows.any { row -> columns.any { col -> !available[row * width + col] } }) continue
        val candidate = Placed(part, x, z)
        val outlet = candidate.outlet()
        if (outlet != null && !interior[outlet.z * width + outlet.x]) continue

        equipment += candidate
        occupied += part.width * part.depth
        for (v in part.blocks) blocks += Voxel(x + v.x, floor + v.y, z + v.z, v.state)
        // 隣り合う設備は同じ1マスの点検通路を共有できる。
        for (row in z - 1..z + part.depth) {
          available.fill(false, row * width + x - 1, row * width + x + part.width + 1)
        }
        return true
      }
      return false
    }

    for (kind in Kit.priority(preset)) {
      if (occupied >= target) break
      if (!place(kind) && kind == Kind.PENTHOUSE) place(Kind.HATCH)
    }
    val pool = Kit.pool(preset).toMutableList()
    while (occupied < target && pool.isNotEmpty()) {
      val kind = pool[random.nextInt(pool.size)]
      if (!place(kind)) pool.removeAll { it == kind }
    }

    // 通路は高さ2まで空ける。配管は機器の接続口と同じ床上3マス目を通す。
    val hub = equipment.firstOrNull()?.part?.kind
    if (hub != Kind.PENTHOUSE && hub != Kind.HATCH) {
      return Plan(floor, equipment, emptySet(), blocks)
    }
    for ((part, x, z) in equipment) {
      for (row in z until z + part.depth) {
        interior.fill(false, row * width + x, row * width + x + part.width)
      }
    }
    val ports = equipment.mapNotNull { it.outlet() }
    val pipes = PipeRouter(width, roof.depth, interior).connect(ports, MAX_BLOCKS - blocks.size)
    for (p in pipes) blocks += Voxel(p.x, floor + 3, p.z, Kit.PIPE)
    return Plan(floor, equipment, pipes, blocks)
  }
}
