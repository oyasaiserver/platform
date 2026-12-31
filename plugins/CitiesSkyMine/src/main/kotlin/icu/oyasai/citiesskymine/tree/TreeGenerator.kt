package icu.oyasai.citiesskymine.tree

import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.ceil

/**
 * 根元を原点とする木1本のブロック配置を作る。
 *
 * Bukkit に依存せず、同じ種類とシードからは常に同じ結果を返す。壁や柵の接続と空中の植物は、物理更新を起こさずに置く前提。
 */
internal object TreeGenerator {
  fun generate(species: TreeSpecies, seed: Int): Map<TreePoint, String> {
    val tree = TreeSkeleton(PythonRandom(seed), species.habit)
    val result = skeletonBlocks(tree, species, seed)
    val (leaves, plants) = TreeFoliage(tree).place()
    val rng = PythonRandom(seed xor PALETTE_STREAM)
    for (p in leaves.sorted()) {
      result[p] = rng.choice(species.leaves) + "_leaves[persistent=true]"
    }
    for (p in plants.sorted()) {
      var block = rng.choice(species.scatter)
      if (block == "big_dripleaf") block += "[facing=${rng.choice(Side.entries).id},tilt=none]"
      result[p] = block
    }
    return result
  }

  private enum class Side(val dx: Int, val dz: Int) {
    NORTH(0, -1),
    EAST(1, 0),
    SOUTH(0, 1),
    WEST(-1, 0);

    val id = name.lowercase()

    fun of(p: TreePoint) = TreePoint(p.x + dx, p.y, p.z + dz)
  }

  /** 樹皮の境目は4段かけて混ぜる。樹形とは別の乱数列を使う。 */
  private fun barkLayers(tree: TreeSkeleton, bark: List<String>, seed: Int): List<String> {
    val rng = PythonRandom(seed)
    val layers = MutableList(tree.height) { bark[0] }
    val end = if (bark.size > 2) tree.firstFork - 2 else tree.floor
    for (i in 1 until bark.size) {
      val boundary = roundEven((end * i).toDouble() / bark.size)
      for (y in maxOf(0, boundary - 2) until tree.height) {
        if (y >= boundary + 2 || rng.random() < (y - boundary + 3) / 5.0) layers[y] = bark[i]
      }
    }
    return layers
  }

  private fun skeletonBlocks(
      tree: TreeSkeleton,
      species: TreeSpecies,
      seed: Int,
  ): MutableMap<TreePoint, String> {
    val (walls, plates) = treeSections(tree)
    val bark = barkLayers(tree, species.bark, seed)
    val trunk = tree.spine.toSet()
    val result = LinkedHashMap<TreePoint, String>()
    val half = HashMap<TreePoint, Side>()
    for ((p, links) in tree.links) {
      val joint = tree.diagonal[p]
      val sides =
          if (joint == null) Side.entries.filter { it.of(p) in links }
          else Side.entries.filter { it.dx == joint.x - p.x && it.dz == joint.z - p.z }
      val straight = sides.all { it.dx != 0 } || sides.all { it.dz != 0 }
      result[p] =
          when {
            p in walls -> {
              var post = sides.isEmpty() || links.size > 2
              // 向かい合う片腕の壁は、段差をまたぐと線でしか接しない。
              if (!post && sides.size == 1 && joint == null) {
                val side = sides.single()
                val below = half[p.up(-1)].takeIf { p.up(-1) in links }
                post =
                    links.any { it in tree.diagonal } ||
                        (below != null && below.dx == -side.dx && below.dz == -side.dz)
                if (!post) half[p] = side
              }
              if (!straight && p !in trunk && joint == null) post = true
              val arms =
                  Side.entries.joinToString(",") {
                    "${it.id}=${if (it in sides) "tall" else "none"}"
                  }
              "${bark[p.y]}_wall[up=$post,$arms]"
            }
            p in plates ->
                "${species.wood}_trapdoor[facing=${sides.first().id},half=top,open=false]"
            sides.isNotEmpty() && sides.size == links.size && straight -> {
              val facing = if (sides.first().dx != 0) "north" else "east"
              "${species.wood}_fence_gate[facing=$facing,open=false,in_wall=false]"
            }
            else -> {
              val arms = Side.entries.joinToString(",") { "${it.id}=${it in sides}" }
              "${species.wood}_fence[$arms]"
            }
          }
    }
    return result
  }

  private const val PALETTE_STREAM = 0x71EE
}

/** 芽ごとに傾いた薄いレンズ形の範囲を重ね、点数の良い位置から葉と空中の植物を選ぶ。 */
private class TreeFoliage(private val tree: TreeSkeleton) {
  private val rng = tree.rng
  private val center = tree.spine[tree.top]
  private val limit =
      if (tree.habit == Habit.SPIRE) (ceil(.4 * tree.height).toInt() - 2) / 2 else tree.height
  // 同点は追加順で決まるため、順序を保つ Map を使う。
  private val scores = LinkedHashMap<TreePoint, Double>()
  private val core = HashMap<TreePoint, Double>()
  private val required = HashSet<TreePoint>()

  fun place(): Pair<Set<TreePoint>, Set<TreePoint>> {
    // 最初の枝の曲がり角にも低い葉を置き、葉の始まる高さを固定する。
    val bend = tree.primaries[0].minBy { abs(it.y - tree.floor) }
    val skirt = Bud(bend.copy(y = tree.floor), tree.phase, 1.55)
    for (bud in tree.buds + skirt) spread(bud)
    trim()
    val chosen = choose()
    val count = roundEven(chosen.size * rng.uniform(.19, .22))
    val leaves = chosen.sortedWith(compareBy({ core.getValue(it) }, { it })).take(count).toSet()
    return leaves to chosen - leaves
  }

