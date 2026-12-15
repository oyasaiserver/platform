package icu.oyasai.games.timer.listener

import icu.oyasai.games.timer.group.TimerGroupManager
import icu.oyasai.games.timer.gui.TimerGui
import icu.oyasai.games.timer.gui.TimerGuiHolder
import icu.oyasai.games.timer.gui.TimerMemberGuiHolder
import icu.oyasai.games.timer.gui.TimerSlots
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder

class TimerListener(
    private val groupManager: TimerGroupManager,
    private val timerGui: TimerGui,
) : Listener {
  @EventHandler
  fun onPlayerJoin(event: PlayerJoinEvent) {
    groupManager.onPlayerJoin(event.player)
  }

  /** GUI にアイテムをドラッグで置けないようにする（置いたアイテムは再描画で消えてしまうため） */
  @EventHandler
  fun onInventoryDrag(event: InventoryDragEvent) {
    if (isTimerGui(event.inventory.timerHolder())) {
      event.isCancelled = true
    }
  }

  @EventHandler
  fun onInventoryClick(event: InventoryClickEvent) {
    val holder = event.inventory.timerHolder()
    if (!isTimerGui(holder)) return

    event.isCancelled = true
    val player = event.whoClicked as? Player ?: return
    if (event.rawSlot !in 0 until TimerSlots.SIZE) return

    if (holder is TimerGuiHolder) {
      timerGui.handleClick(player, event.rawSlot, event.isRightClick)
    } else {
      timerGui.memberGui.handleClick(player, event.rawSlot, event.inventory)
    }
  }

  private fun isTimerGui(holder: InventoryHolder?) =
      holder is TimerGuiHolder || holder is TimerMemberGuiHolder
}

/** 持ち主を調べる。`holder` と違って、かまどなどの箱の「その時の中身の写し」を作らないので、 サーバー中のクリックで毎回呼ばれても軽い。 */
fun Inventory.timerHolder(): InventoryHolder? = getHolder(false)
