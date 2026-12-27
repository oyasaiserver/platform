package icu.oyasai.citiesskymine.road

import kotlin.math.PI
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RoadGridTest {
  @Test
  fun crossSectionSeparatesOnlyWhiteLinesFromLaneAndSidewalk() {
    val slots = buildOffsetSlots(1, 2, 1, 2)
    val side =
        listOf(
            OffsetZone.LANE,
            OffsetZone.LANE,
            OffsetZone.OUTER_LINE,
            OffsetZone.SIDEWALK,
            OffsetZone.SIDEWALK,
        )
    assertEquals((-5..5).toList(), slots.map { it.offset })
    assertEquals(side.reversed() + OffsetZone.CENTER_LINE + side, slots.map { it.zone })
    assertEquals(listOf(-3, 0, 3), slots.filter { it.zone.isLine() }.map { it.offset })
    assertNull(classifyZone(6, 1, 2, 1, 2))
  }

  @Test
  fun missingOuterBandsDoNotLeavePhantomSlots() {
    assertTrue(buildOffsetSlots(0, 0, 0, 0).isEmpty())
    assertEquals(listOf(OffsetSlot(0, OffsetZone.CENTER_LINE)), buildOffsetSlots(1, 0, 0, 0))
    assertEquals((-2..2).map { OffsetSlot(it, OffsetZone.LANE) }, buildOffsetSlots(0, 3, 0, 0))
  }

  @Test
  fun eastboundGradeFloorsNegativeElevationsAtEachCrossing() {
    val path = walkGrid(-1.5, -2.75, -0.5, 1.5, 0.25, -0.5, PI)
    assertEquals(
        listOf(BlockPos(-1, -3, -1), BlockPos(0, -2, -1), BlockPos(1, -1, -1)),
        path.map { it.pos },
    )
    path.forEach { assertEquals(0.0, it.heading, 1e-9) }
  }

  @Test
  fun leavingAnIntegerBoundaryToTheNorthEntersThePreviousCellImmediately() {
    val path = walkGrid(-0.1, 8.0, 1.0, -0.1, 3.0, -1.5, 0.0)
    assertEquals(
        listOf(BlockPos(-1, 8, 0), BlockPos(-1, 6, -1), BlockPos(-1, 4, -2)),
        path.map { it.pos },
    )
    path.forEach { assertEquals(-PI / 2, it.heading, 1e-9) }
  }

  @Test
  fun diagonalVertexCrossingsVisitNoSideCellsInEitherDirection() {
    val forward = walkGrid(-1.5, 9.0, 1.5, 1.5, 9.0, -1.5, 0.0)
    val reverse = walkGrid(1.5, 9.0, -1.5, -1.5, 9.0, 1.5, 0.0)
    val through =
        listOf(BlockPos(-2, 9, 1), BlockPos(-1, 9, 0), BlockPos(0, 9, -1), BlockPos(1, 9, -2))
    assertEquals(through.drop(1), forward.map { it.pos })
    assertEquals(through.asReversed().drop(1), reverse.map { it.pos })
  }

  @Test
  fun shallowSlopeVisitsAllCrossedCellsAndSkipsTheStart() {
    val path = walkGrid(0.25, 0.0, 0.25, 4.25, 0.0, 1.25, PI)
    val expected = listOf(1 to 0, 2 to 0, 3 to 0, 3 to 1, 4 to 1)
    assertEquals(expected, path.map { it.pos.x to it.pos.z })
  }

  @Test
  fun perpendicularOffsetsAndRepeatedSamplesKeepOneEntryPerCell() {
    val a = PathPoint(-0.5, 2.5, 0.5, 0.0)
    val path = listOf(a, a, a.copy(x = 2.5))
    for (offset in listOf(-2, 0, 2)) {
      val trace = RoadBuilder.traceBlocksForOffset(path, offset, avoidRightAngleCorners = false)
      assertEquals((-1..2).map { BlockPos(it, 2, offset) }, trace.blocks.map { it.pos })
      assertTrue(trace.removedCorners.isEmpty())
    }
  }

  @Test
  fun aVerticalChangeWithinOneCellIsPreservedByTheTrace() {
    val from = PathPoint(0.5, 3.25, 1.5, 0.0)
    val trace = RoadBuilder.traceBlocksForOffset(listOf(from, from.copy(y = 4.0)), 0, true)
    assertEquals(listOf(BlockPos(0, 3, 1), BlockPos(0, 4, 1)), trace.blocks.map { it.pos })
  }

  @Test
  fun onlySmoothedLinesDeferTheRightAngleCellForFilling() {
    val path =
        listOf(
            PathPoint(0.5, 5.0, 0.5, 0.0),
            PathPoint(1.5, 5.0, 0.5, 0.0),
            PathPoint(1.5, 5.0, 1.5, PI / 2),
        )
    val normal = RoadBuilder.traceBlocksForOffset(path, 0, false)
    val smooth = RoadBuilder.traceBlocksForOffset(path, 0, true)
    val corner = BlockPos(1, 5, 0)
    val from = BlockPos(0, 5, 0)
    val to = BlockPos(1, 5, 1)
    assertEquals(listOf(from, corner, to), normal.blocks.map { it.pos })
    assertTrue(normal.removedCorners.isEmpty())
    assertEquals(listOf(from, to), smooth.blocks.map { it.pos })
    assertEquals(corner, smooth.removedCorners.single().pos)
  }
}
