package icu.oyasai.citiesskymine.slabstairs

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import org.bukkit.block.BlockFace

class RampGeometryTest {
  @Test
  fun transitionsRoundHalfwayTowardTheNextBlock() {
    assertEquals(listOf(5), symmetricSegments(5, 1))
    assertEquals(listOf(3, 2), symmetricSegments(5, 2))
    assertEquals(listOf(3, 2, 3), symmetricSegments(8, 3))
    assertEquals(listOf(2, 1, 2, 1), symmetricSegments(6, 4))
    assertEquals(listOf(1, 1, 1, 1), symmetricSegments(4, 4))
  }

  @Test
  fun bothSteepAndShallowRunsConsumeEveryBlockExactlyOnce() {
    // The longer of the two endpoint-inclusive axes supplies the blocks.
    for (length in 1..96) for (count in 1..length) {
      val segments = symmetricSegments(length, count)
      assertEquals(count, segments.size)
      assertEquals(length, segments.sum())
      assertTrue(segments.min() >= 1)
      assertTrue(segments.max() - segments.min() <= 1)
    }
  }

  @Test
  fun veryLongRunsKeepTheMiddleBoundaryInRange() {
    assertEquals(listOf(1_073_741_824, 1_073_741_823), symmetricSegments(Int.MAX_VALUE, 2))
  }

  @Test
  fun nonPositiveRunAndSegmentCountsAreInvalid() {
    for (invalid in listOf(0, -1, Int.MIN_VALUE)) {
      assertFailsWith<IllegalArgumentException> { symmetricSegments(invalid, 1) }
      assertFailsWith<IllegalArgumentException> { symmetricSegments(1, invalid) }
    }
  }

  private fun profile(length: Int, dy: Int) =
      List(length) { horizontalSegmentShape(it, length, dy) }

  @Test
  fun flatSegmentsStayAtTheBottomEvenForOneBlock() {
    for (length in listOf(1, 2, 5)) {
      assertEquals(List(length) { RampShape.HALF_BOTTOM }, profile(length, 0))
    }
  }

  @Test
  fun oddRunsUseOneCentralStairAndReverseWhenDescending() {
    val ascending =
        listOf(
            RampShape.HALF_BOTTOM,
            RampShape.HALF_BOTTOM,
            RampShape.STAIRS,
            RampShape.HALF_TOP,
            RampShape.HALF_TOP,
        )
    assertEquals(ascending, profile(5, 3))
    assertEquals(ascending.reversed(), profile(5, -3))
    assertEquals(listOf(RampShape.STAIRS), profile(1, -1))
  }

  @Test
  fun evenRunsSwitchSlabHalvesWithoutInsertingAStair() {
    val ascending = listOf(RampShape.HALF_BOTTOM, RampShape.HALF_TOP)
    assertEquals(ascending, profile(2, 1))
    assertEquals(ascending.reversed(), profile(2, -1))
  }

  @Test
  fun dominantAxisAndTieBreakDetermineTheUphillFace() {
    assertEquals(BlockFace.NORTH, stairFacing(1, -3, 2))
    assertEquals(BlockFace.SOUTH, stairFacing(-2, 4, 2))
    assertEquals(BlockFace.WEST, stairFacing(-4, 1, 2))
    assertEquals(BlockFace.EAST, stairFacing(2, -2, 2))
    assertEquals(BlockFace.WEST, stairFacing(-2, 2, 2))
    assertEquals(BlockFace.NORTH, stairFacing(-2, 4, -2))
    assertEquals(BlockFace.WEST, stairFacing(2, -2, -2))
  }
}
