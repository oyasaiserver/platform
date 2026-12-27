package icu.oyasai.citiesskymine.rooftop

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PipeRouterTest {
  @Test
  fun twoExtraStepsAvoidTwoAdditionalTurns() {
    val grid =
        listOf(
            ".........",
            "......#..",
            "......#..",
            "..#...#..",
            "..#......",
            "..#......",
            ".........",
        )
    val router = PipeRouter(9, 7, BooleanArray(63) { grid[it / 9][it % 9] == '.' })
    val path = router.route(Cell(0, 3), Cell(8, 3))
    assertEquals(Cell(0, 3), path.first())
    assertEquals(Cell(8, 3), path.last())
    assertTrue(path.all { grid[it.z][it.x] == '.' })
    val moves = path.zipWithNext { a, b -> Cell(b.x - a.x, b.z - a.z) }
    assertTrue(moves.all { abs(it.x) + abs(it.z) == 1 })
    // 中央の隙間経由は12歩・4回曲がる。外を回る14歩・2回のほうが総費用が小さい。
    assertEquals(14, moves.size)
    assertEquals(2, moves.zipWithNext().count { (a, b) -> a != b })
  }

  @Test
  fun unreachableOrBlockedTargetsLeaveNoPartialPipes() {
    val router = PipeRouter(7, 3, BooleanArray(21) { it % 7 != 3 })
    val root = Cell(0, 0)
    val farSide = Cell(6, 0)
    assertTrue(router.route(root, farSide).isEmpty())
    assertTrue(router.route(root, Cell(3, 0)).isEmpty())
    assertTrue(router.route(Cell(-1, 0), root).isEmpty())
    assertTrue(router.connect(listOf(root, farSide), 100).isEmpty())
    val ports = listOf(root, farSide, Cell(2, 2))
    assertTrue(router.connect(ports, 4).isEmpty())
    val connected = router.connect(ports, 5)
    assertEquals(5, connected.size)
    assertTrue(root in connected && Cell(2, 2) in connected && farSide !in connected)
  }

  @Test
  fun branchesShareExistingPipeAndDoNotDuplicateCells() {
    val router = PipeRouter(6, 5, BooleanArray(30) { true })
    val ports = listOf(Cell(0, 0), Cell(5, 0), Cell(3, 4), Cell(5, 0))
    val expected = (0..5).map { Cell(it, 0) } + (1..4).map { Cell(3, it) }
    assertEquals(expected.toSet(), router.connect(ports, 10))
  }
}
