package icu.oyasai.games.timer.pomodoro

import icu.oyasai.games.timer.config.TimerConfig

class PomodoroSession(
    val workMinutes: Int = 25,
    val shortBreakMinutes: Int = 5,
    val longBreakMinutes: Int = 20,
    val totalCycles: Int = 4,
) {
  constructor(
      config: TimerConfig
  ) : this(
      workMinutes = config.pomodoroWorkMinutes,
      shortBreakMinutes = config.pomodoroShortBreakMinutes,
      longBreakMinutes = config.pomodoroLongBreakMinutes,
      totalCycles = config.pomodoroTotalCycles,
  )

  var currentCycle: Int = 1
    private set

  var currentPhase: PomodoroPhase = PomodoroPhase.WORK
    private set

  var isCompleted: Boolean = false
    private set

  fun getCurrentDurationSeconds(): Long {
    val minutes =
        when (currentPhase) {
          PomodoroPhase.WORK -> workMinutes
          PomodoroPhase.SHORT_BREAK -> shortBreakMinutes
          PomodoroPhase.LONG_BREAK -> longBreakMinutes
        }
    return minutes * 60L
  }

  fun getDisplayPrefix(): String {
    return when (currentPhase) {
      PomodoroPhase.WORK -> "<red>[🍅 作業 $currentCycle/$totalCycles]</red>"
      PomodoroPhase.SHORT_BREAK -> "<green>[☕ 休憩 $currentCycle/$totalCycles]</green>"
      PomodoroPhase.LONG_BREAK -> "<aqua>[🌴 長い休憩]</aqua>"
    }
  }

  /**
   * 次のフェーズへ進める。
   *
   * @return 次のフェーズ（完了した場合は null）
   */
  fun advance(): PomodoroPhase? {
    if (isCompleted) return null

    when (currentPhase) {
      PomodoroPhase.WORK -> {
        if (currentCycle >= totalCycles) {
          currentPhase = PomodoroPhase.LONG_BREAK
        } else {
          currentPhase = PomodoroPhase.SHORT_BREAK
        }
      }
      PomodoroPhase.SHORT_BREAK -> {
        currentCycle++
        currentPhase = PomodoroPhase.WORK
      }
      PomodoroPhase.LONG_BREAK -> {
        isCompleted = true
        return null
      }
    }
    return currentPhase
  }
}
