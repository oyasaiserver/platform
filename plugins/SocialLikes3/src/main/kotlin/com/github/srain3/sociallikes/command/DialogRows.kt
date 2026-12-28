@file:Suppress("UnstableApiUsage")

package com.github.srain3.sociallikes.command

import com.github.srain3.sociallikes.datas.SLDatabase
import io.papermc.paper.registry.data.dialog.body.DialogBody
import java.util.UUID
import kotlin.math.ceil
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.Style
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.SkullMeta

private const val DIALOG_RANKING_NAME_COLUMNS = 10
private const val DIALOG_BUILD_TITLE_COLUMNS = 10
private const val DIALOG_RANK_BAR_COLUMNS = 24

internal data class DialogStatsRankingRow(
    val name: String,
    val barValue: Int,
    val valueText: String,
    val hoverLabel: String,
)

/** A labeled horizontal bar for comparisons, not a ranked list. */
internal data class DialogStatsBarRow(
    val name: String,
    val barValue: Double,
    val valueText: String,
    val hoverLabel: String,
    val color: NamedTextColor,
)

internal fun dialogStatsBarSection(
    palette: DialogTextPalette,
    title: String,
    scope: String?,
    rows: List<DialogStatsBarRow>,
    emptyMessage: String,
): DialogStatsSection {
  if (rows.isEmpty()) return dialogStatsSection(palette, title, listOf(emptyMessage), emptyMessage)
  val maximum = rows.maxOf { it.barValue }.coerceAtLeast(0.0)
  val labelWidth = rows.maxOf { uniformDialogAdvance(it.name) }
  val fullWidthValues = rows.map { toDialogFullWidthKeepDot(it.valueText) }
  val maxValueWidth = fullWidthValues.maxOf { it.length }
  val paddedValues = fullWidthValues.map { it.padStart(maxValueWidth, DIALOG_FULL_SPACE) }
  var component =
      Component.empty()
          .style(Style.style().font(DIALOG_FONT).build())
          .append(Component.text("$title\n", NamedTextColor.LIGHT_PURPLE))
  if (scope != null) component = component.append(Component.text("$scope\n", palette.secondary))
  rows.forEachIndexed { index, row ->
    val paddedRow = row.copy(valueText = paddedValues[index])
    component =
        component
            .append(dialogStatsBarRowComponent(paddedRow, maximum, labelWidth))
            .append(Component.newline())
  }
  return DialogStatsSection(
      title,
      DialogBody.plainMessage(component, 560),
      dumpSkipsFirstLine = true,
  )
}

internal fun dialogStatsRankingSection(
    palette: DialogTextPalette,
    title: String,
    scope: String?,
    rows: List<DialogStatsRankingRow>,
    emptyMessage: String,
    displayNameFormatter: (String) -> DialogRankingDisplayName = ::dialogRankingDisplayName,
): DialogStatsSection {
  if (rows.isEmpty()) return dialogStatsSection(palette, title, listOf(emptyMessage), emptyMessage)
  val maximum = rows.maxOf { it.barValue }.coerceAtLeast(1)
  val fullWidthValues = rows.map { toDialogFullWidthKeepDot(it.valueText) }
  val maxValueWidth = fullWidthValues.maxOf { it.length }
  val paddedValues = fullWidthValues.map { it.padStart(maxValueWidth, DIALOG_FULL_SPACE) }
  var component =
      Component.empty()
          .style(Style.style().font(DIALOG_FONT).build())
          .append(Component.text("$title\n", NamedTextColor.LIGHT_PURPLE))
  if (scope != null) component = component.append(Component.text("$scope\n", palette.secondary))
  rows.forEachIndexed { index, row ->
    component =
        component
            .append(
                dialogRankingRowComponent(
                    index,
                    displayNameFormatter(row.name),
                    row.barValue,
                    maximum,
                    paddedValues[index],
                    row.hoverLabel,
                )
            )
            .append(Component.newline())
  }
  return DialogStatsSection(
      title,
      DialogBody.plainMessage(component, 560),
      dumpSkipsFirstLine = true,
  )
}

// 2026-08-17: 半角英数字タイトルが全角化されず「宣伝」系セクションだけ日本語と幅が揃っていなかった
// (ユーザー指摘)。dialogBuildTitleDisplayName(建築Top5側)と同じくtoDialogFullWidthを適用する。
internal fun dialogBuildTitleLabel(
    title: String,
    maxLength: Int = DIALOG_RANKING_NAME_COLUMNS,
): String = compactDialogText(toDialogFullWidth(title), maxLength)

