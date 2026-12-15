package icu.oyasai.games.timer.gui

import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder

/** メンバー追加画面の識別用 InventoryHolder。page は今開いているページ（0始まり）。 */
class TimerMemberGuiHolder(var page: Int = 0) : InventoryHolder {
  private lateinit var inventory: Inventory

  fun setInventory(inv: Inventory) {
    this.inventory = inv
  }

  override fun getInventory(): Inventory {
    return inventory
  }
}
