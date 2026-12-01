package io.oyasai.worldgen.config

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class OwgConfigEditTest {
  @Test
  fun rejectsHeightAndGeneratorChanges() {
    val world = OwgConfig.defaultWorld("exhibit", OwgWorldKind.FLAT)
    for (property in listOf("min-y", "height", "logical-height", "generator")) {
      val error = assertFailsWith<IllegalArgumentException> { world.withProperty(property, "16") }
      assertEquals("SSH で config.yml を編集して完全再起動してください", error.message)
    }
    assertFailsWith<IllegalArgumentException> { world.withProperty("spawn-y", "2032") }
    assertEquals(2031, world.withProperty("spawn-y", "2031").spawnY)
  }
}
