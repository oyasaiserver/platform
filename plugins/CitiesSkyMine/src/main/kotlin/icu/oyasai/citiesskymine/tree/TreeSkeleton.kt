package icu.oyasai.citiesskymine.tree

import kotlin.math.abs

internal data class TreePoint(val x: Int, val y: Int, val z: Int) : Comparable<TreePoint> {
  override fun compareTo(other: TreePoint): Int =
      compareValuesBy(this, other, { it.x }, { it.y }, { it.z })

  fun up(distance: Int = 1) = TreePoint(x, y + distance, z)
}

internal data class Bud(val point: TreePoint, val angle: Double, val size: Double)

/** Python の round と同じ偶数丸め。 */
internal fun roundEven(value: Double): Int = StrictMath.rint(value).toInt()

/** ボクセルの境界を順にたどり、曲がり角でも必ず面で接する経路を返す。 */
internal fun treePath(start: TreePoint, end: TreePoint): List<TreePoint> {
  class Step(val at: Double, val axis: Int, val sign: Int)
  val steps = ArrayList<Step>()
  val deltas = intArrayOf(end.x - start.x, end.y - start.y, end.z - start.z)
  for ((axis, delta) in deltas.withIndex()) {
    val count = abs(delta)
    for (k in 0 until count) steps += Step((k + .5) / count, axis, if (delta > 0) 1 else -1)
  }
  steps.sortWith(compareBy({ it.at }, { it.axis }))
  val points = arrayListOf(start)
  for (step in steps) {
    val p = points.last()
    points +=
        when (step.axis) {
          0 -> p.copy(x = p.x + step.sign)
          1 -> p.copy(y = p.y + step.sign)
          else -> p.copy(z = p.z + step.sign)
        }
  }
  return points
}

/**
 * 幹・主枝・小枝の経路。
 *
 * 結果は [links] の追加順にも依存するため、順序を保つ Map を使う。乱数を引く順番を変えると同じシードの樹形が変わる。
 */
internal class TreeSkeleton(val rng: PythonRandom, val habit: Habit) {
  val height = rng.randint(habit.height.first, habit.height.last)
  val floor = maxOf(9, roundEven(height * rng.uniform(.42, .47)))
  val top = height - 2
  val radius = (height * rng.uniform(habit.spreadFrom, habit.spreadTo) - 1) / 2
  val phase = rng.random() * 2 * Math.PI
  val spine = ArrayList<TreePoint>()
  val links = LinkedHashMap<TreePoint, MutableSet<TreePoint>>()
  val buds = ArrayList<Bud>()
  val primaries = ArrayList<List<TreePoint>>()
  val twigs = ArrayList<List<TreePoint>>()
  val diagonal = HashMap<TreePoint, TreePoint>()

  // 背の低いポプラでも8本の主枝の付け根の高さを分けられるようにする。
  val firstFork = if (habit == Habit.SPIRE) minOf(floor - 3, top - 14) else floor - 3

  init {
    stem()
    buds += Bud(spine[top], phase, 1.6)
    forks()
    separateRuns()
  }

  private fun linked(a: TreePoint, b: TreePoint): Boolean = links[a]?.contains(b) == true

  /** 枝は付け根だけで接ぐ。他の枝との交差や、上下に重なる横棒になる経路は拒否する。 */
  private fun connect(route: List<TreePoint>): Boolean {
    if (route.size < 2 || route.drop(1).any { it in links }) return false
    for ((a, b) in route.zipWithNext()) {
      if (a.y == b.y && (linked(a.up(-1), b.up(-1)) || linked(a.up(), b.up()))) return false
    }
    for ((a, b) in route.zipWithNext()) {
      if (a.y != b.y && (a.x != b.x || a.z != b.z)) {
        diagonal[a] = b
        diagonal[b] = a
      }
      links.getOrPut(a) { HashSet() } += b
      links.getOrPut(b) { HashSet() } += a
    }
    return true
  }

  private fun detach(route: List<TreePoint>) {
    links.getValue(route[0]) -= route[1]
    for (p in route.drop(1)) links.remove(p)
  }

