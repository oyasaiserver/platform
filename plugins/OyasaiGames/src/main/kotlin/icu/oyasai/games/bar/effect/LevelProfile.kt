package icu.oyasai.games.bar.effect

import icu.oyasai.games.bar.model.DrunkLevel
import org.bukkit.Color
import org.bukkit.Particle.DustOptions

// 以下の「Runs」は演出タスクの実行回数（2 ticks ごとに実行されるため 10回 = 1秒）

/** 体のまわりに浮かぶ色の粒 */
data class Aura(
    val dust: DustOptions,
    val count: Int,
    val spread: Double,
    val height: Double,
    val heightSpread: Double,
)

/** 周期的な画面の揺れ */
data class Shake(
    val intervalRuns: Long,
    val durationTicks: Int,
    val amplifier: Int,
    val withSlowness: Boolean = false,
)

/** ふらふら歩き */
data class Stagger(val intervalRuns: Long, val stepRuns: Long, val speed: Double)

/** 酔いの段階ごとの継続演出。強さや周期の調整はここで行う */
data class LevelProfile(
    val aura: Aura,
    val shake: Shake?,
    val stagger: Stagger,
    /** 口から汚れとキラキラを吐き出す周期（null なら吐かない） */
    val burstIntervalRuns: Long?,
) {
  companion object {
    private val PROFILES =
        mapOf(
            DrunkLevel.TIPSY to
                LevelProfile(
                    aura = Aura(dust(255, 140, 170, 1.0f), 1, 0.4, 1.2, 0.3),
                    shake = null,
                    stagger = Stagger(50L, 5L, 0.08),
                    burstIntervalRuns = null,
                ),
            DrunkLevel.ECSTASY to
                LevelProfile(
                    aura = Aura(dust(255, 220, 80, 1.5f), 2, 0.6, 1.0, 0.6),
                    shake = Shake(intervalRuns = 60L, durationTicks = 40, amplifier = 0),
                    stagger = Stagger(35L, 7L, 0.1),
                    burstIntervalRuns = null,
                ),
            DrunkLevel.DRUNK to
                LevelProfile(
                    aura = Aura(dust(230, 20, 20, 1.3f), 2, 0.5, 1.0, 0.5),
                    shake = Shake(intervalRuns = 20L, durationTicks = 100, amplifier = 0),
                    stagger = Stagger(25L, 9L, 0.13),
                    burstIntervalRuns = 100L,
                ),
            DrunkLevel.VERY_DRUNK to
                LevelProfile(
                    aura = Aura(dust(30, 100, 245, 1.4f), 3, 0.5, 1.0, 0.5),
                    shake =
                        Shake(
                            intervalRuns = 20L,
                            durationTicks = 140,
                            amplifier = 1,
                            withSlowness = true,
                        ),
                    stagger = Stagger(15L, 11L, 0.24),
                    burstIntervalRuns = 50L,
                ),
        )

    /** 平穏と魔力暴走には継続演出がない */
    fun of(level: DrunkLevel): LevelProfile? = PROFILES[level]

    private fun dust(red: Int, green: Int, blue: Int, size: Float) =
        DustOptions(Color.fromRGB(red, green, blue), size)
  }
}
