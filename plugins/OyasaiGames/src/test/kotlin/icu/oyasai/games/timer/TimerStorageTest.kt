package icu.oyasai.games.timer

import icu.oyasai.games.timer.model.BarDirection
import icu.oyasai.games.timer.storage.TimerStorage
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TimerStorageTest {
  private val defaultDirection = BarDirection.RIGHT_TO_LEFT

  private fun shouldPersist(
      memberCount: Int,
      direction: BarDirection = defaultDirection,
      blink: Boolean = true,
      hasName: Boolean = false,
  ) =
      TimerStorage.shouldPersist(
          memberCount = memberCount,
          barDirection = direction,
          blinkEnabled = blink,
          defaultBarDirection = defaultDirection,
          defaultBlinkEnabled = true,
          hasName = hasName,
      )

  @Test
  fun soloGroupWithDefaultSettingsIsNotSaved() {
    assertFalse(shouldPersist(memberCount = 1))
  }

  @Test
  fun groupWithSeveralMembersIsSaved() {
    assertTrue(shouldPersist(memberCount = 2))
  }

  @Test
  fun soloGroupWithChangedBarDirectionIsSaved() {
    assertTrue(shouldPersist(memberCount = 1, direction = BarDirection.LEFT_TO_RIGHT))
  }

  @Test
  fun soloGroupWithChangedBlinkIsSaved() {
    assertTrue(shouldPersist(memberCount = 1, blink = false))
  }

  @Test
  fun soloGroupWithNameIsSaved() {
    assertTrue(shouldPersist(memberCount = 1, hasName = true))
  }
}
