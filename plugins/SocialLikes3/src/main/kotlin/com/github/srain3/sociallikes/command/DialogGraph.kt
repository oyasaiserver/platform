package com.github.srain3.sociallikes.command

import com.github.srain3.sociallikes.Tools
import com.github.srain3.sociallikes.stats.SLDataStatsService
import com.github.srain3.sociallikes.stats.SLDataStatsService.LikeSeries
import com.github.srain3.sociallikes.stats.SLDataStatsService.Period
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor

private const val DIALOG_AXIS_MAX = 7500
private const val DIALOG_AXIS_DIVISIONS = 5

// Weekly graph layout constants; unrelated to the 24-cell ranking bar above.
private const val DIALOG_BAR_WIDTH_CHARS = 1
// A 2x vertical graph needs enough horizontal room for its Japanese X-axis labels.  Four base
// cells become eight cells at 2x, which gives each categorical label its own column.
private const val DIALOG_BAR_GAP_CHARS = 4

private fun likeAxisMaxForDisplay(peak: Int): Int =
    if (peak <= DIALOG_AXIS_MAX) DIALOG_AXIS_MAX else SLDataStatsService.niceMax(peak)

internal enum class DialogGraphSize(
    val label: String,
    val arg: String,
    val horizontalScale: Int,
    val verticalScale: Int,
) {
  NORMAL("通常", "normal", 1, 1),
  LARGE("2倍", "large", 2, 2);

  companion object {
    fun parse(raw: String?): DialogGraphSize? =
        when (raw?.lowercase()) {
          "normal",
          "default",
          "1x" -> NORMAL
          "large",
          "big",
          "2x",
          "double" -> LARGE
          else -> null
        }
  }
}

internal data class DialogGraph(
    val component: Component,
    val plain: String,
    val axisMax: Int,
    val ticks: List<Int>,
    val widthStyle: DialogWidthStyle,
    val cellAdvancePx: Int,
    val width: Int,
    val plotWidthChars: Int,
    val plotWidthAdvance: Int,
    val rightAxisWidthChars: Int,
    val graphRowChars: Int,
    val xAxisRowChars: Int,
    val graphRows: Int,
    val barWidthChars: Int,
    val barGapChars: Int,
    val rowAdvances: List<Int>,
    val lineAdvances: List<DialogLineAdvance>,
    val glyphAdvances: Map<Char, Int>,
    val latestBarColumn: Int,
    val latestMarkerColumn: Int?,
    val latestMarkerRow: Int?,
    val glyphMetrics: List<DialogGlyphMetric>,
    val diagnostics: DialogGraphDiagnostics,
)

internal data class DialogLineAdvance(
    val name: String,
    val chars: Int,
    val advancePx: Int,
    val hasAsciiSpace: Boolean,
)

internal data class DialogGraphDiagnostics(
    val horizontalScale: Int,
    val verticalScale: Int,
    val plotStartColumn: Int,
    val plotEndColumn: Int,
    val rightAxisStartColumn: Int,
    val plotMarginLeftChars: Int,
    val plotMarginRightChars: Int,
    val bars: List<DialogBarDiagnostics>,
    val xLabels: List<DialogXAxisDiagnostics>,
    val yLabels: List<DialogYAxisDiagnostics>,
) {
  val plotMarginDeltaChars: Int
    get() = plotMarginRightChars - plotMarginLeftChars

  val barGaps: List<Int>
    get() = bars.zipWithNext { left, right -> right.startColumn - left.endColumn - 1 }
}

internal data class DialogBarDiagnostics(
    val index: Int,
    val label: String,
    val count: Int,
    val startColumn: Int,
    val endColumn: Int,
    val centerColumn: Int,
)

internal data class DialogXAxisDiagnostics(
    val bucketIndex: Int,
    val label: String,
    val barCenterColumn: Int,
    val labelStartColumn: Int,
    val labelCenterColumn: Int,
    val idealStartColumn: Int,
    val barCenterPx: Double,
    val labelStartPx: Int,
    val labelCenterPx: Double,
) {
  val deltaColumns: Int
    get() = labelCenterColumn - barCenterColumn

  val deltaPx: Double
    get() = labelCenterPx - barCenterPx
}

