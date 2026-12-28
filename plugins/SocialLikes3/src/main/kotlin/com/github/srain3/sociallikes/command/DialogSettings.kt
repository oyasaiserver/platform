package com.github.srain3.sociallikes.command

import com.github.srain3.sociallikes.Tools
import java.io.File
import org.bukkit.configuration.file.YamlConfiguration

private const val DIALOG_CONFIG_FILE_NAME = "sldata-dialog.yml"
private const val DIALOG_STATS_TEXT_FILE_NAME = "sldata-stats2-text.md"

@Volatile private var dialogRenderConfig: DialogRenderConfig? = null
@Volatile private var dialogStatsText: DialogStatsText? = null

internal fun currentDialogRenderConfig(): DialogRenderConfig =
    dialogRenderConfig ?: loadDialogRenderConfig()

internal fun loadDialogRenderConfig(): DialogRenderConfig {
  val configFile = File(Tools.plugin.dataFolder, DIALOG_CONFIG_FILE_NAME)
  writeDefaultDialogConfigIfMissing(configFile)
  val yaml = YamlConfiguration.loadConfiguration(configFile)
  val config = parseDialogRenderConfig(yaml) { Tools.plugin.logger.warning(it) }
  dialogRenderConfig = config
  Tools.plugin.logger.info(
      "[SLData] Dialog config loaded file=${configFile.absolutePath} style=${config.widthStyle.name.lowercase()}" +
          " line='${config.lineChar}' empty='${config.emptyChar}' filler='${config.fillerChar}'" +
          " labels=${config.labelStyle.name.lowercase()} rightAxisGapAdvance=${uniformDialogAdvance(config.rightAxisGap)}"
  )
  return config
}

private fun currentDialogStatsText(): DialogStatsText = dialogStatsText ?: loadDialogStatsText()

internal fun loadDialogStatsText(): DialogStatsText {
  val textFile = File(Tools.plugin.dataFolder, DIALOG_STATS_TEXT_FILE_NAME)
  writeDefaultDialogStatsTextIfMissing(textFile)
  val entries = mutableMapOf<String, String>()
  var section: String? = null
  var row: String? = null
  var awaitingConfigBlock = false
  var inConfigBlock = false
  var awaitingDisplayImageBlock = false
  var inDisplayImageBlock = false

  textFile.readLines(Charsets.UTF_8).forEachIndexed { index, sourceLine ->
    val lineNumber = index + 1
    val line = sourceLine.trim()
    when {
      line.startsWith("### ") -> {
        val value = line.removePrefix("### ").trim()
        if (section == null || value.isBlank()) {
          Tools.plugin.logger.warning(
              "[SLData] stats2 text ${textFile.name}:$lineNumber has a row heading without a section; ignoring it"
          )
          row = null
        } else {
          row = value
          awaitingConfigBlock = true
        }
        inConfigBlock = false
      }
      line.startsWith("## ") -> {
        val value = line.removePrefix("## ").trim()
        if (value.isBlank()) {
          Tools.plugin.logger.warning(
              "[SLData] stats2 text ${textFile.name}:$lineNumber has an empty section heading; ignoring it"
          )
          section = null
          row = null
        } else {
          section = value
          row = null
          awaitingConfigBlock = true
        }
        inConfigBlock = false
      }
      line == "表示イメージ（例。実データではない）:" -> {
        awaitingConfigBlock = false
        awaitingDisplayImageBlock = true
      }
      awaitingDisplayImageBlock && line == "```" -> {
        awaitingDisplayImageBlock = false
        inDisplayImageBlock = true
      }
      inDisplayImageBlock && line == "```" -> inDisplayImageBlock = false
      awaitingDisplayImageBlock || inDisplayImageBlock -> Unit
      awaitingConfigBlock && line == "```" -> {
        awaitingConfigBlock = false
        inConfigBlock = true
      }
      inConfigBlock && line == "```" -> inConfigBlock = false
      line.isEmpty() || !inConfigBlock -> Unit
      ':' !in line || section == null ->
          Tools.plugin.logger.warning(
              "[SLData] stats2 text ${textFile.name}:$lineNumber is not 'key: value' inside a section; ignoring it"
          )
      else -> {
        val property = line.substringBefore(':').trim()
        val value = line.substringAfter(':').trim().replace("\\n", "\n")
        if (property.isBlank() || value.isBlank()) {
          Tools.plugin.logger.warning(
              "[SLData] stats2 text ${textFile.name}:$lineNumber has an empty key or value; using the built-in default for it"
          )
        } else {
          val key = listOfNotNull(section, row).joinToString(".") + ".${property}"
          if (entries.put(key, value) != null) {
            Tools.plugin.logger.warning(
                "[SLData] stats2 text ${textFile.name}:$lineNumber duplicates '$key'; the last valid value wins"
            )
          }
        }
      }
    }
  }
  return DialogStatsText(textFile, entries).also {
    dialogStatsText = it
    Tools.plugin.logger.info(
        "[SLData] stats2 text loaded file=${textFile.absolutePath} entries=${it.loadedEntryCount}"
    )
  }
}

