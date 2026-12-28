package com.baakun.dynamicprofile.model

import kotlin.test.Test
import kotlin.test.assertEquals

class LevelThresholdTest {
  private fun level(exp: Int) = Calculator.calculateLv(exp, 2_000, 70_000)

  private fun threshold(level: Int) = Calculator.getExpFromLevel(level, 2_000, 70_000)

  @Test
  fun firstLevelsBeginAtTheirExactExperienceThresholds() {
    assertEquals(0, level(-1))
    assertEquals(0, level(0))
    for ((expected, experience) in listOf(1 to 8_000, 2 to 18_000, 3 to 30_000, 4 to 44_000)) {
      assertEquals(experience, threshold(expected))
      assertEquals(expected - 1, level(experience - 1))
      assertEquals(expected, level(experience))
      assertEquals(expected, level(experience + 1))
    }
  }

  @Test
  fun capAppliesAtSeventyThousandAndStaysFlat() {
    // Levels 1..31 cost 8,000 through 68,000, averaging 38,000 each.
    assertEquals(1_178_000, threshold(31))
    assertEquals(1_248_000, threshold(32))
    assertEquals(1_318_000, threshold(33))
    assertEquals(32, level(1_317_999))
    assertEquals(33, level(1_318_000))
  }

  @Test
  fun aCapBetweenTwoIncrementsClipsTheNextLevelCost() {
    val thresholds = listOf(0, 12, 27, 43, 59, 75)
    thresholds.forEachIndexed { level, exp ->
      assertEquals(exp, Calculator.getExpFromLevel(level, 3, 16))
      assertEquals(level, Calculator.calculateLv(exp, 3, 16))
      assertEquals(level, Calculator.calculateLv(exp + 1, 3, 16))
    }
  }

  @Test
  fun capCanApplyStartingAtTheFirstLevel() {
    assertEquals(0, Calculator.getExpFromLevel(-1, 3, 1))
    assertEquals(0, Calculator.getExpFromLevel(0, 3, 1))
    assertEquals(41, Calculator.getExpFromLevel(41, 3, 1))
    assertEquals(41, Calculator.calculateLv(41, 3, 1))
  }

  @Test
  fun largestRepresentableExperienceStillHasAReachableFloor() {
    assertEquals(30_692, level(Int.MAX_VALUE))
    assertEquals(2_147_448_000, threshold(30_692))
    assertEquals(30_691, level(2_147_447_999))
    assertEquals(30_692, level(2_147_448_000))
  }
}