internal data class DialogYAxisDiagnostics(
    val value: Int,
    val labelRow: Int,
    val tickRow: Int,
) {
  val deltaRows: Int
    get() = labelRow - tickRow
}

internal fun buildDialogGraph(
    series: LikeSeries,
    size: DialogGraphSize,
    config: DialogRenderConfig,
    incompleteBucketIndices: Set<Int> = emptySet(),
    showAllXAxisLabels: Boolean = false,
    axisMaxOverride: Int = likeAxisMaxForDisplay(series.peak),
): DialogGraph {
  val axisMax = axisMaxOverride
  val ticks = SLDataStatsService.axisTicks(axisMax, DIALOG_AXIS_DIVISIONS)
  val blocks = config.widthStyle.barBlocks
  val horizontalScale =
      when (size) {
        DialogGraphSize.NORMAL -> config.normalHorizontalScale
        DialogGraphSize.LARGE -> config.largeHorizontalScale
      }
  val verticalScale =
      when (size) {
        DialogGraphSize.NORMAL -> config.normalVerticalScale
        DialogGraphSize.LARGE -> config.largeVerticalScale
      }
  val graphRows = DIALOG_AXIS_DIVISIONS * verticalScale + 1
  val bucketCount = series.buckets.size
  val (barWidthChars, barGapChars) =
      when (size) {
        DialogGraphSize.NORMAL ->
            max(1, DIALOG_BAR_WIDTH_CHARS * horizontalScale) to
                max(0, DIALOG_BAR_GAP_CHARS * horizontalScale)
        DialogGraphSize.LARGE -> {
          val barWidth = max(1, DIALOG_BAR_WIDTH_CHARS * horizontalScale)
          val baseGap = max(0, DIALOG_BAR_GAP_CHARS * horizontalScale)
          if (bucketCount <= 5) {
            barWidth to baseGap
          } else {
            // バケット数が多い場合、全体のプロット幅が標準（50セル程度）に収まるよう隙間を自動調整
            val targetWidth = 50
            val gap = max(1, (targetWidth - 1 - bucketCount * barWidth) / bucketCount)
            barWidth to gap
          }
        }
      }
  val maxUnits = (graphRows - 1) * blocks.size
  val values =
      series.buckets.map { bucket ->
        if (bucket.count <= 0 || axisMax <= 0) 0
        else
            ceil(bucket.count.toDouble() / axisMax.toDouble() * maxUnits.toDouble())
                .toInt()
                .coerceIn(1, maxUnits)
      }
  val plain = StringBuilder()
  var component = Component.empty().font(DIALOG_FONT)
  val gridColor = TextColor.color(104, 112, 124)
  val hiddenColor = TextColor.color(0, 0, 0)
  val barColor = TextColor.color(108, 205, 117)
  val latestColor = TextColor.color(247, 188, 72)
  val peakColor = TextColor.color(126, 224, 142)
  // 2026-08-17: 集計途中の当月を`░`(送り幅が他のブロック文字と1px違い列がずれる)で表す方式をやめ、
  // 文字は他と同じブロック文字のまま色だけで区別する(ユーザー要望、DIALOG_STYLE.md「使う文字」参照)。
  val incompleteColor = TextColor.color(130, 170, 210)
  val baseGridColor = if (config.widthStyle.gridVisible) gridColor else hiddenColor
  val rowAdvances = mutableListOf<Int>()
  val lineAdvances = mutableListOf<DialogLineAdvance>()
  val usedGlyphs = sortedSetOf<Char>()
  val rightLabelWidth = ticks.maxOf { formatDialogAxisCount(it).length }
  val layout = dialogPlotLayout(series.buckets.size, barWidthChars, barGapChars)
  val plotWidth = layout.plotWidth
  val plotStartColumn = 0
  val rightAxisWidthChars = config.rightAxisGap.length + rightLabelWidth
  val graphRowChars = plotWidth + rightAxisWidthChars
  val xLabels = dialogXAxisLabels(series, layout, config, showAllXAxisLabels)
  val xAxisRowChars = xLabels.text.length + rightAxisWidthChars
  val yAxisLabels = dialogYAxisLabels(axisMax, graphRows, verticalScale, config)
  val latestIndex = series.buckets.lastIndex
  val latestUnits = values.getOrElse(latestIndex) { 0 }
  val latestBarColumn =
      if (latestIndex >= 0) layout.bars.getOrNull(latestIndex)?.centerColumn ?: -1 else -1
  val latestMarkerColumn: Int? = null
  val latestMarkerRow: Int? = null

  fun append(text: String, color: TextColor) {
    plain.append(text)
    component = component.append(Component.text(text, color).font(DIALOG_FONT))
    text.forEach { if (it != '\n') usedGlyphs += it }
  }

  fun appendWithHover(text: String, color: TextColor, hover: Component?) {
    plain.append(text)
    val piece = Component.text(text, color).font(DIALOG_FONT)
    component = component.append(if (hover != null) piece.hoverEvent(hover) else piece)
    text.forEach { if (it != '\n') usedGlyphs += it }
  }

  fun appendRightAxisLabel(value: Int?) {
    append(config.rightAxisGap, hiddenColor)
    val label = value?.let { formatDialogAxisCount(it) } ?: ""
    val padding = (rightLabelWidth - label.length).coerceAtLeast(0)
    append(fullSpace(padding), hiddenColor)
    append(label, gridColor)
  }

  fun recordLineAdvance(name: String) {
    val line = plain.lines().last()
    val advance = uniformDialogAdvance(line)
    rowAdvances += advance
    lineAdvances += DialogLineAdvance(name, line.length, advance, line.contains(' '))
  }

  (0 until graphRows).forEach { row ->
    val chars = CharArray(plotWidth) { config.lineChar }
    val colors = MutableList(plotWidth) { baseGridColor }
    val hovers = MutableList<Component?>(plotWidth) { null }
    series.buckets.forEachIndexed { index, bucket ->
      val rowBottomUnits = (graphRows - row - 1) * blocks.size
      val cellUnits = (values[index] - rowBottomUnits).coerceIn(0, blocks.size)
      val bar = layout.bars[index]
      val char =
          when {
            row == latestMarkerRow && index == latestIndex -> null
            cellUnits >= blocks.size -> blocks.last()
            cellUnits > 0 -> blocks[cellUnits - 1]
            else -> config.emptyChar
          }
      val cellHover =
          if (cellUnits > 0)
              Component.text()
                  .append(Component.text("${bucket.label}\n", NamedTextColor.GRAY))
                  .append(Component.text("${formatCount(bucket.count)}件", NamedTextColor.YELLOW))
                  .build()
          else null
      if (row == latestMarkerRow && index == latestIndex) {
        buildDialogMarkedBarCell(bar.width).forEachIndexed { offset, markedChar ->
          val column = bar.startColumn + offset
          if (column in chars.indices) {
            chars[column] = markedChar
            colors[column] = latestColor
            hovers[column] = cellHover
          }
        }
      } else if (cellUnits >= blocks.size) {
        val color =
            when {
              index in incompleteBucketIndices -> incompleteColor
              index == series.buckets.lastIndex -> latestColor
              bucket.count == series.peak -> peakColor
              else -> barColor
            }
        (bar.startColumn..bar.endColumn).forEach { column ->
          chars[column] = char ?: blocks.last()
          colors[column] = color
          hovers[column] = cellHover
        }
      } else if (cellUnits > 0) {
        val color =
            when {
              index in incompleteBucketIndices -> incompleteColor
              index == series.buckets.lastIndex -> latestColor
              bucket.count == series.peak -> peakColor
              else -> barColor
            }
        (bar.startColumn..bar.endColumn).forEach { column ->
          chars[column] = char ?: blocks[cellUnits - 1]
          colors[column] = color
          hovers[column] = cellHover
        }
      } else {
        (bar.startColumn..bar.endColumn).forEach { column ->
          chars[column] = config.emptyChar
          colors[column] = baseGridColor
        }
      }
    }
    appendColoredCharsWithHover(chars, colors, hovers, ::appendWithHover)
    appendRightAxisLabel(yAxisLabels.firstOrNull { it.labelRow == row }?.value)
    recordLineAdvance("graph-row-${row + 1}")
    append("\n", gridColor)
  }

  val xAxisColors = MutableList(xLabels.text.length) { hiddenColor }
  xLabels.labels.forEach { label ->
    label.label.indices.forEach { offset ->
      val column = label.startColumn + offset
      if (column in xAxisColors.indices) xAxisColors[column] = gridColor
    }
  }
  appendColoredChars(xLabels.text.toCharArray(), xAxisColors, ::append)
  append(config.rightAxisGap, hiddenColor)
  validateDialogLineAdvanceInvariant(size, config, lineAdvances)
  append(fullSpace(rightLabelWidth), hiddenColor)
  recordLineAdvance("x-axis")

  return DialogGraph(
      component,
      plain.toString().trimEnd(),
      axisMax,
      ticks,
      config.widthStyle,
      config.widthStyle.cellAdvancePx,
      rowAdvances.maxOrNull() ?: 0,
      plotWidth,
      uniformDialogAdvance(config.lineChar.toString().repeat(plotWidth)),
      rightAxisWidthChars,
      graphRowChars,
      xAxisRowChars,
      graphRows,
      barWidthChars,
      barGapChars,
      rowAdvances,
      lineAdvances,
      usedGlyphs.associateWith { uniformDialogAdvance(it.toString()) },
      latestBarColumn,
      latestMarkerColumn,
      latestMarkerRow,
      dialogMeasuredGlyphMetrics + dialogFullWidthMeasuredGlyphMetrics,
      DialogGraphDiagnostics(
          horizontalScale,
          verticalScale,
          plotStartColumn,
          (plotStartColumn + plotWidth - 1).coerceAtLeast(plotStartColumn),
          plotStartColumn + plotWidth,
          layout.leftMargin,
          layout.rightMargin,
          layout.bars.map { bar ->
            DialogBarDiagnostics(
                bar.index,
                series.buckets[bar.index].label,
                series.buckets[bar.index].count,
                bar.startColumn,
                bar.endColumn,
                bar.centerColumn,
            )
          },
          xLabels.labels.map {
            DialogXAxisDiagnostics(
                it.bucketIndex,
                it.label,
                plotStartColumn + it.anchorColumn,
                plotStartColumn + it.startColumn,
                plotStartColumn + it.centerColumn,
                plotStartColumn + it.idealStartColumn,
                it.barCenterPx,
                it.labelStartPx,
                it.labelCenterPx,
            )
          },
          yAxisLabels.map { DialogYAxisDiagnostics(it.value, it.labelRow, it.tickRow) },
      ),
  )
}

