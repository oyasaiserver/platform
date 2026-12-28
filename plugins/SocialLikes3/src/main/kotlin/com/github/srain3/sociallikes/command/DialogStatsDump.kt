package com.github.srain3.sociallikes.command

import com.github.srain3.sociallikes.Tools
import java.io.File
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer

private const val DIALOG_STATS_DUMP_FILE_NAME = "sldata-stats2-dump.txt"

private val dialogStatsPlainTextSerializer = PlainTextComponentSerializer.plainText()

internal fun saveDialogStatsDump(statsContent: DialogStatsContent): File {
  Tools.plugin.dataFolder.mkdirs()
  val outputFile = File(Tools.plugin.dataFolder, DIALOG_STATS_DUMP_FILE_NAME)
  outputFile.writeText(dialogStatsDumpText(statsContent), Charsets.UTF_8)
  return outputFile
}

internal fun dialogStatsDumpText(statsContent: DialogStatsContent): String =
    buildString {
          appendLine("=== ${statsContent.title.substringBefore(" / ")} ===")
          statsContent.categories.forEach { (category, sections) ->
            appendLine()
            appendLine("## ${dialogStatsCategoryLabel(category)}")
            sections.forEach { section ->
              appendLine()
              appendLine("[${section.title}]")
              val plainLines =
                  dialogStatsPlainTextSerializer.serialize(section.body.contents()).lines()
              val colors =
                  dialogComponentLineColors(
                      section.body.contents(),
                      statsContent.defaultDumpColorValues,
                  )
              val startIndex = if (section.dumpSkipsFirstLine) 1 else 0
              plainLines.drop(startIndex).forEachIndexed { index, line ->
                val colorName = colors.getOrNull(startIndex + index)?.let(::dialogDumpColorName)
                appendLine(if (colorName == null) line else "($colorName) $line")
              }
            }
          }
        }
        .trimEnd() + "\n"

private fun dialogComponentLineColors(
    component: Component,
    defaultColorValues: Set<Int>,
): List<TextColor?> {
  val lineColors = mutableListOf<TextColor?>()
  var currentLineColor: TextColor? = null

  fun appendText(text: String, color: TextColor?) {
    text.forEach { character ->
      if (character == '\n') {
        lineColors += currentLineColor
        currentLineColor = null
      } else if (
          currentLineColor == null &&
              color != null &&
              color.value() !in defaultColorValues &&
              !character.isWhitespace()
      ) {
        currentLineColor = color
      }
    }
  }

  fun visit(part: Component, inheritedColor: TextColor?) {
    val color = part.color() ?: inheritedColor
    if (part is TextComponent) appendText(part.content(), color)
    part.children().forEach { child -> visit(child, color) }
  }

  visit(component, null)
  lineColors += currentLineColor
  return lineColors
}

private fun dialogDumpColorName(color: TextColor): String =
    when (color.value()) {
      NamedTextColor.BLACK.value() -> "black"
      NamedTextColor.DARK_BLUE.value() -> "dark_blue"
      NamedTextColor.DARK_GREEN.value() -> "dark_green"
      NamedTextColor.DARK_AQUA.value() -> "dark_aqua"
      NamedTextColor.DARK_RED.value() -> "dark_red"
      NamedTextColor.DARK_PURPLE.value() -> "dark_purple"
      NamedTextColor.GOLD.value() -> "gold"
      NamedTextColor.GRAY.value() -> "gray"
      NamedTextColor.DARK_GRAY.value() -> "dark_gray"
      NamedTextColor.BLUE.value() -> "blue"
      NamedTextColor.GREEN.value() -> "green"
      NamedTextColor.AQUA.value() -> "aqua"
      NamedTextColor.RED.value() -> "red"
      NamedTextColor.LIGHT_PURPLE.value() -> "light_purple"
      NamedTextColor.YELLOW.value() -> "yellow"
      NamedTextColor.WHITE.value() -> "white"
      else -> String.format("#%06x", color.value())
    }
