package icu.oyasai.games.timer.model

enum class TimerZone(
    val id: Int,
    val displayName: String,
    val minRatio: Double,
    val maxRatio: Double,
) {
  ZONE_4(4, "Zone 4 (緑)", 0.75, 1.0),
  ZONE_3(3, "Zone 3 (黄)", 0.50, 0.75),
  ZONE_2(2, "Zone 2 (橙)", 0.25, 0.50),
  ZONE_1(1, "Zone 1 (赤)", 0.0, 0.25),
  FINISHED(0, "終了", 0.0, 0.0);

  companion object {
    fun fromRatio(ratio: Double): TimerZone {
      return when {
        ratio > 0.75 -> ZONE_4
        ratio > 0.50 -> ZONE_3
        ratio > 0.25 -> ZONE_2
        ratio > 0.0 -> ZONE_1
        else -> FINISHED
      }
    }
  }
}
