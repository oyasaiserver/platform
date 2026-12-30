package io.oyasai.directstate.whisk.input

import io.oyasai.directstate.settings.PlayerSettings
import io.oyasai.directstate.whisk.WhiskSelectionBounds
import io.oyasai.directstate.whisk.WhiskToolType
import io.oyasai.directstate.whisk.preview.BlockSnapshot
import io.oyasai.directstate.whisk.selection.BlockOffset
import io.oyasai.directstate.whisk.selection.WhiskSelection
import io.oyasai.directstate.whisk.tool.ScaleAnchor
import io.oyasai.directstate.whisk.tool.ScaleBounds
import io.oyasai.directstate.whisk.tool.ScaleFactors
import java.util.Locale
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.format.NamedTextColor

// アクションバーに出すステータス表示を作る
internal object WhiskActionBar {
  private val SEPARATOR = Component.text(" │ ", NamedTextColor.DARK_GRAY)

  fun format(
      settings: PlayerSettings,
      selection: WhiskSelection,
      isPreviewing: Boolean,
      isPasteMode: Boolean,
      snapshot: BlockSnapshot?,
      moveOffset: BlockOffset,
      stackCount: BlockOffset,
      isDecimatedPreview: Boolean,
      magicRadius: Int,
      unboundFaweSelection: WhiskSelectionBounds? = null,
      smearOffset: BlockOffset = BlockOffset.ZERO,
      scaleFactors: ScaleFactors = ScaleFactors.ONE,
      scaleBounds: ScaleBounds? = null,
      scaleAxisMode: Boolean = false,
      scaleAnchor: ScaleAnchor = ScaleAnchor.BOTTOM_CENTER,
      extrudeRadius: Int = 16,
  ): Component {
    val tool = settings.whiskToolType
    val builder = Component.text()

    // モード名（色分け）
    val modeLabel = if (isPasteMode) "貼り付け" else tool.displayName
    val modeColor = modeColor(tool, isPasteMode)
    builder.append(Component.text("[$modeLabel]", modeColor))

    // 選択サイズ・状態
    builder.append(SEPARATOR)
    if (!isPasteMode && tool == WhiskToolType.EXTRUDE) {
      builder.append(Component.text("左:削る / 右:押し出す (半径$extrudeRadius)", NamedTextColor.GRAY))
    } else if (isPasteMode && snapshot != null) {
      appendDimensions(builder, snapshot.sizeX, snapshot.sizeY, snapshot.sizeZ)
    } else if (selection.isComplete) {
      val mask = selection.magicMask
      if (mask != null) {
        builder.append(Component.text("マジック(半径$magicRadius) ", NamedTextColor.LIGHT_PURPLE))
        builder.append(Component.text("${mask.size}個", NamedTextColor.WHITE))
      } else {
        appendDimensions(builder, selection.sizeX, selection.sizeY, selection.sizeZ)
        selection.nonCuboidRegionName?.let {
          builder.append(Component.text(" [$it]", NamedTextColor.GRAY))
        }
      }
    } else if (selection.pos1 != null) {
      builder.append(Component.text("Pos1設定済", NamedTextColor.GRAY))
    } else if (selection.pos2 != null) {
      builder.append(Component.text("Pos2設定済", NamedTextColor.GRAY))
    } else if (unboundFaweSelection != null) {
      val sx =
          kotlin.math.abs(unboundFaweSelection.pos2.blockX - unboundFaweSelection.pos1.blockX) + 1
      val sy =
          kotlin.math.abs(unboundFaweSelection.pos2.blockY - unboundFaweSelection.pos1.blockY) + 1
      val sz =
          kotlin.math.abs(unboundFaweSelection.pos2.blockZ - unboundFaweSelection.pos1.blockZ) + 1
      builder.append(Component.text("WE ", NamedTextColor.DARK_GRAY))
      builder.append(Component.text("${sx}×${sy}×${sz}", NamedTextColor.GRAY))
      unboundFaweSelection.nonCuboidRegionName?.let {
        builder.append(Component.text(" [$it]", NamedTextColor.DARK_GRAY))
      }
    } else {
      builder.append(Component.text("未選択", NamedTextColor.GRAY))
    }

    // プレビュー中の移動量・スタック・スメア・スケール・表示方式
    if (isPreviewing) {
      builder.append(SEPARATOR)
      when {
        !isPasteMode && tool == WhiskToolType.STACK -> {
          builder.append(Component.text("スタック ", NamedTextColor.YELLOW))
          appendAxisOffset(builder, stackCount, zeroLabel = "0回")
        }
        !isPasteMode && tool == WhiskToolType.SMEAR -> {
          builder.append(Component.text("スメア ", NamedTextColor.GOLD))
          appendAxisOffset(builder, smearOffset, zeroLabel = "±0")
        }
        !isPasteMode && tool == WhiskToolType.SCALE -> {
          if (scaleBounds != null) {
            builder.append(Component.text("→ ", NamedTextColor.GRAY))
            appendDimensions(builder, scaleBounds.sizeX, scaleBounds.sizeY, scaleBounds.sizeZ)
            builder.append(Component.text(" ", NamedTextColor.WHITE))
          }
          val factorText =
              if (scaleFactors.isUniform) {
                String.format(Locale.ROOT, "×%.2f", scaleFactors.x)
              } else {
                String.format(
                    Locale.ROOT,
                    "X%.2f Y%.2f Z%.2f",
                    scaleFactors.x,
                    scaleFactors.y,
                    scaleFactors.z,
                )
              }
          val modeText = if (scaleAxisMode) "軸別" else "均等"
          builder.append(Component.text(factorText, NamedTextColor.LIGHT_PURPLE))
          builder.append(
              Component.text(" ($modeText/${scaleAnchor.displayName})", NamedTextColor.GRAY)
          )
        }
        else -> appendAxisOffset(builder, moveOffset, zeroLabel = "±0")
      }

      builder.append(SEPARATOR)
      if (isDecimatedPreview) {
        builder.append(Component.text("外殻", NamedTextColor.GOLD))
      } else {
        builder.append(Component.text(settings.whiskPreviewMode.displayName, NamedTextColor.GRAY))
      }

      if (
          settings.whiskCopyEntities &&
              snapshot != null &&
              snapshot.entityCount > 0 &&
              (isPasteMode ||
                  tool in setOf(WhiskToolType.MOVE, WhiskToolType.CLONE, WhiskToolType.STACK))
      ) {
        builder.append(Component.text(" +${snapshot.entityCount}体", NamedTextColor.GREEN))
      }
    }

    // 有効なフラグ（例: -ae）
    val enabledFlags = WhiskFlags.SUPPORTED.filter { WhiskFlags.value(settings, it) }
    if (enabledFlags.isNotEmpty()) {
      builder.append(SEPARATOR)
      builder.append(
          Component.text(
              "-${enabledFlags.joinToString("")}",
              NamedTextColor.DARK_AQUA,
          ),
      )
    }

    return builder.build()
  }

