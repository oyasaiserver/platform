package io.oyasai.chat

import io.oyasai.chat.api.TemporaryChannelSpec
import kotlin.test.*

class TemporaryChannelSpecTest {
  @Test
  fun `temporary channel spec accepts lowercase identifiers and rejects invalid ids`() {
    val valid =
        TemporaryChannelSpec(
            id = "bw_abc123_red",
            displayName = "BW-Red",
            prefix = "&c[Red]",
            aliases = setOf("bw", "team"),
            restrictedToMembers = true,
        )
    assertEquals("bw_abc123_red", valid.id)
    assertTrue(valid.restrictedToMembers)
    assertFailsWith<IllegalArgumentException> {
      TemporaryChannelSpec(id = "Invalid Upper", displayName = "Bad")
    }
    assertFailsWith<IllegalArgumentException> {
      TemporaryChannelSpec(id = "", displayName = "Empty")
    }
    assertFailsWith<IllegalArgumentException> {
      TemporaryChannelSpec(id = "a".repeat(65), displayName = "TooLong")
    }
  }
}
