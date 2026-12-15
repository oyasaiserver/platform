package icu.oyasai.games.timer.pomodoro

import icu.oyasai.games.timer.config.TimerConfig

/**
 * ポモドーロの進行。作業 → 休憩をくり返し、最後の作業のあとに長い休憩をとって完了する。
 *
 * @param totalCycles 作業と休憩を何回くり返すか（最後の回の作業のあとは、短い休憩ではなく長い休憩）
 */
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

  init {
    require(workMinutes > 0 && shortBreakMinutes > 0 && longBreakMinutes > 0) {
      "ポモドーロの時間は1分以上にしてください"
    }
    require(totalCycles > 0) { "ポモドーロの回数は1回以上にしてください" }
  }

  var currentCycle: Int = 1
    private set

  var currentPhase: PomodoroPhase = PomodoroPhase.WORK
    private set

  var isCompleted: Boolean = false
    private set

  /** 今のフェーズの長さ（秒） */
  val durationSeconds: Long
    get() =
        when (currentPhase) {
          PomodoroPhase.WORK -> workMinutes
          PomodoroPhase.SHORT_BREAK -> shortBreakMinutes
          PomodoroPhase.LONG_BREAK -> longBreakMinutes
        }.toLong() * SECONDS_PER_MINUTE

  /** 表示の頭に付ける文字（例: 「[🍅 作業 1/4]」） */
  val displayPrefix: String
    get() =
        when (currentPhase) {
          PomodoroPhase.WORK -> "<red>[🍅 作業 $currentCycle/$totalCycles]</red>"
          PomodoroPhase.SHORT_BREAK -> "<green>[☕ 休憩 $currentCycle/$totalCycles]</green>"
          PomodoroPhase.LONG_BREAK -> "<aqua>[🌴 長い休憩]</aqua>"
        }

  /**
   * 次のフェーズへ進める。
   *
   * @return 次のフェーズ（完了した場合は null）
   */
  fun advance(): PomodoroPhase? {
    if (isCompleted) return null

    when (currentPhase) {
      PomodoroPhase.WORK ->
          currentPhase =
              if (currentCycle >= totalCycles) PomodoroPhase.LONG_BREAK
              else PomodoroPhase.SHORT_BREAK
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

  private companion object {
    const val SECONDS_PER_MINUTE = 60L
  }
}