private fun writeDefaultDialogStatsTextIfMissing(textFile: File) {
  if (textFile.isFile) return
  textFile.parentFile?.mkdirs()
  val defaults =
      Tools.plugin.getResource(DIALOG_STATS_TEXT_FILE_NAME)?.bufferedReader(Charsets.UTF_8)?.use {
        it.readText()
      }
          ?: run {
            Tools.plugin.logger.warning(
                "[SLData] Missing bundled $DIALOG_STATS_TEXT_FILE_NAME; stats2 uses Kotlin fallback text"
            )
            "# /sldata dialog stats2 文言定義\n"
          }
  textFile.writeText(defaults, Charsets.UTF_8)
  Tools.plugin.logger.info("[SLData] Created default stats2 text file=${textFile.absolutePath}")
}

internal fun stats2Text(
    key: String,
    fallback: String,
    variables: Map<String, Any?> = emptyMap(),
): String {
  val template = currentDialogStatsText().entries[key] ?: fallback
  val unresolved = Regex("\\{([a-z_]+)}").findAll(template).map { it.groupValues[1] }.toSet()
  if (unresolved.any { it !in variables }) {
    Tools.plugin.logger.warning(
        "[SLData] stats2 text '$key' has an unknown placeholder; using its built-in default"
    )
    return fallback
  }
  return unresolved.fold(template) { text, variable ->
    text.replace("{$variable}", variables.getValue(variable).toString())
  }
}

private fun writeDefaultDialogConfigIfMissing(configFile: File) {
  if (configFile.isFile) return
  configFile.parentFile?.mkdirs()
  configFile.writeText(
      """
      # SocialLikes3 /sldata dialog text renderer.
      # Change this file, then run /sldata dialog reload. No plugin rebuild is needed.
      #
      # style chooses one width family for every graph character.
      #   ascii-low = 5px cells with ▁ as grid/axis.
      #   fullwidth = 9px cells: labels, fillers, grid, empty cells, and right-axis gap all use 9px glyphs.
      #
      # Deprecated legacy keys (line-char, empty-char, label-style, right-axis-gap) are ignored
      # after style is selected. Mixing 5px and 9px glyphs breaks the Paper dialog layout.
      style: "ascii-low"

      normal:
        horizontal-scale: 1
        vertical-scale: 1

      large:
        horizontal-scale: 2
        vertical-scale: 2
      """
          .trimIndent() + "\n"
  )
}

internal fun parseDialogRenderConfig(
    yaml: YamlConfiguration,
    warn: (String) -> Unit,
): DialogRenderConfig {
  val style = parseDialogWidthStyle(yaml, warn)
  return DialogRenderConfig(
      widthStyle = style,
      lineChar = style.lineChar,
      emptyChar = style.emptyChar,
      fillerChar = style.fillerChar,
      labelStyle = style.labelStyle,
      rightAxisGap = style.rightAxisGap,
      normalHorizontalScale = yaml.getInt("normal.horizontal-scale", 1).coerceIn(1, 4),
      normalVerticalScale = yaml.getInt("normal.vertical-scale", 1).coerceIn(1, 4),
      largeHorizontalScale = yaml.getInt("large.horizontal-scale", 2).coerceIn(1, 4),
      largeVerticalScale = yaml.getInt("large.vertical-scale", 2).coerceIn(1, 4),
  )
}

