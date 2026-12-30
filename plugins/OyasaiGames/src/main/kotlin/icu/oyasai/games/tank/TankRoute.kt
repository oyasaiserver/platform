package icu.oyasai.games.tank

import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max

/** x,z はブロック座標（中心は +0.5）、y は履帯の下端。 */
internal data class RouteCell(val x: Int, val y: Int, val z: Int)

internal fun interface TankTerrain {
  fun solid(x: Int, y: Int, z: Int): Boolean
}

/**
 * 直進とその場旋回で走れる道を、向きも区別して探す。4 方向の重み付き A*。 旋回に時間がかかるので折り返しや小刻みな曲がり角を避け、最短距離より早く道を見つけることを優先する。
 * 地形の読み取りは呼び出し元のスレッドで advance の間だけ行い、記録は 1 経路で使い捨てる。
 */
internal class TankRoute(
    spec: TankSpec,
    start: RouteCell,
    private val startYaw: Double,
    private val goal: RouteCell,
    private val terrain: TankTerrain,
) {
  private enum class Heading(val dx: Int, val dz: Int, val yaw: Double) {
    SOUTH(0, 1, 0.0),
    WEST(-1, 0, 90.0),
    NORTH(0, -1, 180.0),
    EAST(1, 0, -90.0),
  }

  private data class State(val cell: RouteCell, val heading: Heading?)

  private class Node(val state: State, val cost: Int, val remaining: Int, val parent: Node?) {
    val priority = cost + 2 * remaining
  }

  // 同コストの候補を調べる順序も、左右反転した経路では東西を入れ替える。
  private val directions =
      if (goal.x < start.x || (goal.x == start.x && start.x > 0)) WESTWARD else Heading.entries
  private val open = PriorityQueue(compareBy<Node> { it.priority }.thenBy { it.remaining })
  private val costs = HashMap<State, Int>()
  private var left = MAX_EXPANSIONS
  private var closest: Node? = null
  private var junction: Node? = null
  private var result: List<RouteCell>? = null

  // 停止位置・操舵角のずれで隣の壁や瓦礫に掛からないよう、両側に余裕を取る。
  private val trackEdge = reach(spec.width / 2)
  private val halfWidth = reach(spec.width / 2 + CLEARANCE)
  private val halfLength = reach(spec.length / 2)
  private val height = ceil(spec.height).toInt()
  private val yawStep = spec.hullTurnDegPerSec / 20

  // 外接円の各列で、ブロックの最も近い点が円内にある範囲を一度だけ計算する。
  private val turnRadius = hypot(spec.width, spec.length) / 2 + 0.32
  private val turnReach = reach(turnRadius)
  private val turnSpan =
      IntArray(turnReach + 1) { dx ->
        val near = max(0.0, dx - 0.5)
        reach(kotlin.math.sqrt(turnRadius * turnRadius - near * near))
      }

  init {
    offer(State(start, null), 0, null)
  }

  /** 行き止まりや探索打ち切り時にも、通れると確認した範囲だけ前進できる。 */
  fun approach(): List<RouteCell> {
    val stop = closest ?: return emptyList()
    // まだ先が長ければ、次の探索で方向を変えられる場所までに留める。
    val turn = junction
    return path(if (stop.remaining > 12 && turn?.parent != null) turn else stop)
  }

  private fun path(node: Node) =
      generateSequence(node) { it.parent }.map { it.state.cell }.toList().asReversed()

  /** 未完なら null、行き止まり・上限到達なら空、成功なら出発地を含む 1 マスずつの経路。 */
  fun advance(budget: Int): List<RouteCell>? {
    result?.let {
      return it
    }
    repeat(budget.coerceIn(0, MAX_BATCH)) {
      val node = open.poll() ?: return finish(emptyList())
      left--
      // より安い経路が後から入った場合も、古い候補を取り出す処理を予算に数える。
      if (node.cost == costs[node.state]) {
        val at = node.state.cell
        if (node.remaining < (closest?.remaining ?: Int.MAX_VALUE)) closest = node
        if (node.remaining == 0 && abs(at.y - goal.y) <= 1) return finish(path(node))
        expand(node)
      }
      if (left == 0 || open.isEmpty()) return finish(emptyList())
    }
    return null
  }

  private fun finish(path: List<RouteCell>): List<RouteCell> {
    result = path
    return path
  }

  private fun offer(state: State, cost: Int, parent: Node?) {
    if (cost >= (costs[state] ?: Int.MAX_VALUE)) return
    costs[state] = cost
    val remaining = abs(state.cell.x - goal.x) + abs(state.cell.z - goal.z)
    open.add(Node(state, cost, remaining, parent))
  }

  private fun expand(node: Node) {
    val at = node.state.cell
    val yaw = node.state.heading?.yaw ?: startYaw
    val turn = canTurn(at)
    if (turn && node.remaining < (junction?.remaining ?: Int.MAX_VALUE)) junction = node
    // 遠い目的地が前方なら、出発直後にその場で旋回するより、まず空いた車線を進む。
    val forwardStart =
        node.parent == null &&
            node.remaining > 24 &&
            (goal.x - at.x) * TankRules.forwardX(yaw) + (goal.z - at.z) * TankRules.forwardZ(yaw) >
                0
    for (dir in directions) {
      val angle = abs(TankRules.wrapYaw(dir.yaw - yaw))
      val straight = angle <= yawStep
      if (!straight && !turn) continue
      val next = step(at, dir) ?: continue
      val startPenalty = if (forwardStart && !straight) 4 else 0
      val penalty = if (straight) 0 else if (angle > 135) 16 else 8
      offer(
          State(next, dir),
          node.cost +
              1 +
              startPenalty +
              penalty +
              edgeCost(next, dir) +
              if (next.y > at.y) 6 else 0,
          node,
      )
    }
  }

  // 両側の余裕が同じなら、さらに外側にも壁がない車線を優先する。
  private fun edgeCost(at: RouteCell, dir: Heading): Int {
    // 片側の外に障害物があっても、反対側の路肩の方が近ければそちらを優先する。
    for (side in -1..1 step 2) {
      val shoulder = halfWidth * side
      if (column(at.x + dir.dz * shoulder, at.y, at.z - dir.dx * shoulder).low > at.y) return 8
    }
    for (side in -1..1 step 2) {
      val offset = (halfWidth + 1) * side
      val x = at.x + dir.dz * offset
      val z = at.z - dir.dx * offset
      if (column(x, at.y, z).low > at.y) return 3
    }
    return 0
  }

  /** 同じ高さから調べた列を隣のマスや別方向からも使う。low, high は車体下端を置ける範囲。 */
  private data class Column(val low: Int, val high: Int)

  private val columns = HashMap<RouteCell, Column>()

  private fun column(x: Int, y: Int, z: Int): Column {
    val key = RouteCell(x, y, z)
    return columns.getOrPut(key) {
      for (dy in 1 until height) if (terrain.solid(x, y + dy, z)) return@getOrPut BLOCKED
      val low =
          when {
            terrain.solid(x, y, z) -> y + 1
            terrain.solid(x, y - 1, z) -> y
            terrain.solid(x, y - 2, z) -> y - 1
            else -> Int.MIN_VALUE
          }
      Column(low, if (terrain.solid(x, y + height, z)) y else y + 1)
    }
  }

  private fun canTurn(at: RouteCell): Boolean {
    for (dx in -turnReach..turnReach) {
      val dz = turnSpan[abs(dx)]
      for (z in at.z - dz..at.z + dz) {
        if (column(at.x + dx, at.y, z).low > at.y) return false
      }
    }
    return true
  }

  private fun step(at: RouteCell, dir: Heading): RouteCell? {
    val x = at.x + dir.dx
    val z = at.z + dir.dz
    val rx = if (dir.dx == 0) halfWidth else halfLength
    val rz = if (dir.dx == 0) halfLength else halfWidth
    // 先端が段差に触れた時点で上がり、後端まで通り過ぎたら下がる。支えのない崖は進まない。
    var floor = Int.MIN_VALUE
    var ceiling = at.y + 1
    var shoulder = Int.MIN_VALUE
    for (bx in x - rx..x + rx) {
      for (bz in z - rz..z + rz) {
        val space = column(bx, at.y, bz)
        // 余白だけにある瓦礫は実際の履帯の支えにならない。そこに乗って旋回する経路を除く。
        val lateral = if (dir.dx == 0) abs(bx - x) else abs(bz - z)
        if (lateral > trackEdge) shoulder = maxOf(shoulder, space.low)
        else floor = maxOf(floor, space.low)
        ceiling = minOf(ceiling, space.high)
        if (floor > ceiling) return null
      }
    }
    if (floor == Int.MIN_VALUE || shoulder > floor + 1) return null
    // 段差の手前で後端だけが低い天井に当たる場合も登れない。
    if (floor > at.y) {
      for (i in -halfWidth..halfWidth) {
        val bx = at.x - dir.dx * halfLength + dir.dz * i
        val bz = at.z - dir.dz * halfLength + dir.dx * i
        if (column(bx, at.y, bz).high < floor) return null
      }
    }
    return RouteCell(x, floor, z)
  }

  private companion object {
    val WESTWARD = listOf(Heading.SOUTH, Heading.EAST, Heading.NORTH, Heading.WEST)
    const val CLEARANCE = 0.2
    const val MAX_EXPANSIONS = 2048
    const val MAX_BATCH = 16
    val BLOCKED = Column(Int.MAX_VALUE, Int.MIN_VALUE)

    fun reach(radius: Double) = ceil(radius - 0.5).toInt()
  }
}
