@file:Suppress("UnstableApiUsage")

package com.github.srain3.sociallikes.command

import io.papermc.paper.registry.data.dialog.body.DialogBody
import io.papermc.paper.registry.data.dialog.body.PlainMessageDialogBody
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor

internal fun dialogStatsSection(
    palette: DialogTextPalette,
    title: String,
    rows: List<String>,
    emptyMessage: String,
): DialogStatsSection =
    DialogStatsSection(
        title,
        dialogStatsRowsBody(palette, title, rows, emptyMessage),
        dumpSkipsFirstLine = true,
    )

internal fun dialogStatsRowsBody(
    palette: DialogTextPalette,
    title: String,
    rows: List<String>,
    emptyMessage: String,
): PlainMessageDialogBody {
  val lines = if (rows.isEmpty()) listOf(emptyMessage) else rows
  val component =
      Component.empty()
          .font(DIALOG_FONT)
          .append(Component.text("$title\n", NamedTextColor.LIGHT_PURPLE))
          .append(dialogStatsText(lines.joinToString("\n"), palette.secondary))
  return DialogBody.plainMessage(component, 560)
}

internal fun dialogStatsText(text: String, color: TextColor): Component {
  return Component.text(text, color)
}

internal data class DialogStatsContent(
    val title: String,
    val includeLifeWorld: Boolean,
    val category: DialogStatsCategory,
    val categories: Map<DialogStatsCategory, List<DialogStatsSection>>,
    val sections: List<DialogStatsSection>,
    val defaultDumpColorValues: Set<Int>,
) {
  val bodies: List<DialogBody> = sections.map { it.body }
}

internal data class DialogStatsSection(
    val title: String,
    val body: PlainMessageDialogBody,
    val dumpSkipsFirstLine: Boolean,
)

internal enum class DialogTextPalette(
    val primary: TextColor,
    val secondary: TextColor,
) {
  DEFAULT(NamedTextColor.WHITE, TextColor.color(205, 214, 229)),
}
