package icu.oyasai.games.timer

import icu.oyasai.games.timer.model.DisplayMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DisplayModeTest {
  @Test
  fun `ホットバーの上、ワールド設置型、両方の順に切り替わって一周する`() {
    assertEquals(DisplayMode.WORLD, DisplayMode.ACTIONBAR.next())
    assertEquals(DisplayMode.BOTH, DisplayMode.WORLD.next())
    assertEquals(DisplayMode.ACTIONBAR, DisplayMode.BOTH.next())
  }

  @Test
  fun `どの表示場所でも、少なくとも1か所には表示される`() {
    assertTrue(DisplayMode.entries.all { it.usesActionBar || it.usesWorld })
  }
}
