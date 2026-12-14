package icu.oyasai.games.timer

import icu.oyasai.games.timer.model.TimerZone
import icu.oyasai.games.timer.pomodoro.PomodoroPhase
import icu.oyasai.games.timer.pomodoro.PomodoroSession
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class TimerLogicTest {
  @Test
  fun testZoneTransitions() {
    assertEquals(TimerZone.ZONE_4, TimerZone.fromRatio(1.0))
    assertEquals(TimerZone.ZONE_4, TimerZone.fromRatio(0.8))
    assertEquals(TimerZone.ZONE_3, TimerZone.fromRatio(0.75))
    assertEquals(TimerZone.ZONE_3, TimerZone.fromRatio(0.6))
    assertEquals(TimerZone.ZONE_2, TimerZone.fromRatio(0.50))
    assertEquals(TimerZone.ZONE_2, TimerZone.fromRatio(0.3))
    assertEquals(TimerZone.ZONE_1, TimerZone.fromRatio(0.25))
    assertEquals(TimerZone.ZONE_1, TimerZone.fromRatio(0.1))
    assertEquals(TimerZone.FINISHED, TimerZone.fromRatio(0.0))
  }

  @Test
  fun testPomodoroCycle() {
    val session =
        PomodoroSession(
            workMinutes = 25,
            shortBreakMinutes = 5,
            longBreakMinutes = 20,
            totalCycles = 4,
        )

    // サイクル 1: 作業 -> 短休憩
    assertEquals(PomodoroPhase.WORK, session.currentPhase)
    assertEquals(1, session.currentCycle)
    assertEquals(25 * 60L, session.getCurrentDurationSeconds())

    assertEquals(PomodoroPhase.SHORT_BREAK, session.advance())
    assertEquals(1, session.currentCycle)
    assertEquals(5 * 60L, session.getCurrentDurationSeconds())

    // サイクル 2: 作業 -> 短休憩
    assertEquals(PomodoroPhase.WORK, session.advance())
    assertEquals(2, session.currentCycle)
    assertEquals(PomodoroPhase.SHORT_BREAK, session.advance())
    assertEquals(2, session.currentCycle)

    // サイクル 3: 作業 -> 短休憩
    assertEquals(PomodoroPhase.WORK, session.advance())
    assertEquals(3, session.currentCycle)
    assertEquals(PomodoroPhase.SHORT_BREAK, session.advance())
    assertEquals(3, session.currentCycle)

    // サイクル 4: 作業 -> 長休憩
    assertEquals(PomodoroPhase.WORK, session.advance())
    assertEquals(4, session.currentCycle)
    assertEquals(PomodoroPhase.LONG_BREAK, session.advance())
    assertEquals(20 * 60L, session.getCurrentDurationSeconds())

    // 完了
    assertNull(session.advance())
    assertEquals(true, session.isCompleted)
  }

  @Test
  fun testBarDirectionToggleAndParse() {
    val rtl = icu.oyasai.games.timer.model.BarDirection.RIGHT_TO_LEFT
    val ltr = icu.oyasai.games.timer.model.BarDirection.LEFT_TO_RIGHT

    assertEquals(ltr, rtl.toggle())
    assertEquals(rtl, ltr.toggle())

    assertEquals(rtl, icu.oyasai.games.timer.model.BarDirection.parse("right"))
    assertEquals(rtl, icu.oyasai.games.timer.model.BarDirection.parse("RIGHT_TO_LEFT"))
    assertEquals(ltr, icu.oyasai.games.timer.model.BarDirection.parse("left"))
    assertEquals(ltr, icu.oyasai.games.timer.model.BarDirection.parse("LEFT_TO_RIGHT"))
    assertNull(icu.oyasai.games.timer.model.BarDirection.parse("invalid"))
  }
}