private fun parseDialogWidthStyle(
    yaml: YamlConfiguration,
    warn: (String) -> Unit,
): DialogWidthStyle {
  val explicitStyle = yaml.getString("style")?.trim()?.takeIf { it.isNotEmpty() }
  if (explicitStyle != null) {
    val parsed = DialogWidthStyle.parse(explicitStyle)
    if (parsed != null) {
      warnIgnoredLegacyDialogWidthKeys(yaml, parsed, warn)
      return parsed
    }
    warn(
        "[SLData] Dialog config has invalid style='$explicitStyle'; falling back to style=ascii-underscore"
    )
    return DialogWidthStyle.ASCII_LOW
  }

  val legacyEntries = dialogLegacyWidthEntries(yaml)
  val labelStyle = DialogWidthStyle.parse(yaml.getString("label-style"))
  val selectedStyle = labelStyle ?: legacyEntries.firstOrNull()?.style ?: DialogWidthStyle.ASCII_LOW
  val mixedStyles = (legacyEntries.map { it.style } + listOfNotNull(labelStyle)).distinct()
  if (legacyEntries.isNotEmpty() || yaml.contains("label-style")) {
    val details =
        (legacyEntries.map { "${it.key}='${it.value}'=>${it.style.name.lowercase()}" } +
                listOfNotNull(
                    yaml.getString("label-style")?.let {
                      "label-style='$it'=>${selectedStyle.name.lowercase()}"
                    }
                ))
            .joinToString(", ")
    val levelMessage =
        if (mixedStyles.size > 1) "mixed legacy width settings" else "legacy width settings"
    warn(
        "[SLData] Dialog config uses $levelMessage ($details); selected style=${selectedStyle.name.lowercase()} and ignored individual width glyphs"
    )
  }
  return selectedStyle
}

private fun warnIgnoredLegacyDialogWidthKeys(
    yaml: YamlConfiguration,
    selectedStyle: DialogWidthStyle,
    warn: (String) -> Unit,
) {
  val keys =
      listOf("line-char", "empty-char", "label-style", "right-axis-gap").filter {
        yaml.contains(it)
      }
  if (keys.isEmpty()) return
  warn(
      "[SLData] Dialog config style=${selectedStyle.name.lowercase()} is authoritative; ignored legacy width keys: ${keys.joinToString(",")}"
  )
}

private data class DialogLegacyWidthEntry(
    val key: String,
    val value: String,
    val style: DialogWidthStyle,
)

private fun dialogLegacyWidthEntries(yaml: YamlConfiguration): List<DialogLegacyWidthEntry> =
    listOfNotNull(
        dialogGlyphWidthEntry(yaml, "line-char"),
        dialogGlyphWidthEntry(yaml, "empty-char"),
        dialogGapWidthEntry(yaml, "right-axis-gap"),
    )

private fun dialogGlyphWidthEntry(
    yaml: YamlConfiguration,
    key: String,
): DialogLegacyWidthEntry? {
  if (!yaml.contains(key)) return null
  val value = yaml.getString(key) ?: return null
  val glyph = parseDialogGlyph(value, '▁')
  val style = dialogWidthStyleForAdvance(uniformDialogAdvance(glyph))
  return DialogLegacyWidthEntry(key, value, style)
}

private fun dialogGapWidthEntry(
    yaml: YamlConfiguration,
    key: String,
): DialogLegacyWidthEntry? {
  if (!yaml.contains(key)) return null
  val value = yaml.getString(key) ?: return null
  val gap = parseDialogGap(value)
  val advance = uniformDialogAdvance(gap).let { if (gap.isEmpty()) 5 else it / gap.length }
  val style = dialogWidthStyleForAdvance(advance)
  return DialogLegacyWidthEntry(key, value, style)
}

private fun dialogWidthStyleForAdvance(advance: Int): DialogWidthStyle =
    if (advance >= DialogWidthStyle.FULLWIDTH.cellAdvancePx) DialogWidthStyle.FULLWIDTH
    else DialogWidthStyle.ASCII_LOW

internal fun parseDialogGlyph(raw: String?, defaultChar: Char): Char {
  val value = raw?.trim().orEmpty()
  return when {
    value.isEmpty() -> defaultChar
    value.equals("underscore", ignoreCase = true) -> '▁'
    value.equals("dash", ignoreCase = true) -> '─'
    value.equals("fullwidth-underscore", ignoreCase = true) -> '＿'
    else -> value.first()
  }
}

