package com.github.srain3.sociallikes.command

import com.github.srain3.sociallikes.stats.SLDataStatsService
import io.papermc.paper.registry.data.dialog.body.PlainMessageDialogBody
import java.io.File
import java.lang.reflect.Proxy
import java.time.LocalDate
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.command.Command
import org.bukkit.command.CommandSender
import org.bukkit.configuration.file.YamlConfiguration

class SLDataOutputTest {
  // Bukkit を起動せずに既定文言と描画設定を使い、テスト後にキャッシュを戻す。
  private fun settingsField(name: String) =
      Class.forName("com.github.srain3.sociallikes.command.DialogSettingsKt")
          .getDeclaredField(name)
          .apply { isAccessible = true }

  private fun withDefaults(block: () -> Unit) {
    val field = settingsField("dialogStatsText")
    val old = field.get(null)
    val locale = Locale.getDefault(Locale.Category.FORMAT)
    try {
      Locale.setDefault(Locale.Category.FORMAT, Locale.US)
      field.set(null, DialogStatsText(File("unused"), emptyMap()))
      block()
    } finally {
      field.set(null, old)
      Locale.setDefault(Locale.Category.FORMAT, locale)
    }
  }

  @Test
  fun dump() = withDefaults {
    val text =
        Component.text("見出し\n")
            .append(Component.text("12件\n", NamedTextColor.GOLD))
            .append(Component.text("通常", NamedTextColor.GRAY))
    val type = PlainMessageDialogBody::class.java
    val body =
        Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, _ ->
          check(method.name == "contents")
          text
        }
    val section = DialogStatsSection("集計", body as PlainMessageDialogBody, true)
    val category = DialogStatsCategory.OVERVIEW
    val content =
        DialogStatsContent(
            "統計 / 対象",
            false,
            category,
            mapOf(category to listOf(section)),
            listOf(section),
            setOf(NamedTextColor.GRAY.value()),
        )
    assertEquals(
        "=== 統計 ===\n\n## 概要\n\n[集計]\n(gold) 12件\n通常\n",
        dialogStatsDumpText(content),
    )
  }

  @Test
  fun widths() {
    assertEquals(0, dialogPlotLayout(0, 3, 1).plotWidth)
    val plot = dialogPlotLayout(3, 2, 3)
    assertEquals(16, plot.plotWidth)
    assertEquals(
        listOf(2, 7, 12),
        plot.bars.map { it.startColumn },
    )
    assertEquals(18, uniformDialogAdvance("A あ"))
    assertEquals("　　", dialogFixedLabel("A", 18, '　').padding)
    assertEquals("", dialogHeatmapAdvancePad(3))
    assertEquals("\u00a0 ", dialogHeatmapAdvancePad(9))
    assertEquals("   ", dialogHeatmapAdvancePad(12))
  }

  @Test
  fun formatting() = withDefaults {
    assertEquals("−1,234", formatDelta(-1234))
    assertEquals("±0", formatDelta(0))
    assertEquals("33.3%", formatDialogPercent(1, 3))
    assertEquals("0.0%", formatDialogPercent(1, 0))
    assertEquals(
        listOf("0.0秒", "60.0秒", "1分", "1時間1分", "1日1時間"),
        listOf(-1L, 59999L, 60000L, 3660000L, 90000000L).map { formatDialogDuration(it) },
    )
  }

  @Test
  fun renderedWidths() = withDefaults {
    val style = DialogWidthStyle.ASCII_LOW
    val config =
        DialogRenderConfig(
            style,
            style.lineChar,
            style.emptyChar,
            style.fillerChar,
            style.labelStyle,
            style.rightAxisGap,
            1,
            1,
            2,
            2,
        )
    val size = DialogGraphSize.NORMAL
    val series =
        SLDataStatsService.LikeSeries(
            SLDataStatsService.Period.WEEK,
            List(4) {
              SLDataStatsService.LikeBucket("1/${it+1}", LocalDate.of(2026, 1, it + 1), it * 10)
            },
        )
    val graph = buildDialogGraph(series, size, config, emptySet<Int>(), false, 50)
    assertEquals(100, graph.plotWidthAdvance)
    // 現行のX軸はグラフ本体より広い。
    assertEquals(List(6) { 118 } + 166, graph.rowAdvances)
    val render = settingsField("dialogRenderConfig")
    val old = render.get(null)
    try {
      render.set(null, config)
      val stats =
          SLDataStatsService.ActivityRhythmStats(emptyList(), List(7) { List(24) { it } }, "", "")
      val component = dialogActivityHeatmapComponent(stats)
      val rows = PlainTextComponentSerializer.plainText().serialize(component).trimEnd().lines()
      assertEquals(8, rows.size)
      assertEquals(List(7) { 201 }, rows.drop(1).map { uniformDialogAdvance(it) })
    } finally {
      render.set(null, old)
    }
  }

  @Test
  fun styles() {
    assertEquals(
        DialogWidthStyle.ASCII_LOW,
        parseDialogRenderConfig(YamlConfiguration()) { error(it) }.widthStyle,
    )
    assertEquals(
        DialogWidthStyle.FULLWIDTH,
        parseDialogRenderConfig(YamlConfiguration().apply { set("style", " 9PX ") }) { error(it) }
            .widthStyle,
    )
    assertNull(DialogWidthStyle.parse("invalid"))
    val defaults = parseDialogRenderConfig(YamlConfiguration()) { error(it) }
    assertEquals(
        listOf(1, 1, 2, 2),
        listOf(
            defaults.normalHorizontalScale,
            defaults.normalVerticalScale,
            defaults.largeHorizontalScale,
            defaults.largeVerticalScale,
        ),
    )
    val warnings = mutableListOf<String>()
    val invalid =
        parseDialogRenderConfig(
            YamlConfiguration().apply {
              set("style", "invalid")
              set("normal.horizontal-scale", 0)
              set("large.vertical-scale", 99)
              set("large.horizontal-scale", "bad")
            },
            warnings::add,
        )
    assertEquals(defaults.copy(largeVerticalScale = 4), invalid)
    assertEquals(1, warnings.size)
    assertEquals('x', parseDialogGlyph("  ", 'x'))
    assertEquals('?', parseDialogGlyph("?invalid", 'x'))
    assertEquals("　", parseDialogGap(""))
    assertEquals("a\u00a0b", parseDialogGap("a b"))
  }

  @Test
  fun arguments() {
    assertEquals("WEEK", parseDialogRequest(listOf("bad")).period.toString())
    assertEquals(
        "MONTH",
        parseDialogRequest(listOf("Y", "Monthly", "bad")).period.toString(),
    )
    assertEquals(DialogStatsCategory.OVERVIEW, DialogStatsCategory.parse("TOP"))
    assertNull(DialogStatsCategory.parse("bad"))
  }

  @Test
  fun completion() {
    val type = CommandSender::class.java
    val sender =
        Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, _, _ ->
          error("unexpected sender access")
        } as CommandSender
    val command =
        object : Command("SLData") {
          override fun execute(sender: CommandSender, label: String, args: Array<out String>) =
              false
        }
    fun complete(vararg args: String) = SLData.onTabComplete(sender, command, "sldata", args)
    assertEquals(listOf("ranking", "server", "week", "month", "year"), complete(""))
    assertEquals(listOf("month"), complete("M"))
    assertEquals(emptyList(), complete("month", ""))
  }
}