  private fun stem() {
    var x = 0
    val dx = rng.choice(SIGNS)
    val limit = firstFork - 1
    var step = minOf(rng.randint(2, 3), limit - 3)
    for (y in 0..top) {
      if (y == step && y <= limit) {
        x += dx
        step += if (step + 4 > limit) 3 else rng.randint(3, 4)
      }
      spine += TreePoint(x, y, 0)
      if (y > 0) connect(listOf(spine[y - 1], spine[y]))
    }
  }

  private class Branch(val route: List<TreePoint>, val angle: Double, val size: Double)

  private fun forks() {
    val count = if (habit == Habit.SPIRE) 8 else 6
    val last = maxOf(firstFork + 2 * (count - 1), top - 4)
    val branches = List(count) { primary(it, count, last) }
    for (branch in branches) {
      val fractions =
          when {
            habit == Habit.SPIRE -> listOf(.55)
            height <= 22 -> listOf(.45, .81)
            else -> listOf(.45, .63, .81)
          }
      var sign = rng.choice(SIGNS)
      for (fraction in fractions) {
        var index = roundEven(fraction * (branch.route.size - 1))
        while (branch.route[index] in diagonal) index++
        twig(branch.route[index], branch.angle, sign, branch.size, branch.route.last().y)
        sign = -sign
      }
    }
  }

  private fun primary(i: Int, count: Int, last: Int): Branch {
    val pine = habit == Habit.TIERS
    val t = i.toDouble() / (count - 1)
    val cube = StrictMath.pow(t, 3.0)
    val base = spine[roundEven(firstFork + t * (last - firstFork))]
    val tier = i / 2
    val angle = if (pine) phase + tier * 2.40 + (i % 2) * Math.PI else phase + i * 2.39996
    val span =
        when (habit) {
          Habit.SPIRE -> (radius - 1.25) * (1 - .45 * cube)
          Habit.TIERS -> (radius - .75) * (1 - .36 * tier)
          Habit.SPREADING ->
              (radius - 1.65) * (.92 + .12 * StrictMath.sin(Math.PI * t) - .32 * cube)
        }
    val reach = maxOf(1.2, span * rng.uniform(.93, 1.06))
    val y =
        if (pine) minOf(top, floor + tier * 4 + 1)
        else minOf(top, maxOf(floor, base.y + maxOf(2, roundEven(reach * .75))))
    val h = base.y
    val tip =
        TreePoint(
            base.x + roundEven(StrictMath.cos(angle) * reach),
            y,
            base.z + roundEven(StrictMath.sin(angle) * reach * .91),
        )
    val flat = treePath(base, tip.copy(y = h))
    val elbow = listOf(base) + treePath(flat[1], tip)
    var route = elbow
    if (habit == Habit.SPREADING && y > h) {
      route = listOf(base, flat[1]) + treePath(flat[1].up(), tip)
    }
    // 太い下部には斜めの立ち上がりを残し、両端は上下で接するようにする。
    if (i < 3 && y - h >= 3 && flat.size in 3..2 * (y - h)) {
      val k = (1..2).firstOrNull { it + 1 < flat.size && flat[it].x != flat[it + 1].x } ?: 1
      // 片腕の継ぎ目は幹の傾きと同じ面に揃える。
      if (flat[k].x != flat[k + 1].x) {
        route =
            flat.take(k + 1) +
                listOf(flat[k].up(), flat[k + 1].up(2)) +
                treePath(flat[k + 1].up(3), tip)
      }
    }
    if (!connect(route)) {
      route = elbow
      check(connect(route)) { "primary branch is blocked: $base -> $tip" }
    }
    primaries += route
    val size =
        when {
          habit == Habit.SPIRE -> 1.65
          pine -> 2.80 - 1.25 * t
          height <= 21 -> 2.48
          else -> 2.32
        }
    buds += Bud(tip, angle, size)
    return Branch(route, angle, size)
  }

  /** 奥行きの違う隣り合った横枝も、正面から見ると重なって見える。 */
  private fun overlaps(route: List<TreePoint>): Boolean =
      route.zipWithNext().any { (a, b) ->
        a.y == b.y &&
            SIGNS.any { offset ->
              val dx = if (a.x == b.x) offset else 0
              val dz = offset - dx
              SIGNS.any { dy ->
                linked(
                    TreePoint(a.x + dx, a.y + dy, a.z + dz),
                    TreePoint(b.x + dx, b.y + dy, b.z + dz),
                )
              }
            }
      }

