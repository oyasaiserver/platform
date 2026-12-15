package icu.oyasai.games.timer.model

enum class BarDirection(val displayName: String) {
  RIGHT_TO_LEFT("右から減る"),
  LEFT_TO_RIGHT("左から減る");

  fun toggle(): BarDirection = if (this == RIGHT_TO_LEFT) LEFT_TO_RIGHT else RIGHT_TO_LEFT

  companion object {
    fun parse(value: String): BarDirection? {
      val lower = value.lowercase()
      return when (lower) {
        "right",
        "rtl",
        "right_to_left",
        "righttoleft" -> RIGHT_TO_LEFT
        "left",
        "ltr",
        "left_to_right",
        "lefttoright" -> LEFT_TO_RIGHT
        else -> entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
      }
    }
  }
}
