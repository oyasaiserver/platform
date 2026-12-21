package com.github.srain3.painttools.events

import com.github.srain3.painttools.tools.ToolBox
import io.papermc.paper.dialog.Dialog
import io.papermc.paper.registry.data.dialog.ActionButton
import io.papermc.paper.registry.data.dialog.DialogBase
import io.papermc.paper.registry.data.dialog.action.DialogAction
import io.papermc.paper.registry.data.dialog.input.DialogInput
import io.papermc.paper.registry.data.dialog.type.DialogType
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickCallback
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.meta.ItemMeta

object AnvilEdit : Listener {
  private const val COLOR_INPUT = "color"

  private fun ItemMeta.isPaintFeatherModel(): Boolean =
      hasCustomModelDataComponent() && customModelDataComponent.floats.firstOrNull() == 831f

  @EventHandler
  fun leftClick(event: PlayerInteractEvent) {
    if (event.action == Action.LEFT_CLICK_AIR || event.action == Action.LEFT_CLICK_BLOCK) {
      if (!event.hasItem()) return
      if (event.item?.type != Material.FEATHER) return
      val meta = event.item?.itemMeta ?: return
      if (!meta.isPaintFeatherModel()) return
      event.isCancelled = true
      event.player.showDialog(colorDialog("1,1,1"))
    }
  }

  private fun colorDialog(initial: String): Dialog = Dialog.create { builder ->
    builder
        .empty()
        .base(
            DialogBase.builder(Component.text("PaintTools"))
                .inputs(
                    listOf(
                        DialogInput.text(COLOR_INPUT, Component.text("RGB / #RRGGBB"))
                            .initial(initial)
                            .maxLength(32)
                            .build()
                    )
                )
                .build()
        )
        .type(
            DialogType.confirmation(
                ActionButton.create(
                    Component.text("決定"),
                    null,
                    100,
                    DialogAction.customClick(
                        { response, audience ->
                          val player = audience as? Player ?: return@customClick
                          apply(player, response.getText(COLOR_INPUT) ?: "")
                        },
                        ClickCallback.Options.builder().uses(1).build(),
                    ),
                ),
                ActionButton.create(Component.text("キャンセル"), null, 100, null),
            )
        )
  }

  private fun apply(player: Player, text: String) {
    if (
        !PlayerClickEvent.rgbRegex.matches(text) && !PlayerClickEvent.htmlColorRegex.matches(text)
    ) {
      player.sendMessage(
          ToolBox.colorMessage(
              "[PaintTools] &cRGB値→ &r255,255,255 &cあるいは &r#ffffff &cのフォーマットのみ受け付けます!"
          )
      )
      player.showDialog(colorDialog(text))
      return
    }
    val inv = player.inventory
    val handItem =
        listOf(inv.itemInMainHand, inv.itemInOffHand).firstOrNull { item ->
          val itemMeta = item.itemMeta
          item.type == Material.FEATHER && itemMeta != null && itemMeta.isPaintFeatherModel()
        } ?: return
    val handMeta = handItem.itemMeta ?: return
    handMeta.displayName(Component.text(text))
    handItem.itemMeta = handMeta
  }
}
