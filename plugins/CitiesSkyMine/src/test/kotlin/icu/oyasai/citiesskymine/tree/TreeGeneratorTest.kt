package icu.oyasai.citiesskymine.tree

import java.security.MessageDigest
import java.util.HexFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TreeGeneratorTest {
  /** golden.txt は試作の Python 版が出力した「種類 シード ブロック数 全ブロックのSHA-256」。 */
  @Test
  fun matchesPythonPrototypeBlockForBlock() {
    val lines = checkNotNull(javaClass.getResource("/tree/golden.txt")).readText().trim().lines()
    assertEquals(
        TreeSpecies.entries.map { it.id }.toSet(),
        lines.map { it.substringBefore(' ') }.toSet(),
    )
    val mismatches = lines.filter { line ->
      val (id, seed) = line.split(' ')
      line != describe(checkNotNull(TreeSpecies.find(id)), seed.toInt())
    }
    assertTrue(mismatches.isEmpty(), "${mismatches.size}/${lines.size}: ${mismatches.take(5)}")
  }

  private fun describe(species: TreeSpecies, seed: Int): String {
    val blocks = TreeGenerator.generate(species, seed)
    val text =
        blocks.toSortedMap().entries.joinToString("\n") { (p, state) ->
          "${p.x},${p.y},${p.z} $state"
        }
    val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
    return "${species.id} $seed ${blocks.size} ${HexFormat.of().formatHex(digest)}"
  }
}
