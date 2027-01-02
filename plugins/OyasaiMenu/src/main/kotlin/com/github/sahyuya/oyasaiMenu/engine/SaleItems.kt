package com.github.sahyuya.oyasaiMenu.engine

import com.github.sahyuya.oyasaiMenu.OyasaiMenu
import java.util.Base64
import org.bukkit.GameMode
import org.bukkit.entity.Player
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.ItemStack

/** Snapshot before the asynchronous journal write. Verify every slot before changing any. */
internal class SaleItems(private val source: Inventory, quantities: Map<Int, Int>) {
  private class Line(val slot: Int, val original: ItemStack, count: Int) {
    init {
      require(count in 1..original.amount)
    }

    val sold = original.clone().apply { amount = count }
    val remaining =
        if (count == original.amount) null else original.clone().apply { amount -= count }
  }

  private val lines = quantities.map { (slot, count) ->
    Line(slot, requireNotNull(source.getItem(slot)).clone(), count)
  }

  fun description() = lines.joinToString(",") { "${it.slot}:${it.sold.type}x${it.sold.amount}" }

  // Retain custom metadata for reconciliation in the private pending file only.
  fun snapshot() =
      lines.joinToString(" ") {
        "${it.slot}=${Base64.getEncoder().encodeToString(it.sold.serializeAsBytes())}"
      }

  fun reserve(): Boolean {
    if (lines.isEmpty() || lines.any { source.getItem(it.slot) != it.original }) return false
    lines.forEach { source.setItem(it.slot, it.remaining?.clone()) }
    return true
  }

  fun restore(sameInventory: Boolean, fallback: (ItemStack) -> Unit) {
    lines.forEach {
      if (sameInventory && source.getItem(it.slot) == it.remaining)
          source.setItem(it.slot, it.original.clone())
      else fallback(it.sold.clone())
    }
  }
}

internal fun Player.receive(stack: ItemStack) {
  inventory.addItem(stack).values.forEach { world.dropItemNaturally(location, it) }
}

internal fun OyasaiMenu.sell(
    player: Player,
    quantities: Map<Int, Int>,
    earned: Long,
    gui: Inventory? = null,
    handSlot: Int? = null,
    refresh: () -> Unit = {},
    success: (Long) -> Unit,
) {
  val id = player.uniqueId
  val items = SaleItems(gui ?: player.inventory, quantities)
  fun sameSource() =
      player.isOnline && (gui == null || player.openInventory.topInventory.holder === gui.holder)

  trades.sale(
      id,
      items.description(),
      earned,
      snapshot = items::snapshot,
      reserve = {
        sameSource() &&
            player.gameMode != GameMode.CREATIVE &&
            (handSlot == null || player.inventory.heldItemSlot == handSlot) &&
            items.reserve()
      },
      restore = {
        val current = server.getPlayer(id)
        if (current == null || !current.isOnline) false
        else {
          items.restore(current === player && sameSource(), current::receive)
          true
        }
      },
      success = { if (player.isOnline) success(it) },
      refresh = refresh,
  )
}
