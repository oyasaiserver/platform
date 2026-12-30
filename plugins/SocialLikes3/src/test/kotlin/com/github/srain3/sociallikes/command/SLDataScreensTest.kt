package com.github.srain3.sociallikes.command

import com.github.srain3.sociallikes.stats.SLDataStatsService.LikeBucket
import com.github.srain3.sociallikes.stats.SLDataStatsService.LikeSeries
import com.github.srain3.sociallikes.stats.SLDataStatsService.Period
import com.github.srain3.sociallikes.stats.SLDataStatsService.RankingPeriod
import java.time.LocalDate
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.format.TextDecoration

class SLDataScreensTest {
  private val uniform = Key.key("minecraft", "uniform")

  /** 組み立て側の計算を使わず、出来上がった文字から行ごとの幅を測り直す。 */
  private fun rowWidths(screen: Component): List<Int> {
    assertEquals(uniform, screen.font())
    val widths = mutableListOf(0)
    screen.children().forEach { part ->
      if (part == Component.newline()) {
        widths += 0
        return@forEach
      }
      val text = (part as? TextComponent)?.content()
      widths[widths.lastIndex] +=
          when {
            text == null -> 8
            part.font() != null -> text.length * 9
            else ->
                pixelAdvance(text) +
                    if (part.decoration(TextDecoration.BOLD) == TextDecoration.State.TRUE)
                        text.length
                    else 0
          }
    }
    return widths
  }

  private fun plain(screen: Component): String =
      screen.children().joinToString("") {
        (it as? TextComponent)?.content().orEmpty().replace("\u200C", "")
      }

  private fun assertScreen(screen: Component) =
      assertEquals(List(SLDATA_SCREEN_ROWS) { PIXEL_ROW_WIDTH }, rowWidths(screen))

  private fun series(period: Period, vararg counts: Int) =
      LikeSeries(
          period,
          counts.mapIndexed { index, count ->
            LikeBucket("", LocalDate.of(2026, index + 2, 28), count)
          },
      )

  @Test
  fun `推移はどの期間と件数でも行がそろう`() {
    val samples =
        listOf(
            intArrayOf(1187, 3622, 3519, 3060, 6333, 21932, 23530, 24827, 12951),
            intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0),
            intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 1),
            intArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 9),
            intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 101050),
            intArrayOf(30000, 30000, 30000, 30000, 30000, 30000, 30000, 30000, 30000),
            intArrayOf(2000000, 1999999, 0, 0, 0, 0, 0, 123456, 2100000),
        )
    Period.entries.forEach { period ->
      samples.forEach { assertScreen(SLDataScreens.trend(series(period, *it))) }
    }
  }

  @Test
  fun `途中の月と終わった月を比べた増減は出さない`() {
    val text = plain(SLDataScreens.trend(series(Period.MONTH, 100, 200, 300, 40)))
    assertTrue("今月のいいね" in text && "集計中" in text)
    assertTrue("先月 300　前の3か月の平均 200" in text, text)
    val untimed = plain(SLDataScreens.trend(series(Period.MONTH, 0, 0, 200, 400, 40)))
    assertTrue("前の2か月の平均 300" in untimed, untimed)
    val first = plain(SLDataScreens.trend(series(Period.YEAR, 0, 0, 40)))
    assertTrue("時刻の分かるいいねがありません" in first && "平均" !in first, first)
  }

  @Test
  fun `ランキングは長い名前と圏外の自分を並べても行がそろう`() {
    val viewer = UUID(0, 99)
    val entries =
        (1..7).map {
          SLDataScreens.RankingEntry(it, UUID(0, it.toLong()), "WWWWWWWWWWWWWWWW", 1_000_000 / it)
        } + SLDataScreens.RankingEntry(1234, viewer, ".Bedrock User 1", 1)
    val screen = SLDataScreens.ranking(RankingPeriod.ALL, 5_000_000, entries, viewer)
    assertScreen(screen)
    assertTrue("1234" in plain(screen))
    assertScreen(SLDataScreens.ranking(RankingPeriod.WEEK, 0, emptyList(), viewer))
  }

  @Test
  fun `よく押す時間は二つの曜日に偏るときだけ曜日を出す`() {
    val empty = List(7) { MutableList(24) { 0 } }
    assertNull(SLDataScreens.rhythmPeak(empty))
    val weekend = empty.map { it.toMutableList() }
    weekend[0][21] = 50
    weekend[6][22] = 60
    weekend[2][21] = 10
    assertEquals(
        SLDataScreens.RhythmPeak(21, listOf(0, 6), 110),
        SLDataScreens.rhythmPeak(weekend),
    )
    val flat = List(7) { day -> List(24) { if (it == 8) 10 else 0 } }
    val peak = assertNotNull(SLDataScreens.rhythmPeak(flat))
    assertEquals(emptyList(), peak.days)
    assertEquals(70, peak.count)
  }

  @Test
  fun `文字の送り幅は実際のフォントと合う`() {
    val ascii = (' '..'~').map { pixelAdvance(it.toString()) }
    assertEquals(95, ascii.size)
    assertTrue(ascii.all { it in 1..4 })
    assertEquals(
        listOf(4, 1, 2, 2, 3, 3, 4, 4, 3, 4),
        listOf("_", "|", "[", "]", "f", "t", "w", "m", "{", "~").map {
          pixelAdvance(it)
        },
    )
    assertEquals(
        listOf(1, 2, 3, 4, 9, 9),
        listOf("▏", "▍", "▋", "▉", "（", "い").map { pixelAdvance(it) },
    )
  }

  @Test
  fun `目盛りは三つ分で最大値を収める`() {
    assertEquals(
        listOf(1, 1, 2, 10_000, 10_000, 20_000, 1_000_000_000),
        listOf(0, 3, 4, 24_827, 30_000, 30_001, Int.MAX_VALUE).map { SLDataScreens.axisStep(it) },
    )
    assertEquals(
        listOf("5,000", "1万", "12,951", "1.5万", "10.1万"),
        listOf(5_000, 10_000, 12_951, 15_000, 101_050).map { SLDataScreens.compactCount(it) },
    )
  }

  @Test
  fun `押せる文字のキーは画面と期間に戻せる`() {
    val views =
        SLDataTab.entries.flatMap { tab -> RankingPeriod.entries.map { SLDataView(tab, it) } }
    assertEquals(views, views.map { SLDataView.byKey(it.key) })
    assertNull(SLDataView.byKey(slDataDetailsKey))
  }
}
