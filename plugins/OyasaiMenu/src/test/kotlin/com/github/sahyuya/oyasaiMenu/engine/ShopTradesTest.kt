package com.github.sahyuya.oyasaiMenu.engine

import com.github.sahyuya.oyasaiMenu.model.PointShopItem
import io.oyasai.economy.api.EconomyOperation
import io.oyasai.economy.api.EconomyResult
import io.oyasai.economy.api.OyasaiEconomyApi
import java.lang.reflect.Proxy
import java.nio.file.Path
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.logging.Logger
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.test.*
import org.bukkit.Material
import org.junit.jupiter.api.io.TempDir

class ShopTradesTest {
  @TempDir lateinit var directory: Path
  private val id = UUID.randomUUID()
  private val marker
    get() = directory.resolve("$id.log")

  private val messages = mutableListOf<String>()
  private val calls = mutableListOf<Pair<String, Long>>()
  private val tasks = mutableListOf<Pair<Long, () -> Unit>>()
  private var tick = 0L
  private var saved = 100L
  private var reject = false
  private var pending: CompletableFuture<EconomyResult>? = null
  private var online = true
  private var owned = false
  private var closed = false
  private var attempts = 0
  private var delivered = 0
  private var failAt = 0
  private var throwAt = 0
  private var refreshes = 0

  // Keep the durable balance separate from acceptance. Complete writes only from the test.
  private val api =
      Proxy.newProxyInstance(javaClass.classLoader, arrayOf(OyasaiEconomyApi::class.java)) {
          _,
          method,
          args ->
        check(args[1] == id)
        when (method.name) {
          "balance" -> saved
          "withdraw",
          "deposit" -> {
            val delta = (args[2] as Long) * if (method.name == "withdraw") -1 else 1
            calls += (args[0] as String) to delta
            if (reject || saved + delta < 0)
                EconomyOperation(
                    false,
                    CompletableFuture.completedFuture(EconomyResult.Failed("rejected")),
                )
            else {
              check(pending == null)
              EconomyOperation(true, CompletableFuture<EconomyResult>().also { pending = it })
            }
          }
          else -> error(method.name)
        }
      } as OyasaiEconomyApi

  private fun newTrades() =
      ShopTrades(
          TradeJournal(directory) { it.run() },
          { api },
          { delay, task -> tasks += tick + delay to task },
          { player, text ->
            check(player == id)
            messages += text
          },
          Logger.getAnonymousLogger().apply { useParentHandlers = false },
      )

  private val trades by lazy { newTrades() }

  private fun advance(ticks: Long = 40) {
    val until = tick + ticks
    while (true) {
      val next = tasks.minByOrNull { it.first } ?: break
      if (next.first > until) break
      tick = next.first
      tasks.remove(next)
      next.second()
    }
    tick = until
  }

  private fun complete(ok: Boolean = true, ticks: Long = 40) {
    val operation = assertNotNull(pending)
    pending = null
    val delta = calls.last().second
    if (ok) saved += delta
    operation.complete(
        if (ok) EconomyResult.Success(saved, delta) else EconomyResult.Failed("storage")
    )
    advance(ticks)
  }

  private val grant = "lp user %uuid% permission set example.permanent true"

  private fun order(
      cost: Long = 30L,
      commands: List<String> = listOf("first", "second"),
      close: Boolean = false,
  ) =
      PointOrder(
          "test",
          PointShopItem(
              "item",
              Material.STONE,
              "stone",
              emptyList(),
              cost,
              "success",
              commands,
              close,
          ),
      )

  private fun buy(
      order: PointOrder = order(),
      confirmed: Boolean = true,
      service: ShopTrades = trades,
  ) {
    order.submit(
        confirmed,
        service,
        id,
        { online },
        { owned },
        { closed = true },
        {
          attempts++
          if (attempts == throwAt) error("unknown")
          if (attempts == failAt) false
          else {
            delivered++
            true
          }
        },
        { messages += "success $it" },
        { refreshes++ },
    )
    advance()
  }

  @Test
  fun waitsForSaveAndDebitsExactlyOnceDespiteRepeatedClicks() {
    buy()
    assertEquals(listOf("token" to -30L), calls)
    assertEquals(0, attempts)
    assertTrue(messages.isEmpty())
    buy()
    assertContains(messages.single(), "処理中")
    complete()
    assertEquals(70, saved)
    assertEquals(2, delivered)
    assertEquals("success 70", messages.last())
    assertEquals(1, calls.size)
    assertEquals(1, refreshes)
    assertFalse(marker.exists())
  }