internal fun parseDialogGap(raw: String?): String =
    when (val value = raw ?: "") {
      "" -> fullSpace(1)
      "\\s",
      "space" -> nbsp(1)
      "\\u00A0",
      "nbsp" -> nbsp(1)
      "\\u3000",
      "fullspace",
      "full-space" -> fullSpace(1)
      else -> value.replace(' ', DIALOG_NBSP)
    }

internal data class DialogStatsText(
    val source: File,
    val entries: Map<String, String>,
) {
  val loadedEntryCount: Int = entries.size
}

internal enum class DialogLabelStyle {
  FULLWIDTH,
  ASCII;

  companion object {
    fun parse(raw: String?): DialogLabelStyle =
        when (raw?.lowercase()) {
          "ascii",
          "halfwidth",
          "half-width" -> ASCII
          else -> FULLWIDTH
        }
  }
}

internal enum class DialogWidthStyle(
    val labelStyle: DialogLabelStyle,
    val lineChar: Char,
    val emptyChar: Char,
    val fillerChar: Char,
    val rightAxisGap: String,
    val barBlocks: CharArray,
    val cellAdvancePx: Int,
    val gridVisible: Boolean = true,
) {
  ASCII_HYPHEN(
      DialogLabelStyle.ASCII,
      '▁',
      '▁',
      '▁',
      "",
      charArrayOf('▁', '▂', '▃', '▄', '▅', '▆', '▇', '█'),
      5,
  ),
  ASCII_UNDERSCORE(
      DialogLabelStyle.ASCII,
      '▁',
      '▁',
      '▁',
      "",
      charArrayOf('▁', '▂', '▃', '▄', '▅', '▆', '▇', '█'),
      5,
  ),
  ASCII_LOW(
      DialogLabelStyle.ASCII,
      '▁',
      '▁',
      '▁',
      "",
      charArrayOf('▁', '▂', '▃', '▄', '▅', '▆', '▇', '█'),
      5,
  ),
  ASCII_CLEAN(
      DialogLabelStyle.ASCII,
      '▁',
      '▁',
      '▁',
      "",
      charArrayOf('▁', '▂', '▃', '▄', '▅', '▆', '▇', '█'),
      5,
      false,
  ),
  FULLWIDTH(
      DialogLabelStyle.FULLWIDTH,
      '＿',
      DIALOG_FULL_SPACE,
      DIALOG_FULL_SPACE,
      DIALOG_FULL_SPACE.toString(),
      CharArray(8) { '⬛' },
      9,
  );

  companion object {
    fun parse(raw: String?): DialogWidthStyle? =
        when (raw?.trim()?.lowercase()) {
          "ascii",
          "hyphen",
          "hyphen-axis",
          "minus",
          "ascii-hyphen",
          "halfwidth",
          "half-width",
          "5px" -> ASCII_HYPHEN
          "underscore",
          "under",
          "under-axis",
          "ascii-underscore" -> ASCII_UNDERSCORE
          "low",
          "lowline",
          "low-line",
          "low-axis",
          "blockline",
          "ascii-low" -> ASCII_LOW
          "clean",
          "nogrid",
          "no-grid",
          "gridless",
          "ascii-clean" -> ASCII_CLEAN
          "fullwidth",
          "full-width",
          "wide",
          "9px" -> FULLWIDTH
          else -> null
        }
  }
}

internal data class DialogRenderConfig(
    val widthStyle: DialogWidthStyle,
    val lineChar: Char,
    val emptyChar: Char,
    val fillerChar: Char,
    val labelStyle: DialogLabelStyle,
    val rightAxisGap: String,
    val normalHorizontalScale: Int,
    val normalVerticalScale: Int,
    val largeHorizontalScale: Int,
    val largeVerticalScale: Int,
) {
  fun withWidthStyle(style: DialogWidthStyle): DialogRenderConfig =
      copy(
          widthStyle = style,
          lineChar = style.lineChar,
          emptyChar = style.emptyChar,
          fillerChar = style.fillerChar,
          labelStyle = style.labelStyle,
          rightAxisGap = style.rightAxisGap,
      )

  // 2026-08-17: 週次いいねグラフの棒間隔が広すぎて見づらいというユーザー指摘に対応するため、
  // このグラフだけ横方向スケールを落とせるようにする(棒幅・間隔とも比例して縮む)。
  fun withLargeHorizontalScale(scale: Int): DialogRenderConfig =
      copy(largeHorizontalScale = scale.coerceIn(1, 4))
}
