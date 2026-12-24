package icu.oyasai.games.planetarium

import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShowTest {
  @Test
  fun `番組は決めた長さで最後まで進む`() {
    assertEquals(Show.LENGTH, Program.FULL.timeAt(Program.FULL.ticks))
    assertEquals(Show.LENGTH, Program.SHORT.timeAt(Program.SHORT.ticks), 1e-9)
    assertEquals(Program.WINTER.start, Program.WINTER.timeAt(Program.WINTER.ticks))
  }

  @Test
  fun `全星座の場面では番組に出てこない星座も線になる`() {
    assertEquals(0.0, Show.constellation("Ant", 5.0).alpha)
    assertEquals(1.0, Show.constellation("Ant", 9.1).alpha, 1e-9)
    assertEquals(1.0, Show.constellation("Ori", 3.5).alpha, 1e-9)
  }

  @Test
  fun `字幕は出しっぱなしにしない`() {
    assertEquals("全88星座", Show.caption(8.7))
    assertNull(Show.caption(9.2))
  }

  @Test
  fun `始めた人が中にいる間は、ほかの人は止められない`() {
    val (a, b) = List(2) { UUID.randomUUID() }
    assertTrue(Screening.mayStop(a, a, listOf(a, b)))
    assertFalse(Screening.mayStop(b, a, listOf(a, b)))
    assertTrue(Screening.mayStop(b, a, listOf(b)))
  }
}