  @Test
  fun failedWriteDoesNotDeliverRefundOrAnnounceSuccess() {
    buy()
    complete(false)
    assertEquals(100, saved)
    assertEquals(0, attempts)
    assertEquals(1, calls.size)
    assertContains(messages.single(), "引き落としに失敗")
    assertFalse(marker.exists())
  }

  @Test
  fun rejectedChargeLeavesShopOpen() {
    buy(order(101, close = true))
    assertFalse(closed)
    assertEquals(100, saved)
    assertEquals(0, attempts)
    assertContains(messages.single(), "ポイント不足")
  }

  @Test
  fun firstFailureRefundsOnceAndWaitsForTheRefundWrite() {
    failAt = 1
    buy()
    complete()
    assertEquals(70, saved)
    assertEquals(listOf("token" to -30L, "token" to 30L), calls)
    assertTrue(messages.isEmpty())
    buy()
    complete()
    assertEquals(100, saved)
    assertEquals(0, delivered)
    assertEquals(1, attempts)
    assertEquals(2, calls.size)
    assertContains(messages.last(), "返金しました")
    assertEquals(1, refreshes)
  }

  @Test
  fun refundSaveFailureNeverReportsARefundOrRetries() {
    failAt = 1
    buy()
    complete()
    complete(false)
    assertEquals(70, saved)
    assertEquals(0, delivered)
    assertContains(messages.single(), "返金にも失敗")
    assertContains(marker.readText(), "REFUND_FAILED")
    buy()
    assertEquals(2, calls.size)
    assertContains(messages.last(), "未解決")
  }

  @Test
  fun refundRejectionDoesNotRetry() {
    failAt = 1
    buy()
    reject = true
    complete()
    assertEquals(2, calls.size)
    assertEquals(70, saved)
    assertContains(messages.single(), "返金にも失敗")
  }

  @Test
  fun partialDeliveryLeavesAnAuditTrailAcrossRestartWithoutRefundOrReplay() {
    failAt = 2
    buy()
    complete()
    assertEquals(70, saved)
    assertEquals(1, delivered)
    assertContains(messages.single(), "一部")
    val audit = marker.readText()
    for (text in
        listOf("before=100", "balance=70", "completed=1", "command=2", "PARTIAL")) assertContains(
        audit,
        text,
    )
    buy(service = newTrades())
    assertEquals(1, calls.size)
    assertEquals(2, attempts)
    assertEquals(audit, marker.readText())
    assertContains(messages.last(), "未解決")
  }

  @Test
  fun timeoutKeepsTheOriginalOperationForLateSettlement() {
    buy()
    advance(220)
    assertContains(messages.single(), "確認中")
    buy()
    assertEquals(0, attempts)
    assertEquals(1, calls.size)
    complete()
    assertEquals(70, saved)
    assertEquals(2, delivered)
    assertEquals("success 70", messages.last())
  }

  @Test
  fun unknownOutcomeCannotBeReplayedEvenByAFreshInstance() {
    buy()
    pending!!.completeExceptionally(IllegalStateException("unavailable"))
    advance()
    assertContains(messages.single(), "確認できません")
    buy(service = newTrades())
    assertEquals(1, calls.size)
    assertEquals(0, attempts)
    assertEquals(100, saved)
  }

  @Test
  fun disconnectBeforeCloseRefunds() {
    buy(order(close = true))
    online = false
    complete()
    assertFalse(closed)
    complete()
    assertEquals(0, attempts)
    assertEquals(100, saved)
    assertContains(messages.single(), "返金しました")
  }

  @Test
  fun disconnectBetweenCloseAndDispatchRefunds() {
    buy(order(close = true))
    complete(ticks = 2)
    assertTrue(closed)
    assertEquals(0, attempts)
    online = false
    advance()
    complete()
    assertEquals(0, attempts)
    assertEquals(100, saved)
  }

  @Test
  fun zeroPriceFailureNeverTouchesTheLedger() {
    failAt = 1
    buy(order(0))
    assertTrue(calls.isEmpty())
    assertEquals(0, delivered)
    assertEquals(100, saved)
    assertContains(messages.single(), "実行できません")
    assertFalse(messages.single().contains("返金"))
  }

  @Test
  fun confirmationDependsOnPermanentGrantsAndNotPrice() {
    assertFalse(order(999999).needsConfirmation)
    assertTrue(order(1, listOf("give something", grant)).needsConfirmation)
    assertEquals(
        setOf("sample", "group.builders"),
        permanentGrants(
            listOf(
                "LP user %player% permission set sample",
                "/lp user %uuid% parent add builders",
                "lp user %uuid% permission settemp temp true 2d",
                "lp user %uuid% permission set off false",
            )
        ),
    )
  }

