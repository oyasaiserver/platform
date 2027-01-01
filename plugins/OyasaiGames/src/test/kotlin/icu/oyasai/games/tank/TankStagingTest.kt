package icu.oyasai.games.tank

import kotlin.test.*

class TankStagingTest {
  @Test
  fun `normal and packed parts finish before the human or bot can deploy`() {
    for ((count, seconds) in listOf(800 to 5, 925 to 7, 970 to 12)) {
      var remaining = count
      for (wait in (seconds * 20) downTo 6) {
        val amount = respawnBatch(remaining, wait)
        assertTrue(amount in 0..10)
        remaining -= amount
      }
      assertEquals(0, remaining)
      assertEquals(0, respawnBatch(remaining, 1))
    }
  }

  @Test
  fun `late replacement limits the work and never builds past the last part`() {
    assertEquals(48, respawnBatch(920, 2))
    assertEquals(3, respawnBatch(3, 1))
    assertEquals(1, respawnBatch(1, 240))
  }
}
