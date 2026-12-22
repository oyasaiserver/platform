package icu.oyasai.utilities.adminbp

import icu.oyasai.utilities.OyasaiUtilities
import icu.oyasai.utilities.OyasaiUtilities.color
import java.util.UUID
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import org.bukkit.Bukkit
import org.bukkit.Sound
import org.bukkit.SoundCategory
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.inventory.*
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder
import org.bukkit.inventory.InventoryView
import org.bukkit.inventory.ItemStack

object AdminBPGui : Listener {
  private class Session(
      val pages: MutableMap<Int, MutableList<ItemStack?>>,
      var page: Int,
  ) : InventoryHolder {
    lateinit var view: InventoryView
    private val storage =
        Bukkit.createInventory(
            this,
            54,
            LegacyComponentSerializer.legacySection().deserialize(title(page)),
        )

    override fun getInventory(): Inventory = storage

    fun capture() {
      pages[page] = storage.contents.toMutableList()
    }

    fun display(target: Int) {
      storage.contents = pages.getValue(target).toTypedArray()
      page = target
    }
  }

  private val sessions = mutableMapOf<UUID, Session>()

  fun disableFix() {
    sessions.toMap().forEach { (uuid, session) ->
      onQuit(uuid)
      session.view.close()
    }
  }

  fun onQuit(uuid: UUID) {
    val session = sessions.remove(uuid) ?: return
    session.capture()
    AdminBP.save(uuid, session.pages)
  }

  fun openInventoryGUI(player: Player, page: Int = 1) {
    val uuid = player.uniqueId
    sessions[uuid]?.let { session ->
      if (page != session.page) changePage(session, page)
      return
    }
    val pages = AdminBP.getItemList(uuid) ?: return
    val session = Session(pages, page)
    session.display(page)
    session.view = player.openInventory(session.getInventory()) ?: return
    sessions[uuid] = session
  }

  @EventHandler(ignoreCancelled = true)
  fun clickInventory(event: InventoryClickEvent) {
    val player = event.whoClicked as? Player ?: return
    val session = sessions[player.uniqueId] ?: return
    if (event.inventory.holder !== session) return
    if (event.slotType != InventoryType.SlotType.OUTSIDE && event.rawSlot != InventoryView.OUTSIDE)
        return
    val from = session.page
    val target = pageTarget(from, event.click) ?: return
    event.isCancelled = true
    if (target == from) {
      player.playSound(player, Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.MASTER, 1F, 1F)
      return
    }
    Bukkit.getScheduler()
        .runTask(
            OyasaiUtilities.plugin,
            Runnable {
              if (
                  sessions[player.uniqueId] !== session ||
                      session.page != from ||
                      player.openInventory.topInventory.holder !== session ||
                      !player.isOp
              )
                  return@Runnable
              changePage(session, target)
              player.playSound(player, Sound.UI_BUTTON_CLICK, SoundCategory.MASTER, 1F, 1F)
            },
        )
  }

  internal fun pageTarget(page: Int, click: ClickType): Int? =
      when (click) {
        ClickType.RIGHT,
        ClickType.SHIFT_RIGHT,
        ClickType.WINDOW_BORDER_RIGHT -> (page + 1).coerceAtMost(AdminBP.MAX_PAGE)
        ClickType.LEFT,
        ClickType.SHIFT_LEFT,
        ClickType.WINDOW_BORDER_LEFT -> (page - 1).coerceAtLeast(1)
        else -> null
      }

  @EventHandler
  fun closeInventory(event: InventoryCloseEvent) {
    val uuid = event.player.uniqueId
    val session = sessions[uuid] ?: return
    if (event.inventory.holder === session) onQuit(uuid)
  }

  private fun title(page: Int) = "&6Admin Backpack #$page".color()

  // Paper 26.3ではInventoryView.setTitleのComponent代替APIが未提供のため局所抑制
  @Suppress("DEPRECATION")
  private fun changePage(session: Session, target: Int) {
    session.capture()
    session.display(target)
    session.view.title = title(target)
  }
}
