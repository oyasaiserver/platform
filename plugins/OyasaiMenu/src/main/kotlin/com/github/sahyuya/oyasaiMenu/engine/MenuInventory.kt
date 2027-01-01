package com.github.sahyuya.oyasaiMenu.engine

import org.bukkit.entity.Player
import org.bukkit.event.inventory.InventoryAction
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder

/** Bukkit supplies the inventory after the menu-specific holder is constructed. */
internal abstract class MenuInventoryHolder : InventoryHolder {
  private lateinit var holderInventory: Inventory

  fun attach(inventory: Inventory) {
    holderInventory = inventory
  }

  override fun getInventory(): Inventory = holderInventory
}

// Display-only menus leave ordinary player inventory clicks alone. Selling has its own slot rules.
internal fun InventoryClickEvent.routeMenuClick(player: Player): Boolean {
  if (clickedInventory == player.inventory) {
    if (isShiftClick || action == InventoryAction.COLLECT_TO_CURSOR) isCancelled = true
    return false
  }
  isCancelled = true
  return true
}

internal inline fun <reified H : MenuInventoryHolder> InventoryDragEvent.blockMenuDrag() {
  val top = view.topInventory
  if (top.holder !is H) return
  if (rawSlots.any { it < top.size }) isCancelled = true
}