  @Test
  fun cancelledPromptCannotBeReused() {
    val offer = order(commands = listOf(grant))
    buy(offer, confirmed = false)
    buy(offer)
    assertTrue(calls.isEmpty())
    assertEquals(100, saved)
    assertEquals(0, delivered)
    assertTrue(messages.isEmpty())
  }

  @Test
  fun alreadyOwnedAtConfirmationDoesNotCharge() {
    owned = true
    buy(order(commands = listOf(grant)))
    assertTrue(calls.isEmpty())
    assertEquals(100, saved)
    assertEquals(0, attempts)
    assertContains(messages.single(), "すでに所持")
  }

  @Test
  fun ownershipChangedDuringPaymentIsCompensated() {
    buy(order(commands = listOf(grant)))
    owned = true
    complete()
    complete()
    assertEquals(100, saved)
    assertEquals(0, attempts)
    assertContains(messages.single(), "返金しました")
  }

  @Test
  fun asyncPermissionGrantMustBeObservedBeforeASecondOrder() {
    val offer = order(commands = listOf(grant))
    buy(offer)
    complete(ticks = 10)
    assertEquals(1, attempts)
    assertTrue(messages.isEmpty())
    buy(offer)
    owned = true
    advance()
    assertEquals("success 70", messages.single())
    buy(order(commands = listOf(grant)))
    assertEquals(1, calls.size)
    assertEquals(1, delivered)
    assertEquals(70, saved)
    assertContains(messages.last(), "すでに所持")
  }

  private fun shopBuy() {
    trades.purchase(
        id,
        "stonex4",
        Currency.YEN,
        100,
        { if (online) null else "offline" },
        {
          delivered++
          Delivery.DONE
        },
        { messages += "purchased $it" },
    )
    advance()
  }

  @Test
  fun yenPurchaseWaitsForTheExactBalanceWrite() {
    shopBuy()
    assertEquals(0, delivered)
    assertTrue(messages.isEmpty())
    complete()
    assertEquals(0, saved)
    assertEquals(1, delivered)
    assertEquals("purchased 0", messages.single())
    assertEquals(listOf("yen" to -100L), calls)
  }

  @Test
  fun failedYenPurchaseNeverGrantsItems() {
    shopBuy()
    complete(false)
    assertEquals(0, delivered)
    assertEquals(100, saved)
    assertContains(messages.single(), "引き落としに失敗")
  }

  @Test
  fun disconnectAfterYenChargeRefundsExactlyOnce() {
    shopBuy()
    online = false
    complete()
    assertEquals(0, saved)
    assertTrue(messages.isEmpty())
    complete()
    assertEquals(0, delivered)
    assertEquals(100, saved)
    assertEquals(listOf("yen" to -100L, "yen" to 100L), calls)
    assertContains(messages.single(), "返金しました")
  }

  private var stock = 4
  private var returned = 0

  private fun sell() {
    trades.sale(
        id,
        "0:STONEx4",
        28,
        { "0=serialized" },
        {
          if (stock != 4) false
          else {
            stock = 0
            true
          }
        },
        {
          if (!online) false
          else {
            returned++
            stock += 4
            true
          }
        },
        { messages += "sold $it" },
    )
    advance()
  }

  @Test
  fun successfulSaleReservesItemsAndExcludesConcurrentPurchase() {
    sell()
    assertEquals(0, stock)
    assertEquals(100, saved)
    assertTrue(messages.isEmpty())
    buy()
    assertContains(messages.single(), "処理中")
    complete()
    assertEquals(128, saved)
    assertEquals(0, stock)
    assertEquals(0, returned)
    assertEquals(0, attempts)
    assertEquals(listOf("yen" to 28L), calls)
    assertEquals("sold 128", messages.last())
    assertFalse(marker.exists())
  }

  @Test
  fun depositFailureReturnsReservedGoodsEvenAfterSlowResponse() {
    sell()
    advance(230)
    assertEquals(0, stock)
    assertContains(messages.single(), "確認中")
    complete(false)
    assertEquals(100, saved)
    assertEquals(4, stock)
    assertEquals(1, returned)
    assertContains(messages.last(), "返却しました")
    assertEquals(1, calls.size)
  }

  @Test
  fun offlineRefundOfGoodsIsClaimedOnceOnLogin() {
    sell()
    online = false
    complete(false)
    assertEquals(0, returned)
    assertContains(marker.readText(), "DEPOSIT_FAILED")
    assertContains(marker.readText(), "0=serialized")
    online = true
    repeat(2) { trades.joined(id) }
    advance()
    assertEquals(100, saved)
    assertEquals(1, returned)
    assertEquals(4, stock)
    assertFalse(marker.exists())
  }

