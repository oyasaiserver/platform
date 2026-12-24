package icu.oyasai.games.bar.effect

import icu.oyasai.games.bar.model.DrunkLevel
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LevelProfileTest {

  private val activeLevels =
      listOf(DrunkLevel.TIPSY, DrunkLevel.ECSTASY, DrunkLevel.DRUNK, DrunkLevel.VERY_DRUNK)

  private fun profile(level: DrunkLevel) = LevelProfile.of(level)!!

  @Test
  fun everyActiveLevelHasProfile() {
    activeLevels.forEach { assertNotNull(LevelProfile.of(it), "$it の演出設定がない") }
  }

  @Test
  fun soberAndBlackoutHaveNoContinuousEffects() {
    assertNull(LevelProfile.of(DrunkLevel.SOBER))
    assertNull(LevelProfile.of(DrunkLevel.BLACKOUT))
  }

  @Test
  fun staggerStepFitsInsideItsInterval() {
    activeLevels
        .map { it to profile(it).stagger }
        .forEach { (level, stagger) ->
          assertTrue(stagger.intervalRuns > 0, "$level: 周期が0以下")
          assertTrue(stagger.stepRuns in 1 until stagger.intervalRuns, "$level: 歩く長さが周期に収まらない")
          assertTrue(stagger.speed > 0.0, "$level: 速さが0以下")
        }
  }

  @Test
  fun deeperLevelsStaggerFaster() {
    val speeds = activeLevels.map { profile(it).stagger.speed }
    assertTrue(speeds.zipWithNext().all { (a, b) -> a < b }, "深い段階ほど速くふらつく設定ではない: $speeds")
  }

  @Test
  fun shakeAndAuraAreValid() {
    for (level in activeLevels) {
      val profile = profile(level)
      assertTrue(profile.aura.count > 0, "$level: 粒の数が0以下")
      profile.shake?.let {
        assertTrue(it.intervalRuns > 0 && it.durationTicks > 0, "$level: 画面の揺れの設定が不正")
      }
    }
  }

  @Test
  fun burstIntervalIsLongerThanBurstDuration() {
    // 吐き出しが続く回数（15回）より周期が短いと、吐き出しが途切れなくなる
    activeLevels.mapNotNull { profile(it).burstIntervalRuns }.forEach { assertTrue(it > 15) }
  }
}
