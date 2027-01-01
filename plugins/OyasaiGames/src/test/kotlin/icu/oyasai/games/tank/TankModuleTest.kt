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
    assertEquals(
        listOf("spawn", "select", "status", "start", "stop"),
        tankCompletions(arrayOf("s")),
    )
    assertEquals(emptyList(), tankCompletions(arrayOf("spawn", "m3", "")))
  }

  @Test
  fun `battle completions use the allowed roster and team spawn positions`() {
    val roster = setOf("light", "heavy")
    assertEquals(listOf("red", "blue"), tankCompletions(arrayOf("join", "")))
    assertEquals(listOf("heavy"), tankCompletions(arrayOf("join", "red", "h"), roster))
    assertEquals(roster.toList(), tankCompletions(arrayOf("select", ""), roster))
    assertEquals(listOf("1", "2", "3"), tankCompletions(arrayOf("select", "light", ""), roster, 3))
    assertEquals(emptyList(), tankCompletions(arrayOf("leave", ""), roster))
  }

  @Test
  fun `wreck smoke keeps the nearby count and stays bounded at long range`() {
    fun count(distance: Double) = wreckSmokeCount(distance * distance)
    assertEquals(3, count(0.0))
    assertEquals(3, count(32.0))
    assertEquals(7, count(32.1))
    assertEquals(7, count(50.0))
    assertEquals(7, count(99.9))
    assertEquals(24, count(100.0))
    assertEquals(24, count(150.0))
    assertEquals(24, count(163.0))
  }

  @Test
  fun `redeployment respects a chosen point or finds a free one starting at home`() {
    assertEquals(1, chooseSpawn(3, 0, 2, emptySet()))
    assertEquals(null, chooseSpawn(3, 0, 2, setOf(1)))
    assertEquals(null, chooseSpawn(3, 0, 0, emptySet()))
    assertEquals(null, chooseSpawn(3, 0, 4, emptySet()))
    assertEquals(0, chooseSpawn(3, 2, null, setOf(2)))
    assertEquals(2, chooseSpawn(3, 2, null, emptySet()))
    assertEquals(null, chooseSpawn(3, 0, null, setOf(0, 1, 2)))
  }
}
