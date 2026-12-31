package icu.oyasai.citiesskymine.tree

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class TreeCommandTest {
  @Test
  fun parsesSpeciesAndSeed() {
    assertEquals(TreeRequest(TreeSpecies.PINE, 25), TreeCommand.parse(listOf("Pine", "25")))
    assertTrue(TreeCommand.parse(listOf("white")).seed in 0..TreeCommand.MAX_SEED)
    assertTrue(TreeCommand.parse(listOf("white", "<seed:")).seed in 0..TreeCommand.MAX_SEED)
  }

  @Test
  fun rejectsInvalidInput() {
    for (args in listOf("oak", "pine -1", "pine 10000001", "pine x", "pine 1 2")) {
      assertFailsWith<IllegalArgumentException>(args) { TreeCommand.parse(args.split(' ')) }
    }
  }
}
