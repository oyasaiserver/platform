package com.github.srain3.painttools.events

import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import net.kyori.adventure.text.Component
import org.bukkit.Material
import org.bukkit.Server
import org.bukkit.entity.Player
import org.bukkit.event.block.Action
import org.bukkit.event.inventory.ClickType
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryCloseEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.event.inventory.PrepareAnvilEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.AnvilInventory
import org.bukkit.inventory.InventoryView
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.PlayerInventory
import org.bukkit.inventory.meta.ItemMeta
import org.bukkit.inventory.view.AnvilView
import org.bukkit.plugin.Plugin
import org.bukkit.scheduler.BukkitScheduler
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.eq
import org.mockito.Mockito.inOrder
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`

class AnvilEditTest {
  @Test
  fun `leftClick ignores non-brush main hand even when off-hand holds a brush`() {
    var opened = 0
    val fixture = Fixture { _, _ -> opened++ }
    val dye = mock(ItemStack::class.java)
    `when`(dye.type).thenReturn(Material.RED_DYE)
    val (offBrush, _) = fixture.brush()
    `when`(fixture.hands.itemInMainHand).thenReturn(dye)
    `when`(fixture.hands.itemInOffHand).thenReturn(offBrush)

    val interact = mock(PlayerInteractEvent::class.java)
    `when`(interact.action).thenReturn(Action.LEFT_CLICK_BLOCK)
    `when`(interact.player).thenReturn(fixture.player)
    `when`(interact.item).thenReturn(dye)

    fixture.editor.leftClick(interact)

    verify(interact, never()).isCancelled = true
    assertEquals(0, opened)
  }

  @Test
  fun `leftClick opens anvil for main-hand brush and ignores repeat click while open`() {
    var opened = 0
    val fixture = Fixture { editor, player ->
      opened++
      editor.open(
          player,
          mock(AnvilView::class.java).also {
            `when`(it.player).thenReturn(player)
            `when`(it.topInventory).thenReturn(mock(AnvilInventory::class.java))
            `when`(player.openInventory).thenReturn(it)
          },
          mock(ItemStack::class.java).also {
            `when`(it.clone()).thenReturn(mock(ItemStack::class.java))
          },
      )
    }
    val (mainBrush, _) = fixture.brush()
    val first = mock(PlayerInteractEvent::class.java)
    `when`(first.action).thenReturn(Action.LEFT_CLICK_AIR)
    `when`(first.player).thenReturn(fixture.player)
    `when`(first.item).thenReturn(mainBrush)

    val second = mock(PlayerInteractEvent::class.java)
    `when`(second.action).thenReturn(Action.LEFT_CLICK_AIR)
    `when`(second.player).thenReturn(fixture.player)
    `when`(second.item).thenReturn(mainBrush)

    fixture.editor.leftClick(first)
    fixture.editor.leftClick(second)

    verify(first).isCancelled = true
    verify(second).isCancelled = true
    assertEquals(1, opened)
  }

  @Test
  fun `seeds the output before opening and accepts the first rename`() {
    val fixture = Fixture()
    val (brush, meta) = fixture.brush()
    `when`(fixture.hands.itemInMainHand).thenReturn(brush)

    fixture.open()

    inOrder(fixture.inventory, fixture.view).apply {
      verify(fixture.inventory).setItem(0, fixture.inputPaper)
      verify(fixture.inventory).setItem(2, fixture.outputPaper)
      verify(fixture.view).open()
    }
    val click = fixture.click(text = "255,0,127")
    verify(click).isCancelled = true
    verify(meta).displayName(Component.text("255,0,127"))
    verify(brush).itemMeta = meta
    fixture.finishClick()
    verify(fixture.player).closeInventory()
  }

  @Test
  fun `invalid input does not update brush and allows retry`() {
    val fixture = Fixture()
    val (brush, meta) = fixture.brush()
    `when`(fixture.hands.itemInOffHand).thenReturn(brush)
    fixture.open()

    val invalid = fixture.click(text = "256,0,0")
    verify(invalid).isCancelled = true
    verify(meta, never()).displayName(Component.text("256,0,0"))
    verify(brush, never()).itemMeta = meta
    verifyNoInteractions(fixture.scheduler)

    `when`(fixture.view.renameText).thenReturn("#a1b2c3")
    val prepare = mock(PrepareAnvilEvent::class.java)
    `when`(prepare.view).thenReturn(fixture.view)
    fixture.editor.onPrepare(prepare)
    verify(prepare).result = fixture.previewPaper

    fixture.click(text = "#a1b2c3")
    verify(meta).displayName(Component.text("#a1b2c3"))
    verify(brush).itemMeta = meta
  }

  @Test
  fun `prevents double submission on repeated output clicks`() {
    val fixture = Fixture()
    val (brush, meta) = fixture.brush()
    `when`(fixture.hands.itemInMainHand).thenReturn(brush)
    fixture.open()

    fixture.click(text = "10,20,30")
    fixture.click(text = "40,50,60")

    verify(meta, times(1)).displayName(Component.text("10,20,30"))
    verify(meta, never()).displayName(Component.text("40,50,60"))
    verify(brush, times(1)).itemMeta = meta
    verify(fixture.scheduler, times(1))
        .runTask(eq(fixture.plugin), org.mockito.ArgumentMatchers.any(Runnable::class.java))
  }

  @Test
  fun `discards session and clears slots when opening fails`() {
    val fixture = Fixture()
    `when`(fixture.player.openInventory).thenReturn(mock(InventoryView::class.java))

    fixture.open()

    verify(fixture.inventory).clear()
    val click = fixture.click(text = "255,0,0")
    verify(click, never()).isCancelled = true
  }

  @Test
  fun `closeAll discards active sessions and closes open view`() {
    val fixture = Fixture()
    fixture.open()

    fixture.editor.closeAll()

    verify(fixture.inventory).clear()
    verify(fixture.player).closeInventory()
    val click = fixture.click(text = "255,0,0")
    verify(click, never()).isCancelled = true
  }

  @Test
  fun `prefers the main hand when both hands hold a brush`() {
    val fixture = Fixture()
    val (mainBrush, mainMeta) = fixture.brush()
    val (offBrush, offMeta) = fixture.brush()
    `when`(fixture.hands.itemInMainHand).thenReturn(mainBrush)
    `when`(fixture.hands.itemInOffHand).thenReturn(offBrush)
    fixture.open()

    fixture.click(text = "abcdef")

    verify(mainMeta).displayName(Component.text("abcdef"))
    verifyNoInteractions(offMeta)
  }

  @Test
  fun `blocks item transfers and clears the temporary slots on close`() {
    val fixture = Fixture()
    fixture.open()
    val transfer = fixture.click(text = "255,0,0", slot = 5, type = ClickType.SHIFT_LEFT)
    val swap = fixture.click(text = "255,0,0", type = ClickType.NUMBER_KEY)
    val drag = mock(InventoryDragEvent::class.java)
    `when`(drag.view).thenReturn(fixture.view)
    fixture.editor.onDrag(drag)

    verify(transfer).isCancelled = true
    verify(swap).isCancelled = true
    verify(drag).isCancelled = true
    verifyNoInteractions(fixture.scheduler)

    val close = mock(InventoryCloseEvent::class.java)
    `when`(close.view).thenReturn(fixture.view)
    fixture.editor.onClose(close)
    verify(fixture.inventory).clear()

    val afterClose = fixture.click(text = "255,0,0")
    verify(afterClose, never()).isCancelled = true
    verifyNoInteractions(fixture.scheduler)
  }

  private class Fixture(openAnvil: ((AnvilEdit, Player) -> Unit)? = null) {
    val plugin = mock(Plugin::class.java)
    val scheduler = mock(BukkitScheduler::class.java)
    val player = mock(Player::class.java)
    val view = mock(AnvilView::class.java)
    val inventory = mock(AnvilInventory::class.java)
    val hands = mock(PlayerInventory::class.java)
    val inputPaper = mock(ItemStack::class.java)
    val outputPaper = mock(ItemStack::class.java)
    val previewPaper = mock(ItemStack::class.java)
    val editor = AnvilEdit(plugin, openAnvil)
    private val paper = mock(ItemStack::class.java)

    init {
      val server = mock(Server::class.java)
      val emptyHand = mock(ItemStack::class.java)
      `when`(emptyHand.type).thenReturn(Material.AIR)
      `when`(hands.itemInMainHand).thenReturn(emptyHand)
      `when`(hands.itemInOffHand).thenReturn(emptyHand)
      `when`(plugin.server).thenReturn(server)
      `when`(server.scheduler).thenReturn(scheduler)
      `when`(player.uniqueId).thenReturn(UUID.randomUUID())
      `when`(player.openInventory).thenReturn(view)
      `when`(player.inventory).thenReturn(hands)
      `when`(view.player).thenReturn(player)
      `when`(view.topInventory).thenReturn(inventory)
      `when`(paper.clone()).thenReturn(inputPaper, outputPaper, previewPaper)
    }

    fun open() = editor.open(player, view, paper)

    fun click(text: String, slot: Int = 2, type: ClickType = ClickType.LEFT): InventoryClickEvent {
      val click = mock(InventoryClickEvent::class.java)
      `when`(click.view).thenReturn(view)
      `when`(click.whoClicked).thenReturn(player)
      `when`(click.rawSlot).thenReturn(slot)
      `when`(click.click).thenReturn(type)
      `when`(view.renameText).thenReturn(text)
      editor.onClick(click)
      return click
    }

    fun finishClick() {
      val task = ArgumentCaptor.forClass(Runnable::class.java)
      verify(scheduler).runTask(eq(plugin), task.capture())
      task.value.run()
    }

    fun brush(): Pair<ItemStack, ItemMeta> {
      val item = mock(ItemStack::class.java)
      val meta = mock(ItemMeta::class.java)
      `when`(item.type).thenReturn(Material.FEATHER)
      `when`(item.itemMeta).thenReturn(meta)
      `when`(meta.hasCustomModelData()).thenReturn(true)
      `when`(meta.customModelData).thenReturn(831)
      return item to meta
    }
  }
}
