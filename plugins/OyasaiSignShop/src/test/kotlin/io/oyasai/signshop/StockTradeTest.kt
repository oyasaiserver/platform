package io.oyasai.signshop

import io.oyasai.economy.api.EconomyOperation
import io.oyasai.economy.api.EconomyResult
import io.oyasai.economy.api.OyasaiEconomyApi
import java.util.UUID
import java.util.concurrent.CompletableFuture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import org.bukkit.Material
import org.bukkit.Server
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.Plugin
import org.bukkit.scheduler.BukkitScheduler
import org.bukkit.scheduler.BukkitTask
import org.mockito.Mockito

/** Drive the same planned stock change and delayed money callbacks as a Buy sign. */
class StockTradeTest {
  private val events = mutableListOf<String>()
  private val buyer = UUID.randomUUID()
  private val owner = UUID.randomUUID()
  private val replies = ArrayDeque<CompletableFuture<EconomyResult>>()
  private var rejectOwner = false
  private val server = Mockito.mock(Server::class.java)
  private val item = stack()
  private val chest = Slot("chest", item)
  private val player = Slot("player", null)

  // Each slot holds at most one whole item. Identity distinguishes a replacement by a third party.
  private fun stack(): ItemStack {
    val stack = Mockito.mock(ItemStack::class.java)
    Mockito.`when`(stack.type).thenReturn(Material.STONE)
    Mockito.`when`(stack.amount).thenReturn(1)
    Mockito.`when`(stack.maxStackSize).thenReturn(1)
    Mockito.`when`(stack.isSimilar(stack)).thenReturn(true)
    Mockito.`when`(stack.clone()).thenReturn(stack)
    return stack
  }

  private inner class Slot(name: String, var value: ItemStack?) {
    var afterWrite: () -> Unit = {}
    val inventory = Mockito.mock(Inventory::class.java)

    init {
      Mockito.`when`(inventory.size).thenReturn(1)
      Mockito.`when`(inventory.maxStackSize).thenReturn(1)
      Mockito.`when`(inventory.getItem(0)).thenAnswer { value }
      Mockito.doAnswer {
            value = it.getArgument<ItemStack?>(1)
            events += "$name:${if (value == null) "empty" else "full"}"
            afterWrite()
            null
          }
          .`when`(inventory)
          .setItem(Mockito.eq(0), Mockito.any())
    }
  }

  private val economy =
      Mockito.mock(OyasaiEconomyApi::class.java) { call ->
        val account = call.arguments[1]
        val name =
            when (account) {
              buyer -> "buyer"
              owner -> "owner"
              else -> error("unexpected account")
            }
        assertEquals(listOf("yen", account, 10L, false), call.arguments.toList())
        events +=
            when (call.method.name) {
              "withdraw" -> "-$name"
              "deposit" -> "+$name"
              else -> error(call.method.name)
            }
        val accepted = !(rejectOwner && account == owner)
        val saved = CompletableFuture<EconomyResult>()
        if (accepted) replies.addLast(saved)
        EconomyOperation(accepted, saved)
      }

  private val journal =
      object : TradeJournal {
        override fun begin(): Long {
          events += "pending"
          return 1
        }

        override fun finish(id: Long, status: String, detail: String, halt: String?) {
          events += status
        }

        override fun halt(id: Long, reason: String) {
          events += reason
        }
      }

  private fun start(acceptOwner: Boolean = true) {
    rejectOwner = !acceptOwner
    val plugin = Mockito.mock(Plugin::class.java)
    Mockito.`when`(plugin.server).thenReturn(server)
    Mockito.`when`(plugin.isEnabled).thenReturn(true)
    Mockito.`when`(server.isPrimaryThread).thenReturn(true)
    val funds = EconomyTradeFunds(plugin, economy)
    val plan =
        checkNotNull(StockPlan.plan(chest.inventory, player.inventory, listOf(item), false, true))
    AsyncTrade(journal, funds, plan::apply).execute("Buy", buyer.toString(), owner.toString(), 10) {
      events += it.name
    }
    assertEquals(listOf("pending", "-buyer"), events)
    reply()
    assertEquals(listOf("pending", "-buyer", "+owner"), events.take(3))
  }

  private fun reply() {
    assertEquals(1, replies.size)
    val delta = if (events.last().startsWith("-")) -10L else 10L
    replies.removeFirst().complete(EconomyResult.Success(100 + delta, delta))
  }

  @Test
  fun rejectedOwnerCreditReversesOnlyTheBuyerDebit() {
    start(acceptOwner = false)
    assertEquals(listOf("+buyer"), events.drop(3))
    reply()
    assertEquals(listOf("+buyer", "compensated", "FAILED"), events.drop(3))
    assertSame(item, chest.value)
    assertNull(player.value)
  }

  @Test
  fun exceptionalSaveLeavesTheJournalPendingWithoutReversingTheBuyerDebit() {
    start()
    replies.removeFirst().completeExceptionally(IllegalStateException("save failed"))
    assertEquals(listOf("入出金結果不明", "HALTED"), events.drop(3))
    assertSame(item, chest.value)
    assertNull(player.value)
    assertEquals(0, replies.size)
  }

  @Test
  fun offThreadCompletionWaitsForTheGameThreadBeforeMovingStock() {
    val tasks = ArrayDeque<Runnable>()
    val task = Mockito.mock(BukkitTask::class.java)
    val scheduler =
        Mockito.mock(BukkitScheduler::class.java) { call ->
          assertEquals("runTask", call.method.name)
          tasks.addLast(call.arguments[1] as Runnable)
          task
        }
    start()
    Mockito.`when`(server.scheduler).thenReturn(scheduler)
    Mockito.`when`(server.isPrimaryThread).thenReturn(false)
    reply()
    assertEquals(3, events.size)
    assertSame(item, chest.value)
    Mockito.`when`(server.isPrimaryThread).thenReturn(true)
    tasks.single().run()
    assertEquals(listOf("chest:empty", "player:full", "success", "SUCCESS"), events.drop(3))
  }

  @Test
  fun stockMovesOnlyAfterBothPaymentsComplete() {
    start()
    reply()
    assertEquals(listOf("chest:empty", "player:full", "success", "SUCCESS"), events.drop(3))
    assertNull(chest.value)
    assertSame(item, player.value)
    assertEquals(0, replies.size)
  }

  @Test
  fun inventoryChangedDuringPaymentIsNotOverwritten() {
    start()
    val replacement = stack()
    player.value = replacement
    reply()
    reply()
    reply()
    assertEquals(listOf("-owner", "+buyer", "compensated", "FAILED"), events.drop(3))
    assertSame(item, chest.value)
    assertSame(replacement, player.value)
  }

  @Test
  fun failureAfterWriteRestoresTouchedSlotsBeforeCompensating() {
    player.afterWrite = { if (player.value != null) error("write failed") }
    start()
    reply()
    assertEquals(
        listOf("chest:empty", "player:full", "player:empty", "chest:full", "-owner"),
        events.drop(3),
    )
    assertSame(item, chest.value)
    assertNull(player.value)
    reply()
    reply()
    assertEquals(listOf("+buyer", "compensated", "FAILED"), events.takeLast(3))
  }

  @Test
  fun uncertainRestorationStopsWithoutCompensationOrFinalizingTheJournal() {
    val replacement = stack()
    player.afterWrite = { player.value = replacement }
    start()
    reply()
    assertEquals(listOf("chest:empty", "player:full", "品物の復元結果不明", "HALTED"), events.drop(3))
    assertNull(chest.value)
    assertSame(replacement, player.value)
    assertEquals(0, replies.size)
  }
}
