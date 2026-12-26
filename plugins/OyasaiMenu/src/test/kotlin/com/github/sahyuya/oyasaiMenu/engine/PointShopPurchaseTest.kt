package com.github.sahyuya.oyasaiMenu.engine

import com.github.sahyuya.oyasaiMenu.OyasaiMenu
import com.github.sahyuya.oyasaiMenu.loader.PointShopLoader
import com.github.sahyuya.oyasaiMenu.manager.CooldownManager
import com.github.sahyuya.oyasaiMenu.model.PointShopCategory
import com.github.sahyuya.oyasaiMenu.model.PointShopItem
import io.oyasai.economy.api.EconomyOperation
import io.oyasai.economy.api.OyasaiEconomyApi
import io.papermc.paper.registry.RegistryAccess
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.Registry
import org.bukkit.command.ConsoleCommandSender
import org.bukkit.entity.Player
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder
import org.bukkit.inventory.InventoryView
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.PlayerInventory
import org.bukkit.plugin.ServicesManager
import org.bukkit.scheduler.BukkitScheduler
import org.bukkit.scheduler.BukkitTask
import org.mockito.Mockito
import org.mockito.stubbing.Answer

/** Use the holder produced by openShop and enter through the actual click listener. */
class PointShopPurchaseTest {
  private val id = UUID.randomUUID()
  private val actions = mutableListOf<String>()
  private val pending = ArrayDeque<Runnable>()
  private var online = true

  private fun tick() = pending.removeFirst().run()

  @Test
  fun debitRejectionLeavesTheShopOpen() {
    purchase(debit = false) {
      assertEquals(listOf("withdraw", "§cポイント不足、または引き落としに失敗しました。"), actions)
    }
  }

  @Test
  fun disconnectBeforeCloseRefundsWithoutClosing() {
    purchase {
      assertEquals(listOf("withdraw"), actions)
      online = false
      tick()
      assertEquals(listOf("withdraw", "refund"), actions)
    }
  }

  @Test
  fun disconnectBetweenCloseAndDeliveryRefundsWithoutDispatch() {
    purchase {
      tick()
      assertEquals(listOf("withdraw", "close"), actions)
      online = false
      tick()
      assertEquals(listOf("withdraw", "close", "refund"), actions)
    }
  }

  @Test
  fun firstFailureRefundsAndRefreshesEvenWhenTheShopStaysOpen() {
    purchase(close = false, failAt = 1) {
      assertEquals(
          listOf(
              "withdraw",
              "give .buyer $id 7",
              "refund",
              "§c商品を実行できなかったためポイントを返金しました。運営へ連絡してください。",
              "refresh",
          ),
          actions,
      )
    }
  }

  @Test
  fun rejectedRefundIsReportedWithoutRetry() {
    purchase(failAt = 1, refund = false) {
      tick()
      tick()
      assertEquals(
          listOf(
              "withdraw",
              "close",
              "give .buyer $id 7",
              "refund",
              "§c商品を実行できず、ポイントの返金にも失敗しました。運営へ連絡してください。",
          ),
          actions,
      )
    }
  }

  @Test
  fun partialFulfillmentStopsWithoutRefund() {
    purchase(failAt = 2) {
      tick()
      tick()
      assertEquals(
          listOf(
              "withdraw",
              "close",
              "give .buyer $id 7",
              "second",
              "§c商品の一部を実行できませんでした。返金は行っていません。運営へ連絡してください。",
          ),
          actions,
      )
    }
  }

  @Test
  fun freeItemFailureDoesNotTouchTheAccount() {
    purchase(cost = 0, failAt = 1) {
      tick()
      tick()
      assertEquals(
          listOf(
              "close",
              "give .buyer $id 0",
              "§c商品を実行できませんでした。運営へ連絡してください。",
          ),
          actions,
      )
    }
  }

  @Test
  fun successfulPurchaseClosesOneTickBeforeDelivery() {
    // Sound constants are resolved through the Paper registry on first use.
    Mockito.mockStatic(RegistryAccess::class.java).use { registries ->
      val access = Mockito.mock(RegistryAccess::class.java) { Mockito.mock(Registry::class.java) }
      registries.`when`<RegistryAccess> { RegistryAccess.registryAccess() }.thenReturn(access)
      purchase {
        assertEquals(listOf("withdraw"), actions)
        tick()
        assertEquals(listOf("withdraw", "close"), actions)
        tick()
        assertEquals(
            listOf(
                "withdraw",
                "close",
                "give .buyer $id 7",
                "second",
                "third",
                "§a.buyer 7 13",
                "sound",
            ),
            actions,
        )
      }
    }
  }