private fun appendColoredChars(
    chars: CharArray,
    colors: List<TextColor>,
    append: (String, TextColor) -> Unit,
) {
  if (chars.isEmpty()) return
  var start = 0
  var color = colors.first()
  for (index in 1..chars.lastIndex) {
    if (colors[index] != color) {
      append(String(chars, start, index - start), color)
      start = index
      color = colors[index]
    }
  }
  append(String(chars, start, chars.size - start), color)
}

/**
 * [appendColoredChars]のホバー対応版。色に加えてホバーが変わったところでも区切って追加する (2026-08-17:
 * 棒グラフのセルにカーソルを合わせると件数を表示できるようにするため追加)。
 */
private fun appendColoredCharsWithHover(
    chars: CharArray,
    colors: List<TextColor>,
    hovers: List<Component?>,
    append: (String, TextColor, Component?) -> Unit,
) {
  if (chars.isEmpty()) return
  var start = 0
  var color = colors.first()
  var hover = hovers.first()
  for (index in 1..chars.lastIndex) {
    if (colors[index] != color || hovers[index] !== hover) {
      append(String(chars, start, index - start), color, hover)
      start = index
      color = colors[index]
      hover = hovers[index]
    }
  }
  append(String(chars, start, chars.size - start), color, hover)
}

