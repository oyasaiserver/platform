package com.github.srain3.painttools.events

import com.github.srain3.painttools.tools.ToolBox
import net.kyori.adventure.text.Component
import net.wesjd.anvilgui.AnvilGUI
import org.bukkit.Material
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.ItemMeta

object AnvilEdit : Listener {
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

      AnvilGUI.Builder().apply {
        itemLeft(paperItem)
        // Purpur 26.3 applies the first rename only if the result slot already has an item.
        itemOutput(paperItem)
        onClick { slot, stateSnapshot ->
          if (slot != AnvilGUI.Slot.OUTPUT) {
            return@onClick listOf()
          }
          if (!PlayerClickEvent.rgbRegex.matches(stateSnapshot.text)) {
            if (!PlayerClickEvent.htmlColorRegex.matches(stateSnapshot.text)) {
              return@onClick listOf(
                  AnvilGUI.ResponseAction { _, player ->
                    player.sendMessage(
                        ToolBox.colorMessage(
                            "[PaintTools] &cRGB値→ &r255,255,255 &cあるいは &r#ffffff &cのフォーマットのみ受け付けます!"
                        )
                    )
                  }
              )
            }
          }
          val inv = stateSnapshot.player.inventory
          val handItem =
              listOf(inv.itemInMainHand, inv.itemInOffHand).firstOrNull { item ->
                val itemMeta = item.itemMeta
                item.type == Material.FEATHER && itemMeta != null && itemMeta.isPaintFeatherModel()
              }
          if (handItem != null) {
            val handMeta = handItem.itemMeta
            if (handMeta != null) {
              handMeta.displayName(Component.text(stateSnapshot.text))
              handItem.itemMeta = handMeta
            }
          }
          return@onClick listOf(AnvilGUI.ResponseAction.close())
        }
        plugin(ToolBox.pl)
        open(event.player)
      }
    }
  }

  private val paperItem =
      ItemStack(Material.PAPER).apply {
        val meta = itemMeta ?: return@apply
        meta.displayName(Component.text("1,1,1"))
        val cmd = meta.customModelDataComponent
        cmd.setFloats(listOf(831f))
        meta.setCustomModelDataComponent(cmd)
        itemMeta = meta
      }
}
