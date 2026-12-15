package icu.oyasai.games.timer

import icu.oyasai.games.timer.group.GlobalDisplay
import java.util.UUID
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class GlobalDisplayTest {
  private val member = UUID.randomUUID()
  private val outsider = UUID.randomUUID()
  private val group = UUID.randomUUID()
  private val online = listOf(member, outsider)

  @Test
  fun testOffByDefaultShowsOnlyMembers() {
    val display = GlobalDisplay()

    assertNull(display.groupId)
    assertEquals(setOf(member), display.viewers(group, setOf(member), online))
  }

  @Test
  fun testToggleShowsEveryone() {
    val display = GlobalDisplay()

    assertTrue(display.toggle(group))
    assertEquals(setOf(member, outsider), display.viewers(group, setOf(member), online))

    assertFalse(display.toggle(group))
    assertEquals(setOf(member), display.viewers(group, setOf(member), online))
  }

  @Test
  fun testOnlyOneGroupCanBeGlobal() {
    val display = GlobalDisplay()
    val other = UUID.randomUUID()

    display.toggle(group)
    assertTrue(display.toggle(other))

    assertEquals(other, display.groupId)
    assertEquals(setOf(member), display.viewers(group, setOf(member), online))
  }

  @Test
  fun testHiddenOutsiderDoesNotSeeButMemberAlwaysSees() {
    val display = GlobalDisplay()
    display.toggle(group)

    assertTrue(display.toggleHidden(outsider))
    assertTrue(display.toggleHidden(member))
    assertEquals(setOf(member), display.viewers(group, setOf(member), online))

    assertFalse(display.toggleHidden(outsider))
    assertEquals(setOf(member, outsider), display.viewers(group, setOf(member), online))
  }

  @Test
  fun testForgetTurnsOffOnlyThatGroup() {
    val display = GlobalDisplay()
    display.toggle(group)

    display.forget(UUID.randomUUID())
    assertEquals(group, display.groupId)

    display.forget(group)
    assertNull(display.groupId)
  }
}