  private fun twig(base: TreePoint, angle: Double, side: Int, size: Double, level: Int) {
    var sign = side
    val y = base.y
    for (attempt in 0 until 6) {
      val a = angle + sign * rng.uniform(.78, 1.56)
      val reach = rng.uniform(1.34, 2.06)
      var h = maxOf(minOf(level, y + 3), y + rng.randint(1, 3))
      if (habit == Habit.TIERS) h = maxOf(y + 2, level + rng.choice(listOf(0, 1, 1)))
      h = minOf(top, maxOf(floor, y + 1, h))
      val tip =
          TreePoint(
              base.x + roundEven(StrictMath.cos(a) * reach),
              h,
              base.z + roundEven(StrictMath.sin(a) * reach),
          )
      var route = treePath(base, tip)
      // 立ち上がる位置をずらし、枝先を細く見せる。
      if (attempt % 2 == 1) {
        val flat = treePath(base, tip.copy(y = y))
        val split = maxOf(1, flat.size - 2)
        route =
            flat.take(split) +
                treePath(flat[split], flat[split].copy(y = h)) +
                flat.drop(split + 1).map { it.copy(y = h) }
      }
      if ((attempt >= 2 || !overlaps(route)) && connect(route)) {
        twigs += route
        buds += Bud(tip, a, size * .88)
        return
      }
      if (attempt % 2 == 1) sign = -sign
    }
  }

  private data class Bar(val axis: Int, val across: Int, val y: Int)

  /** 正面（axis 0）と側面（axis 2）から見て、上下に隣り合う横棒の組と重なり数。 */
  private fun projectedPairs(): Map<Bar, Int> {
    val (walls, plates) = treeSections(this)
    val bars = HashMap<Bar, Int>()
    for ((p, near) in links) {
      if (p in walls || p in plates) continue
      // 枝先の横向きゲートは端点の外側にも張り出して見える。
      val end = near.size == 1
      if (p.copy(x = p.x + 1) in near || (end && p.copy(x = p.x - 1) in near)) {
        bars.merge(Bar(0, p.x, p.y), 1, Int::plus)
      }
      if (p.copy(z = p.z + 1) in near || (end && p.copy(z = p.z - 1) in near)) {
        bars.merge(Bar(2, p.z, p.y), 1, Int::plus)
      }
    }
    val pairs = HashMap<Bar, Int>()
    for ((bar, n) in bars) bars[bar.copy(y = bar.y + 1)]?.let { pairs[bar] = n * it }
    return pairs
  }

  private fun columns(route: List<TreePoint>): Int =
      (2 until route.size).count { route[it - 2].y + 2 == route[it].y }

  /** 重なる組数、正面から見える組数、奥行き方向の重なり、縦の連なり、枝先の移動の順に小さくする。 */
  private fun cost(pairs: Map<Bar, Int>, route: List<TreePoint>, tip: TreePoint): List<Int> =
      listOf(
          pairs.size,
          pairs.keys.count { it.axis == 0 },
          pairs.values.sum(),
          columns(route),
          if (route.last() != tip) 1 else 0,
      )

  /** まず段の位置をずらし、はしご状の重なりが残る場合だけ枝先を曲げる。 */
  private fun separateRuns() {
    var pairs = projectedPairs()
    for (i in twigs.indices) {
      val twig = twigs[i]
      val overlap = twig.any { p ->
        (0..1).any { d -> Bar(0, p.x, p.y - d) in pairs || Bar(2, p.z, p.y - d) in pairs }
      }
      if (!overlap && columns(twig) == 0) continue
      var best = twig
      var bestCost = cost(pairs, twig, twig.last())
      detach(twig)
      for (candidate in shiftedTwigs(twig, bestCost[0] > 0)) {
        if (!connect(candidate)) continue
        twigs[i] = candidate
        val trial = projectedPairs()
        val score = cost(trial, candidate, twig.last())
        if (isLess(score, bestCost)) {
          best = candidate
          bestCost = score
          pairs = trial
        }
        detach(candidate)
      }
      check(connect(best)) { "twig cannot be restored: $best" }
      twigs[i] = best
      val index = 1 + primaries.size + i
      buds[index] = buds[index].copy(point = best.last())
    }
  }

