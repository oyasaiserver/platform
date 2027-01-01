package io.oyasai.anybuilder.common

import kotlin.test.Test
import kotlin.test.assertEquals

class UpgradeLimitTest {
  @Test
  fun fixedLimitsIncludeZeroAndDoNotReadMileage() {
    assertEquals(0, resolveUpgradeLimit(0) { error("unexpected mileage lookup") })
    assertEquals(42, resolveUpgradeLimit(42) { error("unexpected mileage lookup") })
  }

  @Test
  fun negativeLimitAddsOnePerFullThousand() {
    assertEquals(10, resolveUpgradeLimit(-1) { null })
    assertEquals(10, resolveUpgradeLimit(-1) { 999.99 })
    assertEquals(11, resolveUpgradeLimit(-1) { 1000.0 })
    assertEquals(12, resolveUpgradeLimit(-2) { 2100.0 })
  }
}