/**
 * Keeps build titles verbatim (apart from compacting) and pads them to a full-width-based column.
 * Player-only MCID normalization (uppercase, I→1) must never be applied here: case and Japanese are
 * meaningful parts of a build title. Half-width ASCII is converted to full-width (2026-08-17, user
 * request) so alphanumeric titles visually match the weight of Japanese titles in the same column.
 */
internal fun dialogBuildTitleDisplayName(title: String): DialogRankingDisplayName {
  val fixed = compactDialogText(toDialogFullWidth(title), DIALOG_BUILD_TITLE_COLUMNS)
  val targetAdvance = DIALOG_BUILD_TITLE_COLUMNS * uniformDialogAdvance('建')
  return dialogFixedLabel(fixed, targetAdvance, fillChar = DIALOG_FULL_SPACE).copy(original = title)
}

// 2026-08-17: 省略記号`…`を付けず、そのまま切り詰めるだけに変更(ユーザー判断)。
// プレイヤー名の切り詰め(dialogRankingDisplayName)と同じ挙動に揃える。
internal fun compactDialogText(text: String, maxLength: Int): String = text.take(maxLength)

internal fun dialogRankingRowBody(
    index: Int,
    summary: SLDatabase.OwnerLikeSummary,
    playerNames: Map<String, String>,
    maxCount: Int,
    bodyWidth: Int,
): DialogBody {
  val ownerUuid = parseUuid(summary.ownerUuid)
  val owner = ownerUuid?.let { Bukkit.getOfflinePlayer(it) }
  val ownerName = playerNames[summary.ownerUuid] ?: summary.ownerUuid.take(8)
  val displayName = dialogRankingDisplayName(ownerName)
  val rankColor = if (index == 0) NamedTextColor.GOLD else NamedTextColor.GREEN
  val head = ItemStack(Material.PLAYER_HEAD)
  val meta = head.itemMeta as? SkullMeta
  if (meta != null) {
    if (owner != null) meta.owningPlayer = owner
    meta.displayName(
        Component.text(
            "${toDialogFullWidth("${index + 1}位")} ${displayName.original}",
            rankColor,
        )
    )
    meta.lore(
        listOf(
            Component.text("今週のいいね：${formatCount(summary.currentCount)}", NamedTextColor.YELLOW),
            Component.text("製作者UUID：${summary.ownerUuid}", NamedTextColor.GRAY),
        )
    )
    head.itemMeta = meta
  }

  val description = dialogRankingRowComponent(index, displayName, summary.currentCount, maxCount)
  return DialogBody.item(head)
      .description(DialogBody.plainMessage(description, bodyWidth))
      .showTooltip(true)
      .showDecorations(false)
      .width(16)
      .height(16)
      .build()
}

private fun dialogStatsBarRowComponent(
    row: DialogStatsBarRow,
    maximum: Double,
    labelWidth: Int,
): Component {
  // 2026-08-17: 名前欄のパディングは▁だと目立って見えたため全角スペースに変更(比較表と同様)。
  // 名前とバーの間の区切りも▁→全角スペースに、値の変換も小数点を半角のまま残す方に変更。
  val displayName = dialogFixedLabel(row.name, labelWidth, fillChar = '　')
  val filledCount = horizontalBarFilledCount(row.barValue, maximum, DIALOG_RANK_BAR_COLUMNS)
  val remainingCount = DIALOG_RANK_BAR_COLUMNS - filledCount
  val hover =
      Component.text()
          .append(Component.text("${row.hoverLabel}\n", row.color))
          .append(Component.text(row.valueText, NamedTextColor.YELLOW))
          .build()
  return Component.text()
      .style(Style.style().font(DIALOG_FONT).build())
      .append(
          Component.text()
              .append(Component.text(displayName.fixed, NamedTextColor.WHITE))
              .append(Component.text(displayName.padding, NamedTextColor.GRAY))
              .build()
      )
      .append(Component.text("　", NamedTextColor.GRAY))
      .append(Component.text("█".repeat(filledCount), row.color).hoverEvent(hover))
      .append(
          Component.text("█".repeat(remainingCount), NamedTextColor.DARK_GRAY).hoverEvent(hover)
      )
      .append(Component.text("　${toDialogFullWidthKeepDot(row.valueText)}", NamedTextColor.GRAY))
      .build()
}

