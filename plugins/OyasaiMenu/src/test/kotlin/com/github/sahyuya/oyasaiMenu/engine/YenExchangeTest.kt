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
import org.bukkit.configuration.file.YamlConfiguration
import org.junit.jupiter.api.io.TempDir

class YenExchangeTest {
  @TempDir lateinit var directory: Path
  private val player = UUID.randomUUID()
  private val marker
    get() = directory.resolve("$player.log")

  private val balances = mutableMapOf("token" to 100L, "yen" to 500L)
  private val calls = mutableListOf<Pair<String, Long>>()
  private val commands = mutableListOf<String>()
  private val messages = mutableListOf<String>()
  private val next = ArrayDeque<() -> Unit>()
  private val timeouts = mutableListOf<() -> Unit>()
  private var pending: CompletableFuture<EconomyResult>? = null
  private var maximum = Long.MAX_VALUE
  private var rejectRefund = false

  private val product = run {
    val stream = checkNotNull(javaClass.getResourceAsStream("/menus/shop/pointshop.yml"))
    val yaml = stream.bufferedReader().use { YamlConfiguration.loadConfiguration(it) }
    val section = checkNotNull(yaml.getConfigurationSection("point1.items.12"))
    PointShopItem(
        "12",
        Material.EMERALD,
        section.getString("name")!!,
        emptyList(),
        section.getLong("cost"),
        section.getString("message")!!,
        section.getStringList("commands"),
    )
  }

  private val api =
      Proxy.newProxyInstance(javaClass.classLoader, arrayOf(OyasaiEconomyApi::class.java)) {
          _,
          method,
          args ->
        val currency = args[0] as String
        check(args[1] == player)
        when (method.name) {
          "balance" -> balances.getValue(currency)
          "withdraw",
          "deposit" -> {
            check(pending == null)
            val delta = (args[2] as Long) * if (method.name == "withdraw") -1 else 1
            calls += currency to delta
            val refused =
                if (currency == "yen") balances.getValue(currency) + delta > maximum
                else rejectRefund && delta > 0
            if (refused)
                EconomyOperation(
                    false,
                    CompletableFuture.completedFuture(EconomyResult.Failed("limit")),
                )
            else EconomyOperation(true, CompletableFuture<EconomyResult>().also { pending = it })
          }
          else -> error(method.name)
        }
      } as OyasaiEconomyApi

  private fun newTrades() =
      ShopTrades(
          TradeJournal(directory) { it.run() },
          { api },
          { ticks, action -> if (ticks == 200L) timeouts += action else next.addLast(action) },
          { id, text ->
            check(id == player)
            messages += text
          },
          Logger.getAnonymousLogger().apply { useParentHandlers = false },
      )

  private val trades by lazy { newTrades() }

  private fun drain() {
    while (next.isNotEmpty()) next.removeFirst()()
  }

  private fun buy(service: ShopTrades = trades, item: PointShopItem = product) {
    PointOrder("point1", item)
        .submit(
            false,
            service,
            player,
            { true },
            { false },
            {},
            {
              commands += it
              true
            },
            { messages += "success $it" },
            {},
        )
    drain()
  }

  private fun settle(result: EconomyResult? = null) {
    val future = assertNotNull(pending)
    pending = null
    val (currency, delta) = calls.last()
    val outcome = result ?: EconomyResult.Success(balances.getValue(currency) + delta, delta)
    if (outcome is EconomyResult.Success) balances[currency] = outcome.newBalance
    future.complete(outcome)
    drain()
  }

  private fun assertBalances(points: Long, yen: Long) {
    assertEquals(mapOf("token" to points, "yen" to yen), balances)
    assertTrue(commands.isEmpty(), "Unexpected command dispatch: $commands")
  }

  private val exchange = listOf("token" to -98L, "yen" to 100000L)

  @Test
  fun bundledExchangeRequiresBothDurableWrites() {
    assertEquals(listOf("eco give %player% 100000"), product.commands)
    buy()
    assertEquals(exchange.take(1), calls)
    assertBalances(100, 500)
    settle()
    assertTrue(messages.isEmpty(), "Premature purchase notification: $messages, saved=$balances")
    assertEquals(exchange, calls)
    assertBalances(2, 500)
    assertTrue(marker.exists())
    settle()
    assertBalances(2, 100500)
    assertEquals(listOf("success 2"), messages)
    assertFalse(marker.exists())
  }

  @Test
  fun maximumRejectionRefundsOnceAndOnlyReportsAfterRefundSave() {
    maximum = 100499
    buy()
    settle()
    assertEquals(exchange + ("token" to 98L), calls)
    assertBalances(2, 500)
    assertTrue(messages.isEmpty())
    assertContains(marker.readText(), "YEN_REJECTED")
    settle()
    assertBalances(100, 500)
    assertContains(messages.single(), "返金しました")
    assertFalse(marker.exists())
  }

