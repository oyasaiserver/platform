package me.ankokunsan.entityPose

import kotlin.test.Test
import kotlin.test.assertEquals

class PartNavigationTest {
  @Test
  fun standControlsVisitEachAxisBeforeTheNextLimbAndWrapAfterTranslation() {
    val limbs = listOf("HEAD", "BODY", "LEFT_ARM", "RIGHT_ARM", "LEFT_LEG", "RIGHT_LEG")
    val poses = limbs.flatMap { limb -> listOf("${limb}_X", "${limb}_Y", "${limb}_Z") }
    val expected = poses + listOf("ALL", "X", "Y", "Z")
    val forward = generateSequence(StandPart.HEAD_X) { it.next() }.take(expected.size + 1)
    assertEquals(expected + expected.first(), forward.map { it.name }.toList())
    val reverse = generateSequence(StandPart.Z) { it.prev() }.take(expected.size + 1)
    assertEquals(expected.reversed() + expected.last(), reverse.map { it.name }.toList())
  }

  @Test
  fun entityControlsSwitchFromSittingToCoordinatesAndWrapThroughInversion() {
    val forward = generateSequence(EntiPart.SITTING) { it.next() }.take(8)
    assertEquals(
        listOf(
            EntiPart.SITTING,
            EntiPart.X,
            EntiPart.Y,
            EntiPart.Z,
            EntiPart.HAN,
            EntiPart.ALL,
            EntiPart.HEAD,
            EntiPart.SITTING,
        ),
        forward.toList(),
    )
    val reverse = generateSequence(EntiPart.SITTING) { it.prev() }.take(8)
    assertEquals(forward.toList().asReversed(), reverse.toList())
  }
}