  private fun spread(bud: Bud) {
    val cos = StrictMath.cos(bud.angle)
    val sin = StrictMath.sin(bud.angle)
    val r = bud.size
    val tilt = rng.uniform(-.32, .32)
    val depth = r * rng.uniform(.76, 1.12)
    val thickness = rng.uniform(.80, 1.15)
    val span = ceil(r * 1.6).toInt()
    for (dx in -span..span) {
      for (dz in -span..span) {
        val u = cos * dx + sin * dz
        val v = cos * dz - sin * dx
        val horizontal = square(u / r) + square(v / depth)
        if (horizontal > 1.85) continue
        for (dy in -2..2) {
          val p = TreePoint(bud.point.x + dx, bud.point.y + dy, bud.point.z + dz)
          if (abs(p.x - center.x) > limit || abs(p.z - center.z) > limit) continue
          if (p.y < tree.floor || p.y >= tree.height) continue
          val distance = horizontal + square((dy - .35 - tilt * u) / thickness)
          if (distance > 2.15) continue
          // 使わない位置でも乱数は必ず2つ引く。
          var score = distance + rng.uniform(-.4, .63)
          val jitter = rng.random() * .53
          if (p in tree.links) continue
          if (tree.habit == Habit.TIERS) {
            if (outsideCone(p)) continue
          } else if (p.y == tree.height - 1) {
            score += (if (tree.habit == Habit.SPIRE) .68 else .22) + .025 * offCenter(p)
          }
          scores[p] = minOf(scores[p] ?: 10.0, score)
          // 葉は外周より枝の側に寄せる。
          core[p] = minOf(core[p] ?: 10.0, distance + .2 * u + jitter)
        }
      }
    }
    val cap = bud.point.up()
    if (cap in scores && (bud.point.y < tree.top || offCenter(bud.point) <= 5)) required += cap
  }

  private fun outsideCone(p: TreePoint): Boolean {
    val progress = (p.y - tree.floor).toDouble() / (tree.height - 1 - tree.floor)
    val extent = maxOf(abs(p.x - center.x), abs(p.z - center.z))
    return extent > roundEven(tree.radius * (1 - .76 * progress) + .35)
  }

  private fun offCenter(p: TreePoint): Int {
    val dx = p.x - center.x
    val dz = p.z - center.z
    return dx * dx + dz * dz
  }

  /** 樹冠の幅と奥行きを決め、外れた候補を除く。四方の端と最下段は必ず残す。 */
  private fun trim() {
    required += lowest { it.y }
    required += center.copy(y = tree.height - 1)
    val maxArea = 2.54 * tree.links.size / (.14 * (tree.height - tree.floor))
    var width = roundEven(2 * tree.radius + 1)
    if (tree.habit == Habit.SPREADING) width = minOf(width, roundEven(.59 * tree.height))
    var depth = minOf(width, roundEven(maxArea / width))
    if (tree.habit == Habit.SPIRE) {
      width = minOf(roundEven(.34 * tree.height), 2 * limit + 1)
      depth = width
    }
    if (tree.habit == Habit.TIERS) depth = width
    val xMin = minOf(center.x - width / 2, required.minOf { it.x })
    val zMin = minOf(center.z - depth / 2, required.minOf { it.z })
    scores.keys.retainAll {
      it in required || (it.x in xMin until xMin + width && it.z in zMin until zMin + depth)
    }
    required += lowest { -it.x }
    required += lowest { it.x }
    required += lowest { -it.z }
    required += lowest { it.z }
  }

  private fun lowest(rank: (TreePoint) -> Int): TreePoint =
      scores.keys.minWith(compareBy(rank, { scores.getValue(it) }))

  private fun choose(): Set<TreePoint> {
    val chosen = HashSet<TreePoint>()
    required
        .sortedWith(
            compareBy(
                { it.y != tree.floor && it.y != tree.height - 1 },
                { scores.getValue(it) },
                { it },
            )
        )
        .forEach { if (verticalCost(it, chosen) != null) chosen += it }
    val pending = PriorityQueue(compareBy<Pair<Double, TreePoint>>({ it.first }, { it.second }))
    scores.mapTo(pending) { (p, score) -> score to p }
    val box = volume(chosen)
    val goal = roundEven(maxOf(.14 * box, minOf(.16 * box, 2.42 * tree.links.size)))
    while (chosen.size < goal) {
      val (rank, p) = pending.poll() ?: break
      val penalty = verticalCost(p, chosen)
      if (p in chosen || penalty == null) continue
      // 後から選ばれた隣の影響で順位が下がった候補は並べ直す。
      val current = scores.getValue(p) + penalty
      if (rank < current) pending += current to p else chosen += p
    }
    return chosen
  }

  /** 縦に3つ並ぶ位置は選べない。2つ並ぶ位置は後回しにする。 */
  private fun verticalCost(p: TreePoint, chosen: Set<TreePoint>): Double? {
    val below = p.up(-1) in chosen
    val above = p.up() in chosen
    if ((below && above) || (below && p.up(-2) in chosen) || (above && p.up(2) in chosen)) {
      return null
    }
    return if (below || above) .5 else 0.0
  }

  private fun volume(points: Set<TreePoint>): Int =
      (points.maxOf { it.x } - points.minOf { it.x } + 1) *
          (points.maxOf { it.y } - points.minOf { it.y } + 1) *
          (points.maxOf { it.z } - points.minOf { it.z } + 1)

  private fun square(value: Double): Double = value * value
}