  @Test
  fun uncertainDepositDoesNotReturnOrSellAgain() {
    sell()
    pending!!.completeExceptionally(IllegalStateException("unknown"))
    advance()
    assertEquals(0, returned)
    assertEquals(0, stock)
    assertContains(messages.single(), "確認できません")
    sell()
    assertEquals(1, calls.size)
    assertContains(messages.last(), "未解決")
  }

  @Test
  fun changedInventoryCancelsSaleBeforeDeposit() {
    stock = 2
    sell()
    assertEquals(2, stock)
    assertEquals(100, saved)
    assertTrue(calls.isEmpty())
    assertContains(messages.single(), "取り消し")
    assertFalse(marker.exists())
  }

  @Test
  fun unknownRefundIsNeverRepeatedOrReportedAsSuccessful() {
    failAt = 1
    buy()
    complete()
    advance(205)
    assertContains(messages.single(), "確認中")
    pending!!.completeExceptionally(IllegalStateException("unknown"))
    advance()
    buy()
    assertEquals(70, saved)
    assertEquals(0, delivered)
    assertEquals(2, calls.size)
    assertFalse(messages.any { "返金しました" in it })
    assertContains(marker.readText(), "REFUND balance=70")
  }

  @Test
  fun unobservedGrantStaysPending() {
    buy(order(commands = listOf(grant)))
    complete(ticks = 150)
    assertEquals(70, saved)
    assertEquals(1, delivered)
    assertContains(messages.single(), "付与結果")
    buy()
    assertEquals(1, calls.size)
    assertContains(marker.readText(), "DELIVERY_UNKNOWN")
  }

  @Test
  fun successfulClosedOrderDispatchesOnlyAfterTheFollowingTick() {
    buy(order(close = true))
    complete(ticks = 2)
    assertTrue(closed)
    assertEquals(0, attempts)
    advance(1)
    assertEquals(1, attempts)
    advance()
    assertEquals(70, saved)
    assertEquals(2, delivered)
    assertEquals("success 70", messages.single())
  }

  @Test
  fun commandExceptionPreservesLastKnownProgressWithoutRetry() {
    throwAt = 2
    buy()
    complete()
    assertEquals(70, saved)
    assertEquals(1, delivered)
    assertContains(marker.readText(), "COMMAND_UNKNOWN command=2 completed=1")
    assertContains(messages.single(), "確認できません")
    buy()
    assertEquals(1, calls.size)
    assertEquals(2, attempts)
  }

  @Test
  fun balancesAndDeliveryCountMatchAfterAllAcceptedWritesSettle() {
    buy()
    if (pending != null) complete()
    assertEquals(70, saved)
    assertEquals(2, delivered)
    assertEquals(listOf("success 70"), messages)
  }

  @Test
  fun firstCommandFailureLeavesNoNetChargeAfterAllAcceptedWritesSettle() {
    failAt = 1
    buy()
    if (pending != null) complete()
    if (pending != null) complete()
    assertEquals(100, saved)
    assertEquals(1, attempts)
    assertEquals(0, delivered)
    assertContains(messages.single(), "返金しました")
    assertEquals(listOf("token" to -30L, "token" to 30L), calls)
  }

  @Test
  fun bundledPermissionsRequireConfirmationAndDetectThePrincipalRight() {
    val prefix = "lp user %uuid% permission set "
    val creative =
        order(
            commands =
                listOf(
                        "essentials.gamemode",
                        "essentials.gamemode.survival",
                        "essentials.gamemode.creative",
                    )
                    .map { "$prefix$it true" }
        )
    assertTrue(creative.needsConfirmation)
    assertFalse(creative.owned { it.endsWith(".survival") })
    assertTrue(creative.owned { it.endsWith(".creative") })
    val canvas =
        order(
            commands =
                listOf(
                    "painttools canvas %player%",
                    "${prefix}painttools.canvas.use true",
                    "${prefix}painttools.command.painttools.canvas true",
                )
        )
    assertTrue(canvas.needsConfirmation)
    assertTrue(canvas.owned { it.endsWith(".canvas") })
  }

  @Test
  fun restartBetweenPaymentAndDeliveryDoesNotReplay() {
    buy()
    complete(ticks = 1)
    assertEquals(70, saved)
    assertEquals(0, attempts)
    tasks.clear()
    assertContains(marker.readText(), "DELIVER balance=70")
    buy(service = newTrades())
    assertEquals(70, saved)
    assertEquals(0, attempts)
    assertContains(messages.single(), "未解決")
    assertEquals(1, calls.size)
  }
}