  private fun purchase(
      close: Boolean = true,
      cost: Long = 7,
      failAt: Int? = null,
      debit: Boolean = true,
      refund: Boolean = true,
      verify: () -> Unit,
  ) {
    val item =
        PointShopItem(
            "1",
            Mockito.mock(Material::class.java),
            "",
            emptyList(),
            cost,
            "&a%player% %price% %tokens%",
            listOf("give %player% %uuid% %price%", "second", "third"),
            close,
        )
    val category = PointShopCategory("test", "shop", mapOf("1" to item))
    val loader = Mockito.mock(PointShopLoader::class.java)
    Mockito.`when`(loader.getCategory(category.id)).thenReturn(category)
    val plugin = Mockito.mock(OyasaiMenu::class.java)
    Mockito.`when`(plugin.pointShopLoader).thenReturn(loader)
    Mockito.`when`(plugin.logger).thenReturn(Logger.getAnonymousLogger())
    val engine = PointShopEngine(plugin)
    val inventory = Mockito.mock(Inventory::class.java)
    val view = Mockito.mock(InventoryView::class.java)
    Mockito.`when`(view.topInventory).thenReturn(inventory)
    val bottom = Mockito.mock(PlayerInventory::class.java)
    val player =
        Mockito.mock(Player::class.java) { call ->
          when (call.method.name) {
            "getUniqueId" -> id
            "getName" -> ".buyer"
            "getGameMode" -> GameMode.CREATIVE
            "getInventory" -> bottom
            "getLocation" -> Location(null, 0.0, 0.0, 0.0)
            "isOnline" -> online
            "getOpenInventory" -> view
            "closeInventory" -> {
              actions += "close"
              null
            }
            "sendMessage" -> {
              actions += call.arguments.first().toString()
              null
            }
            "playSound" -> {
              actions += "sound"
              null
            }
            else -> Mockito.RETURNS_DEFAULTS.answer(call)
          }
        }
    val economy =
        Mockito.mock(OyasaiEconomyApi::class.java) { call ->
          when (call.method.name) {
            "withdraw",
            "deposit" -> {
              assertEquals(listOf("token", id, cost, false), call.arguments.toList())
              val charge = call.method.name == "withdraw"
              actions += if (charge) "withdraw" else "refund"
              EconomyOperation(if (charge) debit else refund, CompletableFuture())
            }
            "balance" -> 13L
            "format" -> "13"
            else -> error(call.method.name)
          }
        }
    val services = Mockito.mock(ServicesManager::class.java)
    Mockito.`when`(services.load(OyasaiEconomyApi::class.java)).thenReturn(economy)
    val task = Mockito.mock(BukkitTask::class.java)
    val scheduler =
        Mockito.mock(BukkitScheduler::class.java) { call ->
          assertEquals("runTaskLater", call.method.name)
          assertEquals(1L, call.arguments[2])
          pending.addLast(call.arguments[1] as Runnable)
          task
        }
    val console = Mockito.mock(ConsoleCommandSender::class.java)
    var dispatched = 0
    val bukkit =
        Answer<Any?> { call ->
          when (call.method.name) {
            "getScheduler" -> scheduler
            "getServicesManager" -> services
            "getConsoleSender" -> console
            "createInventory" -> {
              Mockito.`when`(inventory.holder).thenReturn(call.arguments[0] as InventoryHolder)
              inventory
            }
            "dispatchCommand" -> {
              assertEquals(console, call.arguments[0])
              actions += call.arguments[1] as String
              ++dispatched != failAt
            }
            else -> Mockito.RETURNS_DEFAULTS.answer(call)
          }
        }
    try {
      Mockito.mockStatic(Bukkit::class.java, bukkit).use {
        Mockito.mockConstruction(ItemStack::class.java).use {
          engine.openShop(player, category.id)
          Mockito.doAnswer {
                actions.add("refresh")
                null
              }
              .`when`(inventory)
              .setItem(Mockito.eq(53), Mockito.any(ItemStack::class.java))
          val event = Mockito.mock(InventoryClickEvent::class.java)
          Mockito.`when`(event.whoClicked).thenReturn(player)
          Mockito.`when`(event.view).thenReturn(view)
          Mockito.`when`(event.clickedInventory).thenReturn(inventory)
          Mockito.`when`(event.isLeftClick).thenReturn(true)
          Mockito.`when`(event.rawSlot).thenReturn(0)
          engine.onInventoryClick(event)
          Mockito.verify(event).isCancelled = true
          verify()
          assertTrue(pending.isEmpty())
        }
      }
    } finally {
      CooldownManager.remove(id)
    }
  }
}
