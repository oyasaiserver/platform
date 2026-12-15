package icu.oyasai.games.timer

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TimeAdjustmentsTest {
  @Test
  fun revertsTimeAddedDuringPomodoro() {
    val adjustments = TimeAdjustments()
    // 25分の作業中（残り20分）に +1分 を2回
    adjustments.record(TimerSeconds(1500, 1200, 0), TimerSeconds(1560, 1260, 60))
    adjustments.record(TimerSeconds(1560, 1260, 60), TimerSeconds(1620, 1320, 120))

    // そのあと30秒進んでから取り消す
    val reverted = adjustments.revert(TimerSeconds(1620, 1290, 120))

    assertEquals(TimerSeconds(1500, 1170, 0), reverted)
    assertTrue(adjustments.isEmpty)
  }

  @Test
  fun revertsSubtractedTime() {
    val adjustments = TimeAdjustments()
    adjustments.record(TimerSeconds(300, 200, 300), TimerSeconds(240, 140, 240))
    assertFalse(adjustments.isEmpty)

    assertEquals(TimerSeconds(300, 200, 300), adjustments.revert(TimerSeconds(240, 140, 240)))
  }

  @Test
  fun keepsAtLeastOneSecondWhenAddedTimeWasAlreadyUsed() {
    val adjustments = TimeAdjustments()
    adjustments.record(TimerSeconds(60, 10, 0), TimerSeconds(660, 610, 600))

    val reverted = adjustments.revert(TimerSeconds(660, 100, 600))

    assertEquals(1L, reverted.remaining)
    assertEquals(60L, reverted.total)
  }

  @Test
  fun startsEmpty() {
    assertTrue(TimeAdjustments().isEmpty)
  }
}
