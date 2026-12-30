package icu.oyasai.games.tank

import kotlin.test.Test
import kotlin.test.assertEquals

class TankModuleTest {
  private val keys =
      ("light medium heavy pz3 chiha type90 type10 hago sherman t34 " +
              "m3 comet kv1 kv2 m15 m4a2 firefly pantherd pz2 pz4 t3476 tiger2 vickers " +
              "9tp pz38t pz3e maus matilda1 a10 cromwell churchill churchill4 m10 is2 is3 chito tiger")
          .split(" ")

  @Test
  fun `spawn and dummy complete every vehicle once`() {
    assertEquals(37, keys.size)
    for (action in listOf("spawn", "dummy")) {
      assertEquals(keys, tankCompletions(arrayOf(action, "")))
    }
  }

  @Test
  fun `completion narrows as the player types`() {
    assertEquals(listOf("t34", "t3476"), tankCompletions(arrayOf("spawn", "t3")))
    assertEquals(
        listOf("pz3", "pz2", "pz4", "pz38t", "pz3e"),
        tankCompletions(arrayOf("dummy", "pz")),
    )
    assertEquals(listOf("tiger2", "tiger"), tankCompletions(arrayOf("spawn", "tig")))
    assertEquals(listOf("churchill", "churchill4"), tankCompletions(arrayOf("spawn", "chu")))
    assertEquals(listOf("chiha", "chito"), tankCompletions(arrayOf("spawn", "chi")))
    assertEquals(listOf("is2", "is3"), tankCompletions(arrayOf("spawn", "is")))
    assertEquals(emptyList(), tankCompletions(arrayOf("spawn", "x")))
    assertEquals(listOf("spawn"), tankCompletions(arrayOf("s")))
    assertEquals(emptyList(), tankCompletions(arrayOf("spawn", "m3", "")))
  }
}
