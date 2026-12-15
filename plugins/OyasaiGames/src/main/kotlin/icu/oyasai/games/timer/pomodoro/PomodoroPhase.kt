package icu.oyasai.games.timer.pomodoro

enum class PomodoroPhase(val label: String, val icon: String, val defaultMinutes: Int) {
  WORK("作業", "🍅", 25),
  SHORT_BREAK("短い休憩", "☕", 5),
  LONG_BREAK("長い休憩", "🌴", 20),
}
