package com.github.srain3.painttools.events

import com.github.srain3.painttools.tools.ToolBox
import java.util.UUID
import net.kyori.adventure.text.Component
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.inventory.ClickType
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryCloseEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.event.inventory.PrepareAnvilEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.InventoryView
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.MenuType
import org.bukkit.inventory.meta.ItemMeta
import org.bukkit.inventory.view.AnvilView
import org.bukkit.plugin.Plugin

class AnvilEdit(
    private val plugin: Plugin,
    private val openAnvil: ((AnvilEdit, Player) -> Unit)? = null,
) : Listener {
  private companion object {
    const val BRUSH_MODEL = 831
    const val INPUT_SLOT = 0
    const val OUTPUT_SLOT = 2
    const val INITIAL_TEXT = "1,1,1"
  }

  private val sessions = mutableMapOf<UUID, Session>()

  @EventHandler
  fun leftClick(event: PlayerInteractEvent) {
    if (event.action != Action.LEFT_CLICK_AIR && event.action != Action.LEFT_CLICK_BLOCK) return
    val player = event.player
    if (brushMeta(event.item) == null) return
    event.isCancelled = true
    if (sessions.containsKey(player.uniqueId)) return

    if (openAnvil != null) {
      openAnvil.invoke(this, player)
      return
    }

    val view =
        MenuType.ANVIL.builder()
            .title(Component.text("Repair & Name"))
            .checkReachable(false)
            .build(player)
    val paper =
        ItemStack(Material.PAPER).apply {
          editMeta {
            it.displayName(Component.text(INITIAL_TEXT))
            it.setCustomModelData(BRUSH_MODEL)
          }
        }
    open(player, view, paper)
  }

  internal fun open(player: Player, view: AnvilView, paper: ItemStack) {
    val session = Session(view, paper)
    sessions[player.uniqueId] = session
    view.topInventory.setItem(INPUT_SLOT, paper.clone())
    view.repairCost = 0
    // Purpur 26.3 needs a populated result slot when the client sends its first rename.
    view.topInventory.setItem(OUTPUT_SLOT, paper.clone())
    view.open()
    if (player.openInventory !== view) discard(session)
  }

  @EventHandler
  fun onPrepare(event: PrepareAnvilEvent) {
    val view = event.view
    val session = session(view) ?: return
    view.repairCost = 0
    event.result =
        session.paper.clone().apply {
          editMeta { it.displayName(Component.text(view.renameText ?: INITIAL_TEXT)) }
        }
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  fun onClick(event: InventoryClickEvent) {
    val session = session(event.view) ?: return
    event.isCancelled = true
    if (event.rawSlot != OUTPUT_SLOT || session.submitted) return
    if (event.click != ClickType.LEFT && event.click != ClickType.RIGHT) return

    val player = event.whoClicked as Player
    val text = session.view.renameText ?: INITIAL_TEXT
    if (
        !PlayerClickEvent.rgbRegex.matches(text) && !PlayerClickEvent.htmlColorRegex.matches(text)
    ) {
      player.sendMessage(
          ToolBox.colorMessage(
              "[PaintTools] &cRGB値→ &r255,255,255 &cあるいは &r#ffffff &cのフォーマットのみ受け付けます!"
          )
      )
      return
    }

    val inventory = player.inventory
    for (brush in listOf(inventory.itemInMainHand, inventory.itemInOffHand)) {
      val meta = brushMeta(brush) ?: continue
      meta.displayName(Component.text(text))
      brush.itemMeta = meta
      break
    }

    session.submitted = true
    // Closing the view during InventoryClickEvent interferes with the server's click handling.
    plugin.server.scheduler.runTask(
        plugin,
        Runnable {
          if (player.openInventory === session.view) player.closeInventory()
        },
    )
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  fun onDrag(event: InventoryDragEvent) {
    if (session(event.view) != null) event.isCancelled = true
  }

  @EventHandler
  fun onClose(event: InventoryCloseEvent) {
    session(event.view)?.let(::discard)
  }

  fun closeAll() {
    for (session in sessions.values.toList()) {
      discard(session)
      val player = session.view.player
      if (player.openInventory === session.view) player.closeInventory()
    }
  }

  private fun discard(session: Session) {
    sessions.remove(session.view.player.uniqueId, session)
    // Clear before vanilla returns the anvil inputs to the player.
    session.view.topInventory.clear()
  }

  private fun session(view: InventoryView): Session? =
      sessions[view.player.uniqueId]?.takeIf { it.view === view }

  private fun brushMeta(item: ItemStack?): ItemMeta? {
    if (item?.type != Material.FEATHER) return null
    return item.itemMeta?.takeIf { it.hasCustomModelData() && it.customModelData == BRUSH_MODEL }
  }

  private class Session(val view: AnvilView, val paper: ItemStack, var submitted: Boolean = false)
}