  fun modeColor(tool: WhiskToolType, isPasteMode: Boolean = false): NamedTextColor =
      when {
        isPasteMode -> NamedTextColor.LIGHT_PURPLE
        tool == WhiskToolType.MOVE -> NamedTextColor.AQUA
        tool == WhiskToolType.CLONE -> NamedTextColor.GREEN
        tool == WhiskToolType.STACK -> NamedTextColor.YELLOW
        tool == WhiskToolType.SMEAR -> NamedTextColor.GOLD
        tool == WhiskToolType.EXTRUDE -> NamedTextColor.BLUE
        tool == WhiskToolType.SCALE -> NamedTextColor.LIGHT_PURPLE
        else -> NamedTextColor.WHITE
      }

  private fun appendDimensions(builder: TextComponent.Builder, x: Int, y: Int, z: Int) {
    builder.append(Component.text("${x}×${y}×${z}", NamedTextColor.WHITE))
  }

  private fun appendAxisOffset(
      builder: TextComponent.Builder,
      offset: BlockOffset,
      zeroLabel: String,
  ) {
    val parts = ArrayList<Pair<String, Int>>(3)
    if (offset.x != 0) parts.add("X" to offset.x)
    if (offset.y != 0) parts.add("Y" to offset.y)
    if (offset.z != 0) parts.add("Z" to offset.z)

    if (parts.isEmpty()) {
      builder.append(Component.text(zeroLabel, NamedTextColor.GRAY))
      return
    }

    parts.forEachIndexed { index, (axis, value) ->
      if (index > 0) builder.append(Component.text(" "))
      builder.append(Component.text(axis, NamedTextColor.GRAY))
      builder.append(Component.text(signed(value), NamedTextColor.WHITE))
    }
  }

  private fun signed(value: Int): String = if (value >= 0) "+$value" else value.toString()
}
