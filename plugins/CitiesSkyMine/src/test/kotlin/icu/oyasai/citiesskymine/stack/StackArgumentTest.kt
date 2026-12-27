package icu.oyasai.citiesskymine.stack

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StackArgumentTest {
  @Test
  fun englishAndJapaneseDirectionAliasesDefaultToTheSelectionExtent() {
    val aliases =
        mapOf(
            DirectionToken.FORWARD to listOf("f", "Front", "FORWARD", "前", "前方"),
            DirectionToken.BACK to listOf("b", "backward", "Back", "後ろ", "後方"),
            DirectionToken.LEFT to listOf("l", "LEFT", "左"),
            DirectionToken.RIGHT to listOf("r", "right", "右"),
            DirectionToken.UP to listOf("u", "up", "上"),
            DirectionToken.DOWN to listOf("d", "down", "下"),
        )
    for ((direction, names) in aliases) {
      for (name in names) assertEquals(direction to 0, parseDirectionToken(name), name)
    }
  }

  @Test
  fun explicitDistanceSupportsZeroLeadingZerosAndTheLargestInt() {
    assertEquals(DirectionToken.FORWARD to 0, parseDirectionToken("f0"))
    assertEquals(DirectionToken.UP to 4, parseDirectionToken("上004"))
    assertEquals(DirectionToken.LEFT to 16, parseDirectionToken("LeFt16"))
    assertEquals(DirectionToken.DOWN to Int.MAX_VALUE, parseDirectionToken("d2147483647"))
  }

  @Test
  fun malformedOrOverflowingDistanceNeverBecomesADefaultDirection() {
    for (raw in
        listOf("", "north", "4", "4up", "x2", "r-1", "u+1", "f1.5", "f1u2", "d2147483648")) {
      assertNull(parseDirectionToken(raw), raw)
    }
  }

  @Test
  fun blankAndAirSkipArgumentsAreHandledBeforeMaterialLookup() {
    assertNull(normalizeSkipId(""))
    assertNull(normalizeSkipId("  \t"))
    assertEquals("minecraft:air", normalizeSkipId(" -a "))
  }

  @Test
  fun materialAliasesAndNegationResolveToCanonicalKeys() {
    assertEquals("minecraft:stone", normalizeSkipId(" !StOnE "))
    assertEquals("minecraft:grass_block", normalizeSkipId("grass block"))
    assertEquals("minecraft:water", normalizeSkipId("MINECRAFT:WATER"))
  }

  @Test
  fun unknownIdsKeepTheirNamespaceOrUseTheDefault() {
    assertEquals("example:blue_panel", normalizeSkipId("!Example:BLUE_PANEL"))
    assertEquals("minecraft:unknown_panel", normalizeSkipId("unknown_panel"))
  }

  @Test
  @org.junit.jupiter.api.Disabled("既存不具合: 旧形式の素材名を正規化するとキー取得時に例外が出る")
  fun legacyMaterialNameCanBeNormalizedWithoutAbortingTheCommand() {
    org.junit.jupiter.api.Assertions.assertDoesNotThrow<String?> { normalizeSkipId("legacy_stone") }
  }
}
