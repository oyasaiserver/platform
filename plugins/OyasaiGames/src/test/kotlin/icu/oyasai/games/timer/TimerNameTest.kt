package icu.oyasai.games.timer

import icu.oyasai.games.timer.model.TimerName
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TimerNameTest {
  @Test
  fun `前後の空白を取り、連続する空白をひとつにする`() {
    assertEquals("勉強 中", TimerName.normalize("  勉強   中  "))
  }

  @Test
  fun `空や空白だけなら名前なしになる`() {
    assertNull(TimerName.normalize(""))
    assertNull(TimerName.normalize("   "))
  }

  @Test
  fun `長すぎる名前は16文字までにする`() {
    assertEquals("あ".repeat(TimerName.MAX_LENGTH), TimerName.normalize("あ".repeat(40)))
  }

  @Test
  fun `制御文字は取り除く`() {
    assertEquals("ab", TimerName.normalize("a\u0000b\n"))
  }
}
