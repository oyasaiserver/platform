package icu.oyasai.games.timer

import icu.oyasai.games.timer.util.TimeText
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class TimeTextTest {
  @Test
  fun testParse() {
    assertEquals(60L, TimeText.parse("60"))
    assertEquals(60L, TimeText.parse("1m"))
    assertEquals(300L, TimeText.parse("5m"))
    assertEquals(3600L, TimeText.parse("1h"))
    assertEquals(3690L, TimeText.parse("1h1m30s"))
    assertEquals(90L, TimeText.parse("1m30s"))
  }

  @Test
  fun testParseIgnoresCaseAndSurroundingSpaces() {
    assertEquals(90L, TimeText.parse("  1M30S "))
  }

  @Test
  fun testParseRejectsInvalidInput() {
    assertNull(TimeText.parse(""))
    assertNull(TimeText.parse("abc"))
    assertNull(TimeText.parse("-5m"))
    assertNull(TimeText.parse("0"))
    assertNull(TimeText.parse("0m0s"))
    assertNull(TimeText.parse("5mx")) // 時間・分・秒以外の文字が混ざっている
  }

  @Test
  fun testParseRejectsOverflow() {
    assertNull(TimeText.parse("9999999999999999h"))
  }

  @Test
  fun testClock() {
    assertEquals("00:00", TimeText.clock(0))
    assertEquals("00:00", TimeText.clock(-5))
    assertEquals("05:30", TimeText.clock(330))
    assertEquals("59:59", TimeText.clock(3599))
    assertEquals("01:00:00", TimeText.clock(3600))
    assertEquals("01:05:30", TimeText.clock(3930))
  }

  @Test
  fun testJapanese() {
    assertEquals("0秒", TimeText.japanese(0))
    assertEquals("0秒", TimeText.japanese(-1))
    assertEquals("30秒", TimeText.japanese(30))
    assertEquals("1分", TimeText.japanese(60))
    assertEquals("1時間", TimeText.japanese(3600))
    assertEquals("1時間5分30秒", TimeText.japanese(3930))
    assertEquals("1時間30秒", TimeText.japanese(3630))
  }
}