  @Test
  fun delayedSuccessKeepsOneDepositDespiteTimeoutAndRepeatedOrder() {
    buy()
    settle()
    timeouts.forEach { it() }
    assertContains(messages.single(), "確認中")
    buy()
    assertContains(messages.last(), "処理中")
    assertBalances(2, 500)
    assertTrue(marker.exists())
    settle()
    assertBalances(2, 100500)
    assertEquals(exchange, calls)
    assertEquals(1, messages.count { it == "success 2" })
    assertFalse(marker.exists())
  }

  private fun assertHeld(stage: String) {
    val audit = marker.readText()
    val id = audit.lineSequence().first().substringAfter("shop ").substringBefore(' ')
    UUID.fromString(id)
    assertContains(audit, "token amount=98 before=100")
    assertContains(audit, "DELIVER balance=2")
    assertContains(audit, "yen amount=100000 before=500")
    assertContains(audit, stage)
    assertContains(messages.single(), id)
    assertFalse(messages.any { it.startsWith("success") || "返金しました" in it })
    buy(newTrades())
    assertContains(messages.last(), "未解決")
    assertEquals(audit, marker.readText())
    assertEquals(exchange, calls)
    assertTrue(commands.isEmpty())
  }

  @Test
  fun acceptedStorageFailureCannotProveNoCredit() {
    buy()
    settle()
    settle(EconomyResult.Failed("storage"))
    assertHeld("YEN_UNCONFIRMED")
    assertBalances(2, 500)
  }

  @Test
  fun unknownAfterActualCreditCannotRefundOrRepeat() {
    buy()
    settle()
    balances["yen"] = 100500L
    assertNotNull(pending).completeExceptionally(IllegalStateException("lost reply"))
    drain()
    assertHeld("YEN_UNKNOWN")
    assertBalances(2, 100500)
  }

  @Test
  fun mismatchedCreditIsHeldWithTheReportedDeltaAndBalance() {
    buy()
    settle()
    settle(EconomyResult.Success(100499, 99999))
    assertHeld("YEN_MISMATCH delta=99999 balance=100499")
    assertBalances(2, 100499)
  }

  @Test
  fun restartDuringDepositDoesNotResubmitEitherCurrency() {
    buy()
    settle()
    val audit = marker.readText()
    assertContains(audit, "token amount=98 before=100")
    assertContains(audit, "DELIVER balance=2")
    assertContains(audit, "yen amount=100000 before=500")
    buy(newTrades())
    assertContains(messages.single(), "未解決")
    assertEquals(exchange, calls)
    assertBalances(2, 500)
    assertEquals(audit, marker.readText())
  }

  @Test
  fun failedPointsPaymentNeverAttemptsTheCredit() {
    buy()
    settle(EconomyResult.Failed("storage"))
    assertEquals(exchange.take(1), calls)
    assertBalances(100, 500)
    assertContains(messages.single(), "引き落とし結果を確認できません")
    val audit = marker.readText()
    assertContains(audit, "DEBIT_UNCONFIRMED")
    assertContains(audit, "exchange=yen:+100000 token amount=98")
    buy(newTrades())
    assertContains(messages.last(), "未解決")
    assertEquals(audit, marker.readText())
    assertEquals(exchange.take(1), calls)
  }

  @Test
  fun refundFailureLeavesBothCurrenciesForReconciliation() {
    maximum = 100499
    rejectRefund = true
    buy()
    settle()
    assertEquals(exchange + ("token" to 98L), calls)
    assertBalances(2, 500)
    assertContains(messages.single(), "返金にも失敗")
    assertContains(marker.readText(), "YEN_REJECTED")
    assertContains(marker.readText(), "REFUND_FAILED")
  }

  @Test
  fun installedCopyWithDifferentKeyAlsoUsesOnlyTheDepositApi() {
    buy(item = product.copy(key = "existing-exchange"))
    settle()
    settle()
    assertEquals(exchange, calls)
    assertBalances(2, 100500)
    assertEquals(listOf("success 2"), messages)
    assertFalse(marker.exists())
  }

  @Test
  fun restartingAfterYenSaveBeforeFinalizationCannotRepeatTheExchange() {
    buy()
    settle()
    balances["yen"] = 100500L
    assertNotNull(pending).complete(EconomyResult.Success(100500L, 100000L))
    next.removeFirst()() // Return from the economy worker. The journal has been written.
    next.clear() // Simulate losing the continuation before the final success notification.
    assertTrue(messages.isEmpty())
    val audit = marker.readText()
    assertContains(audit, "YEN_SAVED delta=100000 balance=100500")
    buy(newTrades())
    assertContains(messages.single(), "未解決")
    assertEquals(exchange, calls)
    assertBalances(2, 100500)
    assertEquals(audit, marker.readText())
  }

  @Test
  fun unrelatedCommandListsKeepConsoleDispatch() {
    val mixed = product.copy(commands = listOf("give %player% stone", "say hello"))
    buy(item = mixed)
    settle()
    assertEquals(mixed.commands, commands)
    assertEquals(exchange.take(1), calls)
    assertEquals(listOf("success 2"), messages)
    assertFalse(marker.exists())
  }
}