internal fun validateDialogLineAdvanceInvariant(
    size: DialogGraphSize,
    config: DialogRenderConfig,
    lineAdvances: List<DialogLineAdvance>,
) {
  val distinctAdvances = lineAdvances.map { it.advancePx }.distinct()
  if (distinctAdvances.size <= 1) return
  val details =
      lineAdvances.joinToString("; ") {
        "${it.name}=chars:${it.chars},advance:${it.advancePx},asciiSpace:${it.hasAsciiSpace}"
      }
  val message =
      "[SLData] ERROR Dialog line advance invariant failed style=${config.widthStyle.name.lowercase()}" +
          " size=${size.arg} expectedSingleAdvance=true advances=${distinctAdvances.joinToString("/")}" +
          " lines=[$details]"
  Tools.plugin.logger.severe(message)
  if (java.lang.Boolean.getBoolean("sociallikes3.sldata.dialog.strictWidth")) {
    error(message)
  }
}

private fun formatDialogMarkerRow(row: Int?): String =
    when (row) {
      null -> "none"
      -1 -> "abovePlot"
      else -> row.toString()
    }

internal fun dialogSubtitle(
    series: LikeSeries,
    size: DialogGraphSize,
    config: DialogRenderConfig,
): String =
    "${series.period.label} ／ ${size.label} ／ 合計 ${formatDialogCount(series.total, config.labelStyle)} ／ ピーク ${formatDialogCount(series.peak, config.labelStyle)}"

