package icu.oyasai.games.bar.chat

import icu.oyasai.games.bar.model.DrunkLevel
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SlurDictionaryTest {

  private val styledLevels = listOf(DrunkLevel.ECSTASY, DrunkLevel.DRUNK, DrunkLevel.VERY_DRUNK)

  private val japaneseScripts =
      setOf(
          Character.UnicodeScript.HIRAGANA,
          Character.UnicodeScript.KATAKANA,
          Character.UnicodeScript.HAN,
      )

  @Test
  fun onlyDeepLevelsChangeSpeech() {
    styledLevels.forEach { assertNotNull(SlurDictionary.styleOf(it), "$it に語尾がない") }
    listOf(DrunkLevel.SOBER, DrunkLevel.TIPSY, DrunkLevel.BLACKOUT).forEach {
      assertNull(SlurDictionary.styleOf(it), "$it に語尾が設定されている")
    }
  }

  @Test
  fun chanceIsAProbability() {
    styledLevels.forEach {
      val chance = SlurDictionary.styleOf(it)!!.chance
      assertTrue(chance > 0.0 && chance <= 1.0, "$it の確率が範囲外: $chance")
    }
  }

  @Test
  fun drunkLevelAlwaysAddsEnding() {
    assertEquals(1.0, SlurDictionary.styleOf(DrunkLevel.DRUNK)!!.chance)
  }

  @Test
  fun endingsAreNotEmptyBlankOrDuplicated() {
    for (level in styledLevels) {
      val style = SlurDictionary.styleOf(level)!!
      for ((name, endings) in listOf("日本語" to style.japanese, "英語" to style.english)) {
        assertTrue(endings.isNotEmpty(), "$level の${name}の語尾が空")
        assertTrue(endings.none { it.isBlank() }, "$level の${name}に空白だけの語尾がある")
        assertEquals(endings.size, endings.toSet().size, "$level の${name}に重複がある: $endings")
      }
    }
  }

  @Test
  fun englishEndingsContainNoJapaneseLetters() {
    // 英語の発言に付けるので、日本語の文字が混ざると、日本語の発言として扱われてしまう
    for (level in styledLevels) {
      SlurDictionary.styleOf(level)!!.english.forEach { ending ->
        val hasJapanese =
            ending.codePoints().anyMatch { Character.UnicodeScript.of(it) in japaneseScripts }
        assertFalse(hasJapanese, "$level の英語の語尾に日本語が含まれる: $ending")
      }
    }
  }

  @Test
  fun japaneseEndingsAreNotPlainAscii() {
    for (level in styledLevels) {
      SlurDictionary.styleOf(level)!!.japanese.forEach { ending ->
        assertTrue(ending.any { it.code > 127 }, "$level の日本語の語尾が英数字だけ: $ending")
      }
    }
  }
}