private fun dialogRankingRowComponent(
    index: Int,
    displayName: DialogRankingDisplayName,
    count: Int,
    maxCount: Int,
    valueText: String = formatDialogCount(count, DialogLabelStyle.FULLWIDTH),
    hoverLabel: String = "今週のいいね",
): Component {
  val rank = toDialogFullWidth("${index + 1}位")
  val filledCount = horizontalRankingBarFilledCount(count, maxCount, DIALOG_RANK_BAR_COLUMNS)
  val remainingCount = DIALOG_RANK_BAR_COLUMNS - filledCount
  val rankColor = if (index == 0) NamedTextColor.GOLD else NamedTextColor.GREEN
  val hover =
      Component.text()
          .append(Component.text("${displayName.original}\n", rankColor))
          .append(Component.text("$hoverLabel：${formatCount(count)}", NamedTextColor.YELLOW))
          .build()
  val nameComponent =
      Component.text()
          .append(Component.text(displayName.fixed, NamedTextColor.WHITE))
          .append(Component.text(displayName.padding, NamedTextColor.GRAY))
  if (displayName.finePadding.isNotEmpty()) {
    nameComponent.append(Component.text(displayName.finePadding, NamedTextColor.GRAY))
  }
  return Component.text()
      .style(Style.style().font(DIALOG_FONT).build())
      .append(Component.text("$rank　", NamedTextColor.GRAY))
      .append(nameComponent.build())
      // 2026-08-17: 名前欄とバーの間に区切りが無かったためユーザー指摘で全角スペースを追加。
      .append(Component.text("　", NamedTextColor.GRAY))
      .append(Component.text("█".repeat(filledCount), rankColor).hoverEvent(hover))
      .append(
          Component.text("█".repeat(remainingCount), NamedTextColor.DARK_GRAY).hoverEvent(hover)
      )
      .append(
          Component.text(
              "　$valueText",
              NamedTextColor.GRAY,
          )
      )
      .build()
}

/**
 * The two ranking-bar segments must always add up to [width]. A zero result is intentionally an
 * all-dark bar; positive results get one visible colored cell at minimum.
 */
private fun horizontalRankingBarFilledCount(count: Int, maxCount: Int, width: Int): Int {
  if (count <= 0 || maxCount <= 0) return 0
  return ceil(count.toDouble() / maxCount.toDouble() * width.toDouble()).toInt().coerceIn(1, width)
}

private fun horizontalBarFilledCount(value: Double, maximum: Double, width: Int): Int {
  if (value <= 0.0 || maximum <= 0.0) return 0
  return ceil(value / maximum * width.toDouble()).toInt().coerceIn(1, width)
}

internal fun dialogFixedLabel(
    label: String,
    width: Int,
    fillChar: Char = '▁',
): DialogRankingDisplayName {
  val paddingWidth = (width - uniformDialogAdvance(label)).coerceAtLeast(0)
  val fillAdvance = uniformDialogAdvance(fillChar)
  return DialogRankingDisplayName(
      original = label,
      fixed = label,
      padding = fillChar.toString().repeat((paddingWidth + fillAdvance - 1) / fillAdvance),
  )
}

internal data class DialogRankingDisplayName(
    val original: String,
    val fixed: String,
    val padding: String,
    val finePadding: String = "",
)

private fun dialogRankingDisplayName(original: String): DialogRankingDisplayName {
  val plain = original.removePrefix(".").replace(" ", "")
  val normalized =
      plain.uppercase(java.util.Locale.ROOT).replace('I', '1').take(DIALOG_RANKING_NAME_COLUMNS)
  // 2026-08-17: Unihex(minecraft:uniform)では'1'と'I'はadvance=3px、その他英大文字・数字・'_'は4px。
  // 目標幅40px(4px×10文字)に対して不足するpx数を計算し、'_'(4px,灰色)と'\u07F2'(1px極小ドット,灰色)で完全等幅化。
  val nameAdvance = normalized.sumOf { if (it == '1' || it == 'I') 3 else 4 }
  val remainingPx = (DIALOG_RANKING_NAME_COLUMNS * 4 - nameAdvance).coerceAtLeast(0)
  val underCount = remainingPx / 4
  val fineCount = remainingPx % 4
  return DialogRankingDisplayName(
      original = plain,
      fixed = normalized,
      padding = "_".repeat(underCount),
      finePadding = "\u07F2".repeat(fineCount),
  )
}

internal fun parseUuid(raw: String): UUID? =
    try {
      UUID.fromString(raw)
    } catch (_: IllegalArgumentException) {
      null
    }