private fun formatDialogPx(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString() else "%.1f".format(value)

private fun formatDialogXAxisLabel(period: Period, rawLabel: String): String {
  val compact = compactBucketLabel(period, rawLabel)
  if (period == Period.MONTH) return toDialogFullWidth("${compact}月")
  if (period != Period.WEEK) return toDialogFullWidth(compact)
  val parts = compact.split("/")
  if (parts.size != 2) return toDialogFullWidth(compact)
  val month = parts[0].toIntOrNull() ?: return toDialogFullWidth(compact)
  val day = parts[1].toIntOrNull() ?: return toDialogFullWidth(compact)
  return toDialogFullWidth("${month}月${day}日")
}

internal data class DialogPlotLayout(
    val plotWidth: Int,
    val leftMargin: Int,
    val rightMargin: Int,
    val bars: List<DialogBarLayout>,
)

internal data class DialogBarLayout(
    val index: Int,
    val startColumn: Int,
    val width: Int,
) {
  val endColumn: Int
    get() = startColumn + width - 1

  val centerColumn: Int
    get() = startColumn + width / 2
}

internal fun dialogPlotLayout(
    bucketCount: Int,
    barWidthChars: Int,
    barGapChars: Int,
): DialogPlotLayout {
  if (bucketCount <= 0) return DialogPlotLayout(0, 0, 0, emptyList())
  val slotWidth = barWidthChars + barGapChars
  val leftMargin = (barGapChars + 1) / 2
  val rightMargin = leftMargin
  val bars =
      (0 until bucketCount).map { index ->
        DialogBarLayout(index, index * slotWidth + leftMargin, barWidthChars)
      }
  val plotWidth =
      leftMargin + bucketCount * barWidthChars + (bucketCount - 1) * barGapChars + rightMargin
  return DialogPlotLayout(plotWidth, leftMargin, rightMargin, bars)
}

private fun buildDialogMarkedBarCell(barWidthChars: Int): String {
  if (barWidthChars <= 1) return "▼"
  val chars = CharArray(barWidthChars) { '─' }
  chars[(barWidthChars / 2).coerceIn(0, barWidthChars - 1)] = '▼'
  return String(chars)
}

private data class DialogXAxisLabels(
    val text: String,
    val labels: List<DialogXAxisLabel>,
)

private data class DialogXAxisLabel(
    val bucketIndex: Int,
    val label: String,
    val anchorColumn: Int,
    val startColumn: Int,
    val centerColumn: Int,
    val idealStartColumn: Int,
    val barCenterPx: Double,
    val labelStartPx: Int,
    val labelCenterPx: Double,
)

private data class DialogYAxisLabel(
    val value: Int,
    val tickRow: Int,
    val labelRow: Int,
)

private fun dialogXAxisLabels(
    series: LikeSeries,
    layout: DialogPlotLayout,
    config: DialogRenderConfig,
    showAllBuckets: Boolean = false,
): DialogXAxisLabels {
  if (showAllBuckets) return dialogAllBucketXAxisLabels(series, layout, config)
  // 2026-08-17: ラベルの無い箇所はhiddenColorで塗って見えなくする想定だったが、▁の線がうっすら
  // 見えてしまっていた(ユーザー指摘)。NBSPは送り幅が▁と同じ(5px)なので、以降の位置計算
  // (config.lineChar基準)はそのままで、実際に印字される文字だけ本当に空のグリフに差し替える。
  val chars = DIALOG_NBSP.toString().repeat(layout.plotWidth).toCharArray()
  val placed = mutableListOf<DialogXAxisLabel>()
  val targets =
      listOf(0, series.buckets.lastIndex / 2, series.buckets.lastIndex).distinct().mapNotNull {
          index ->
        series.buckets.getOrNull(index)?.let {
          val label = formatDialogXAxisLabel(series.period, it.label)
          index to label
        }
      }

  targets.forEach { (bucketIndex, label) ->
    val anchor = layout.bars.getOrNull(bucketIndex)?.centerColumn ?: return@forEach
    val plotAdvance = uniformDialogAdvance(config.lineChar.toString().repeat(layout.plotWidth))
    val cellAdvance = uniformDialogAdvance(config.lineChar)
    val labelAdvance = uniformDialogAdvance(label)
    val maxStart = (layout.plotWidth - label.length).coerceAtLeast(0)
    val barCenterPx =
        uniformDialogAdvance(config.lineChar.toString().repeat(anchor)) + cellAdvance / 2.0
    val idealStart =
        when (bucketIndex) {
          0 -> 0
          series.buckets.lastIndex -> ((plotAdvance - labelAdvance + cellAdvance / 2) / cellAdvance)
          else -> anchor - label.length / 2
        }
    val start =
        when (bucketIndex) {
          0 -> 0
          series.buckets.lastIndex -> idealStart.coerceIn(0, maxStart)
          else ->
              (0..maxStart).minByOrNull { candidate ->
                val labelCenterPx =
                    uniformDialogAdvance(config.lineChar.toString().repeat(candidate)) +
                        labelAdvance / 2.0
                abs(labelCenterPx - barCenterPx)
              } ?: idealStart.coerceIn(0, maxStart)
        }.let {
          val cumulativeGapCells = placed.size * (placed.size + 1) / 2
          (it + cumulativeGapCells).coerceIn(0, maxStart)
        }
    val labelStartPx = uniformDialogAdvance(config.lineChar.toString().repeat(start))
    val labelCenterPx = labelStartPx + labelAdvance / 2.0
    label.forEachIndexed { offset, char ->
      val column = start + offset
      if (column in chars.indices) chars[column] = char
    }
    placed +=
        DialogXAxisLabel(
            bucketIndex,
            label,
            anchor,
            start,
            start + label.length / 2,
            idealStart,
            barCenterPx,
            labelStartPx,
            labelCenterPx,
        )
  }
  return DialogXAxisLabels(String(chars), placed)
}

/**
 * Categorical charts have no redundant labels: every bucket needs its own X-axis label. Unlike
 * dates, Japanese labels have a 9px advance while the graph grid uses 5px low blocks. Compose this
 * row in pixel advance order so labels stay inside their own enlarged slots instead of overwriting
 * neighbouring labels by character index.
 */
private fun dialogAllBucketXAxisLabels(
    series: LikeSeries,
    layout: DialogPlotLayout,
    config: DialogRenderConfig,
): DialogXAxisLabels {
  val cellAdvance = uniformDialogAdvance(config.lineChar)
  val plotAdvance = layout.plotWidth * cellAdvance
  val text = StringBuilder()
  val placed = mutableListOf<DialogXAxisLabel>()
  var cursorPx = 0

  series.buckets.forEachIndexed { bucketIndex, bucket ->
    val bar = layout.bars.getOrNull(bucketIndex) ?: return@forEachIndexed
    // These labels are not dates; adding the period suffix ("月") both changes their meaning and
    // consumes the next column's width.
    val label = bucket.label
    val labelAdvance = uniformDialogAdvance(label)
    val barCenterPx = bar.startColumn * cellAdvance + (bar.width * cellAdvance) / 2.0
    val desiredStartPx = (barCenterPx - labelAdvance / 2.0).coerceAtLeast(cursorPx.toDouble())
    val fillerCount =
        kotlin.math
            .round((desiredStartPx - cursorPx) / cellAdvance.toDouble())
            .toInt()
            .coerceAtLeast(0)
    text.append(dialogInvisibleAxisFill(config, fillerCount))
    cursorPx += fillerCount * cellAdvance
    val labelStartChar = text.length
    val labelStartPx = cursorPx
    text.append(label)
    cursorPx += labelAdvance
    placed +=
        DialogXAxisLabel(
            bucketIndex = bucketIndex,
            label = label,
            anchorColumn = bar.centerColumn,
            startColumn = labelStartChar,
            centerColumn = labelStartChar + label.length / 2,
            idealStartColumn = (desiredStartPx / cellAdvance).toInt(),
            barCenterPx = barCenterPx,
            labelStartPx = labelStartPx,
            labelCenterPx = labelStartPx + labelAdvance / 2.0,
        )
  }
  val trailingFillers = ((plotAdvance - cursorPx) / cellAdvance).coerceAtLeast(0)
  text.append(dialogInvisibleAxisFill(config, trailingFillers))
  return DialogXAxisLabels(text.toString(), placed)
}

/**
 * X軸ラベル行の「ラベルの無い区間」専用の埋め文字。低ブロックグリフと同じ送り幅(▁基準)だが、 実際に印字するのはNBSP(本当に空のグリフ)にする。2026-08-17:
 * ▁をhiddenColorで塗る方式は 実機でうっすら見えてしまっていた(ユーザー指摘)。
 */
private fun dialogInvisibleAxisFill(config: DialogRenderConfig, count: Int): String =
    DIALOG_NBSP.toString().repeat(count.coerceAtLeast(0))

private fun dialogYAxisLabels(
    axisMax: Int,
    graphRows: Int,
    verticalScale: Int,
    config: DialogRenderConfig,
): List<DialogYAxisLabel> {
  val labels = mutableListOf<DialogYAxisLabel>()
  (0..DIALOG_AXIS_DIVISIONS).forEach { division ->
    val lineRow = division * verticalScale
    val value = axisMax - axisMax * division / DIALOG_AXIS_DIVISIONS
    labels += DialogYAxisLabel(value, lineRow, lineRow)
  }
  return labels
}

private fun compactBucketLabel(period: Period, label: String): String =
    when (period) {
      Period.WEEK -> label.replace("週", "")
      Period.MONTH -> label.substringAfter("/", label)
      Period.YEAR -> label.takeLast(2)
    }.let { if (it.length <= 4) it else it.take(4) }
