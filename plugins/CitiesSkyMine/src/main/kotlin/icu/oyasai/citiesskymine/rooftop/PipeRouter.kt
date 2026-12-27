package icu.oyasai.citiesskymine.rooftop

import java.util.PriorityQueue
import kotlin.math.abs

/** 1マス進む費用は1、向きを変えるとさらに2。設備の接続口の外側を始点・終点とする。 */
internal class PipeRouter(
    private val width: Int,
    private val depth: Int,
    private val passable: BooleanArray,
) {
  private val directions = listOf(Cell(1, 0), Cell(0, 1), Cell(-1, 0), Cell(0, -1))
  private val best = IntArray(passable.size * directions.size)

  private fun index(cell: Cell) = cell.z * width + cell.x

  private fun open(cell: Cell) =
      cell.x in 0 until width && cell.z in 0 until depth && passable[index(cell)]

  private fun distance(a: Cell, b: Cell) = abs(a.x - b.x) + abs(a.z - b.z)

  private inline fun neighbors(cell: Cell, visit: (Cell, Int) -> Unit) {
    directions.forEachIndexed { direction, offset ->
      val next = Cell(cell.x + offset.x, cell.z + offset.z)
      if (open(next)) visit(next, direction)
    }
  }

  /** 最初のポートを立上げ口とし、近い順に既設管へ枝をつなぐ。未接続の端材は置かない。 */
  fun connect(ports: List<Cell>, budget: Int): Set<Cell> {
    val root = ports.firstOrNull() ?: return emptySet()
    if (ports.size < 2 || budget < 2 || !open(root)) return emptySet()

    // 分断された屋上でポートごとに到達不能な領域を全探索しないよう、先に連結成分を求める。
    val reachable = BooleanArray(passable.size)
    val pending = ArrayDeque<Cell>()
    reachable[index(root)] = true
    pending.add(root)
    while (pending.isNotEmpty()) {
      neighbors(pending.removeFirst()) { cell, _ ->
        if (!reachable[index(cell)]) {
          reachable[index(cell)] = true
          pending.add(cell)
        }
      }
    }

    val network = linkedSetOf(root)
    for (port in ports.drop(1).sortedBy { distance(it, root) }) {
      if (network.size == budget) break
      if (!open(port) || !reachable[index(port)] || port in network) continue
      val target = network.minBy { distance(it, port) }
      if (distance(port, target) > budget - network.size) continue
      val branch = route(port, target).takeWhile { it !in network }
      if (branch.size <= budget - network.size) network.addAll(branch)
    }
    return if (network.size > 1) network else emptySet()
  }

  private class Step(
      val cell: Cell,
      val direction: Int,
      val cost: Int,
      val remaining: Int,
      val previous: Step?,
  )

  /** A* の状態には進入方向も含める。同じマスでも次の曲がり方で後続の費用が変わる。 */
  fun route(start: Cell, goal: Cell): List<Cell> {
    if (!open(start) || !open(goal)) return emptyList()
    val queue =
        PriorityQueue(
            compareBy<Step> { it.cost + it.remaining }
                .thenBy { it.remaining }
                .thenBy { index(it.cell) }
                .thenBy { it.direction }
        )
    best.fill(Int.MAX_VALUE)
    fun key(cell: Cell, direction: Int) = index(cell) * directions.size + direction
    best[key(start, 0)] = 0
    queue.add(Step(start, 0, 0, distance(start, goal), null))

    while (queue.isNotEmpty()) {
      val step = queue.remove()
      if (step.cost != best[key(step.cell, step.direction)]) continue
      if (step.cell == goal) {
        return generateSequence(step) { it.previous }.map { it.cell }.toList().asReversed()
      }
      neighbors(step.cell) { next, direction ->
        val turn = step.previous != null && step.direction != direction
        val cost = step.cost + if (turn) 3 else 1
        val key = key(next, direction)
        if (cost < best[key]) {
          best[key] = cost
          queue.add(Step(next, direction, cost, distance(next, goal), step))
        }
      }
    }
    return emptyList()
  }
}
