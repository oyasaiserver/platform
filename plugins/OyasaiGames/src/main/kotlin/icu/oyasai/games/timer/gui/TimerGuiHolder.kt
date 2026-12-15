package icu.oyasai.games.timer.gui

import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder

class TimerGuiHolder : InventoryHolder {
  private lateinit var inventory: Inventory

  fun setInventory(inv: Inventory) {
    this.inventory = inv
  }

  override fun getInventory(): Inventory {
    return inventory
  }
}
