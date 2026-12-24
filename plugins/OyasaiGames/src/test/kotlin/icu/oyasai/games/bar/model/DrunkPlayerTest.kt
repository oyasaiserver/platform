package icu.oyasai.games.bar.model

import java.util.UUID
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DrunkPlayerTest {

  @Test
  fun testBacClamping() {
    val player = DrunkPlayer(UUID.randomUUID())
    assertEquals(0.0, player.bac)

    player.addBac(50.0)
    assertEquals(50.0, player.bac)

    // 上限 100.0 クランプ
    player.addBac(80.0)
    assertEquals(100.0, player.bac)

    // 下限 0.0 クランプ
    player.reduceBac(150.0)
    assertEquals(0.0, player.bac)
  }

  @Test
  fun testStateTransitionsAndReset() {
    val player = DrunkPlayer(UUID.randomUUID())
    player.addBac(100.0)

    // 白猶予開始
    player.startWhiteWarning(1000L)
    assertTrue(player.isWhiteWarning)
    assertEquals(1000L, player.whiteWarningStartTime)

    // 白猶予解除
    player.clearWhiteWarning()
    assertFalse(player.isWhiteWarning)
    assertEquals(0L, player.whiteWarningStartTime)

    // 昏倒開始
    player.startBlackout(willDie = false, time = 2000L)
    assertTrue(player.isBlackout)
    assertEquals(2000L, player.blackoutStartTime)
    assertFalse(player.willDieOfAlcoholPoisoning)

    // 自宅ベッド睡眠開始
    player.startBedSleep(time = 3000L)
    assertTrue(player.hasTeleportedHome)
    assertTrue(player.isSleepingAtHome)
    assertEquals(3000L, player.sleepAtHomeStartTime)

    // 起床
    player.finishBedSleep(25.0)
    assertFalse(player.isBlackout)
    assertFalse(player.isSleepingAtHome)
    assertEquals(25.0, player.bac)
    assertEquals(DrunkLevel.TIPSY, player.level)

    // 完全リセット
    player.reset()
    assertEquals(0.0, player.bac)
    assertEquals(DrunkLevel.SOBER, player.level)
    assertFalse(player.isBlackout)
    assertFalse(player.isSleepingAtHome)
    assertFalse(player.hasTeleportedHome)
  }

  @Test
  fun testHasEffectsAndIncapacitated() {
    val player = DrunkPlayer(UUID.randomUUID())
    assertFalse(player.hasEffects)
    assertFalse(player.isIncapacitated)

    player.addBac(10.0)
    assertTrue(player.hasEffects)
    assertFalse(player.isIncapacitated)

    player.reset()
    player.startWhiteWarning(1000L)
    assertTrue(player.hasEffects)

    player.reset()
    player.startBlackout(willDie = false, time = 1000L)
    assertTrue(player.isIncapacitated)

    player.reset()
    assertFalse(player.hasEffects)
  }

  @Test
  fun testOverwriteBacClampsToValidRange() {
    val player = DrunkPlayer(UUID.randomUUID())
    player.overwriteBac(150.0)
    assertEquals(100.0, player.bac)
    player.overwriteBac(-5.0)
    assertEquals(0.0, player.bac)
  }

  @Test
  fun testMilkCountInDanger() {
    val player = DrunkPlayer(UUID.randomUUID())
    assertEquals(1, player.countMilkInDanger())
    assertEquals(2, player.countMilkInDanger())
    player.resetMilkCount()
    assertEquals(1, player.countMilkInDanger())
  }

  @Test
  fun testDoomedOnlyWhenGoingToDie() {
    val player = DrunkPlayer(UUID.randomUUID())
    assertFalse(player.isDoomed)

    player.startBlackout(willDie = false, time = 1000L)
    assertFalse(player.isDoomed)

    player.startBlackout(willDie = true, time = 1000L)
    assertTrue(player.isDoomed)

    player.startDying()
    assertTrue(player.isDoomed)
    assertFalse(player.isBlackout)
    assertFalse(player.isIncapacitated)

    player.reset()
    assertFalse(player.isDoomed)
  }
}
