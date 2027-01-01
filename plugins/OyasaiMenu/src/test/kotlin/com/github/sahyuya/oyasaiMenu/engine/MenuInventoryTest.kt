package com.github.sahyuya.oyasaiMenu.engine

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.bukkit.entity.Player
import org.bukkit.event.inventory.InventoryAction
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryView
import org.bukkit.inventory.PlayerInventory
import org.mockito.Mockito

class MenuInventoryTest {
  private val player = Mockito.mock(Player::class.java)
  private val bottom = Mockito.mock(PlayerInventory::class.java)
  private val top = Mockito.mock(Inventory::class.java)

  init {
    Mockito.`when`(player.inventory).thenReturn(bottom)
  }

  private fun click(
      inventory: Inventory?,
      shift: Boolean = false,
      action: InventoryAction = InventoryAction.PICKUP_ALL,
  ): InventoryClickEvent {
    val event = Mockito.mock(InventoryClickEvent::class.java)
    Mockito.`when`(event.clickedInventory).thenReturn(inventory)
    Mockito.`when`(event.isShiftClick).thenReturn(shift)
    Mockito.`when`(event.action).thenReturn(action)
    return event
  }

  @Test
  fun ordinaryPlayerClicksStayInThePlayerInventory() {
    val event = click(bottom)
    assertFalse(event.routeMenuClick(player))
    Mockito.verify(event, Mockito.never()).isCancelled = Mockito.anyBoolean()
  }

  @Test
  fun shiftAndCollectCannotMoveItemsAcrossTheMenuBoundary() {
    for (event in
        listOf(
            click(bottom, shift = true),
            click(bottom, action = InventoryAction.COLLECT_TO_CURSOR),
        )) {
      assertFalse(event.routeMenuClick(player))
      Mockito.verify(event).isCancelled = true
    }
  }

  @Test
  fun topAndOutsideClicksContinueToTheMenuSlotCheck() {
    for (event in
        listOf(click(top), click(top, action = InventoryAction.HOTBAR_SWAP), click(null))) {
      assertTrue(event.routeMenuClick(player))
      Mockito.verify(event).isCancelled = true
    }
  }

  private class TestHolder : MenuInventoryHolder()

  @Test
  fun dragChecksTheHolderAndTheFirstPlayerSlot() {
    val view = Mockito.mock(InventoryView::class.java)
    Mockito.`when`(view.topInventory).thenReturn(top)
    Mockito.`when`(top.size).thenReturn(27)
    fun drag(vararg slots: Int): InventoryDragEvent {
      val event = Mockito.mock(InventoryDragEvent::class.java)
      Mockito.`when`(event.view).thenReturn(view)
      Mockito.`when`(event.rawSlots).thenReturn(slots.toSet())
      event.blockMenuDrag<TestHolder>()
      return event
    }

    val otherInventory = drag(0)
    Mockito.verify(otherInventory, Mockito.never()).isCancelled = Mockito.anyBoolean()
    Mockito.`when`(top.holder).thenReturn(TestHolder())
    val bottomOnly = drag(27, 28)
    Mockito.verify(bottomOnly, Mockito.never()).isCancelled = Mockito.anyBoolean()
    Mockito.verify(drag(26, 27)).isCancelled = true
  }
}
