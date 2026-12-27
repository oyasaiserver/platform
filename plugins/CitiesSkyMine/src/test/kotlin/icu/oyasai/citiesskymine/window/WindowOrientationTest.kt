package icu.oyasai.citiesskymine.window

import kotlin.test.Test
import kotlin.test.assertEquals
import org.bukkit.block.BlockFace

class WindowOrientationTest {
  @Test
  fun positiveOffsetsPointToThePlayersLeftInEveryCardinalDirection() {
    assertEquals(BlockFace.WEST, lateralPositiveFace(BlockFace.NORTH))
    assertEquals(BlockFace.NORTH, lateralPositiveFace(BlockFace.EAST))
    assertEquals(BlockFace.EAST, lateralPositiveFace(BlockFace.SOUTH))
    assertEquals(BlockFace.SOUTH, lateralPositiveFace(BlockFace.WEST))
  }

  @Test
  fun oneColumnFrameFacesForward() {
    for (front in listOf(BlockFace.WEST, BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH)) {
      assertEquals(front, trapdoorFace(0, 0, 0, front, lateralPositiveFace(front)))
    }
  }

  @Test
  fun oddWidthIncludesTheCenterOnTheLowerOffsetSide() {
    val faces = (-2..2).map { trapdoorFace(it, -2, 2, BlockFace.SOUTH, BlockFace.EAST) }
    assertEquals(
        listOf(BlockFace.EAST, BlockFace.EAST, BlockFace.EAST, BlockFace.WEST, BlockFace.WEST),
        faces,
    )
  }

  @Test
  fun evenWidthsSplitAtTheNegativeHalfBlock() {
    for (halfWidth in 1..8) {
      val left = -halfWidth
      val right = halfWidth - 1
      val faces =
          (left..right).map { trapdoorFace(it, left, right, BlockFace.WEST, BlockFace.SOUTH) }
      assertEquals(List(halfWidth) { BlockFace.SOUTH } + List(halfWidth) { BlockFace.NORTH }, faces)
    }
  }
}