  private fun isLess(a: List<Int>, b: List<Int>): Boolean {
    for (i in a.indices) if (a[i] != b[i]) return a[i] < b[i]
    return false
  }

  private companion object {
    val SIGNS = listOf(-1, 1)
  }
}

/** 上昇と水平移動の順番を入れ替えた経路。枝先は元の位置の近くに留める。 */
private fun shiftedTwigs(twig: List<TreePoint>, bend: Boolean): Sequence<List<TreePoint>> =
    sequence {
      val base = twig.first()
      val tip = twig.last()
      var offsets = listOf(0 to 0)
      if (bend) {
        offsets =
            (-2..2)
                .flatMap { u -> (-2..2).map { v -> u to v } }
                .filter { (u, v) ->
                  u * u + v * v in 1..5 && u * (tip.x - base.x) + v * (tip.z - base.z) >= 0
                }
                .map { (u, v) -> base.x + u - tip.x to base.z + v - tip.z }
                .sortedBy { (dx, dz) -> dx * dx + dz * dz }
      }
      for ((dx, dz) in offsets) {
        val flat = treePath(base.copy(y = tip.y), TreePoint(tip.x + dx, tip.y, tip.z + dz)).drop(1)
        val length = flat.size + tip.y - base.y
        for (slots in combinations(length, flat.size)) {
          val route = arrayListOf(base)
          var used = 0
          for (i in 0 until length) {
            val p = route.last()
            route +=
                if (used < slots.size && slots[used] == i) flat[used++].copy(y = p.y) else p.up()
          }
          if (route != twig) yield(route)
        }
      }
    }

/** 0 until n から k 個を選ぶ組み合わせを辞書順に返す。 */
private fun combinations(n: Int, k: Int): Sequence<IntArray> = sequence {
  if (k > n) return@sequence
  val slots = IntArray(k) { it }
  while (true) {
    yield(slots.copyOf())
    var i = k - 1
    while (i >= 0 && slots[i] == n - k + i) i--
    if (i < 0) return@sequence
    slots[i]++
    for (j in i + 1 until k) slots[j] = slots[j - 1] + 1
  }
}

internal data class TreeSections(val walls: Set<TreePoint>, val plates: Set<TreePoint>)

/** 太さは経路上の距離で決める。空間的に近いだけの枝は区別する。 */
internal fun treeSections(tree: TreeSkeleton): TreeSections {
  val links = tree.links
  val budget = (.35 * links.size).toInt()
  val trunkTop = tree.floor + .45 * (tree.top - tree.floor)
  val walls = tree.spine.filterTo(HashSet()) { it.y <= trunkTop }
  walls += tree.diagonal.keys
  for (route in tree.primaries) walls += route.take(2)

  fun levelWalls(p: TreePoint, y: Int) = links.getValue(p).filter { it.y == y && it in walls }

  // 横につながる壁は1辺までにする。
  fun extend(p: TreePoint) {
    val adjacent = levelWalls(p, p.y)
    if (adjacent.size > 1 || adjacent.any { levelWalls(it, p.y).isNotEmpty() }) return
    walls += p
  }

  // 個々の枝を延ばす前に、すべての付け根へ壁を配る。
  val ratio = if (tree.habit == Habit.SPIRE) .35 else .5
  tree.primaries
      .flatMap { route ->
        val end = route.size - 1
        (2..roundEven(ratio * end)).map { it.toDouble() / end to route[it] }
      }
      .sortedWith(compareBy({ it.first }, { it.second }))
      .forEach { (_, p) -> if (walls.size < budget) extend(p) }
  for (route in tree.twigs.sortedBy { it.first().y }) {
    if (walls.size >= budget) break
    if (route[0] in walls && route.size >= 4) extend(route[1])
  }
  for (route in tree.primaries) {
    for (p in route.subList(2, maxOf(2, route.size - 1))) {
      if (walls.size < budget && p !in walls && links.getValue(p).any { it in walls }) extend(p)
    }
  }
  // 平らな枝先は少しだけ。枝に沿って板を並べない。
  val plates =
      links.entries
          .filter { (p, near) -> p !in walls && near.size == 1 && near.first().y == p.y }
          .map { it.key }
          .sortedWith(compareBy({ -it.y }, { it }))
          .take(roundEven(.02 * links.size))
          .toSet()
  return TreeSections(walls, plates)
}
