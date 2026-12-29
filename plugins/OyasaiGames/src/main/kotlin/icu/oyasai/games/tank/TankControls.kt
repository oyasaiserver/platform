package icu.oyasai.games.tank

import kotlin.math.sqrt

/** 人と自動操縦で同じ加減速・旋回・砲塔の制限を通す。角度は視線の絶対角。 */
internal data class TankControls(
    val forward: Boolean,
    val backward: Boolean,
    val left: Boolean,
    val right: Boolean,
    val yaw: Double,
    val pitch: Double,
)

internal data class BotPoint(val x: Double, val y: Double, val z: Double) {
  fun distance(other: BotPoint): Double {
    val dx = x - other.x
    val dy = y - other.y
    val dz = z - other.z
    return sqrt(dx * dx + dy * dy + dz * dz)
  }
}

/** 1 tick の観測。位置は車体底面の中心。deck はそこから砲塔までの高さ。 */
internal data class BotVehicle(
    val id: Int,
    val position: BotPoint,
    val yaw: Double,
    val spec: TankSpec,
    val deck: Double,
)

internal data class BotSkill(
    val reactionTicks: Int,
    val errorDegrees: Double,
    val weakSpotChance: Double,
)

internal enum class BotDifficulty(val defaults: BotSkill) {
  EASY(BotSkill(36, 3.0, 0.0)),
  NORMAL(BotSkill(20, 1.5, 0.35)),
  HARD(BotSkill(10, 0.6, 0.8));

  fun read(value: (String) -> Double?): BotSkill {
    fun number(key: String, fallback: Double, min: Double, max: Double): Double =
        value("tank.bot.${name.lowercase()}.$key")?.takeIf { it in min..max } ?: fallback

    return BotSkill(
        number("reaction-ticks", defaults.reactionTicks.toDouble(), 1.0, 1200.0).toInt(),
        number("error-degrees", defaults.errorDegrees, 0.01, 45.0),
        number("weak-spot-chance", defaults.weakSpotChance, 0.0, 1.0),
    )
  }
}
