package io.oyasai.signshop

import io.oyasai.economy.api.EconomyResult
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SignShopTest {
  @Test
  fun denyUseRespectsOverrides() {
    val deny = "SignShop.DenyUse.Buy"
    val cases =
        listOf(
            Triple("OP", true, setOf(deny) to false),
            Triple("wildcard holder", false, setOf(deny, "Signshop.Signs.*") to false),
            Triple("DenyUse only", false, setOf(deny) to true),
            Triple("no permissions", false, emptySet<String>() to false),
            Triple("SuperAdmin", false, setOf(deny, "SignShop.SuperAdmin") to false),
            Triple("Signs type", false, setOf(deny, "Signshop.Signs.Buy") to false),
            Triple("Admin type", false, setOf(deny, "SignShop.Admin.Buy") to false),
            Triple("Admin wildcard", false, setOf(deny, "SignShop.Admin.*") to false),
        )
    for ((name, isOp, permissionAndExpected) in cases) {
      val (permissions, expected) = permissionAndExpected
      assertEquals(expected, denyUse("Buy", isOp, permissions::contains), name)
    }
  }

  @Test
  fun economyMoneyResult() {
    assertEquals(MoneyResult.FAILED, moneyResult(EconomyResult.InsufficientFunds(0, 10), 10))
    assertEquals(MoneyResult.OK, moneyResult(EconomyResult.Success(100, 10), 10))
    assertEquals(MoneyResult.OK, moneyResult(EconomyResult.Success(100, -10), 10))
    assertEquals(MoneyResult.UNKNOWN, moneyResult(EconomyResult.Success(100, 9), 10))
    assertEquals(MoneyResult.UNKNOWN, moneyResult(EconomyResult.Failed("保存失敗"), 10))
  }

  @Test
  fun price() {
    assertEquals(1200, priceYen(" ¥1,200 "))
    assertEquals(0, priceYen("￥0"))
    assertNull(priceYen("1.5"))
    listOf("-1", "1狐火", "", "0.1", "1,00", "NaN", "10,000,000,000,001").forEach {
      assertNull(priceYen(it), it)
    }
  }

  private class Journal(private val failFinish: Boolean = false) : TradeJournal {
    var status = ""
    var halt = false

    override fun begin() = 1L

    override fun finish(id: Long, status: String, detail: String, halt: String?) {
      if (failFinish) error("終状態を書き込めない")
      this.status = status
      this.halt = halt != null
    }

    override fun halt(id: Long, reason: String) {
      halt = true
    }
  }

  private class Funds : AsyncTradeFunds {
    val balances = mutableMapOf("buyer" to 100L, "owner" to 100L)
    var calls = 0
    var failAt = -1
    var failure = MoneyResult.FAILED

    override fun withdraw(account: String, yen: Long, onResult: (MoneyResult) -> Unit) =
        onResult(move(account, -yen))

    override fun deposit(account: String, yen: Long, onResult: (MoneyResult) -> Unit) =
        onResult(move(account, yen))

    private fun move(account: String, amount: Long): MoneyResult {
      calls++
      if (calls == failAt) return failure
      balances[account] = balances.getValue(account) + amount
      return MoneyResult.OK
    }
  }

  // Funds answers inline. A missing or duplicate completion must fail the test.
  private fun AsyncTrade.runImmediately(kind: String, yen: Long): TradeResult {
    val outcomes = mutableListOf<TradeResult>()
    execute(kind, "buyer", "owner", yen) { outcomes += it }
    return outcomes.single()
  }

  @Test
  fun successfulTradeMovesThePriceInTheExpectedDirection() {
    val expected =
        mapOf(
            "Buy" to (90L to 110L),
            "Device" to (90L to 110L),
            "Sell" to (110L to 90L),
            "iBuy" to (90L to 100L),
            "iSell" to (110L to 100L),
        )
    for ((kind, balances) in expected) {
      val journal = Journal()
      val funds = Funds()
      val result = AsyncTrade(journal, funds) { StockResult.OK }.runImmediately(kind, 10)
      assertEquals(TradeResult.SUCCESS, result, kind)
      assertEquals(balances, funds.balances["buyer"] to funds.balances["owner"], kind)
      assertEquals("success", journal.status)
    }
  }

  @Test
  fun failedJournalWriteHaltsWithoutMovingMoneyAgain() {
    for (stock in listOf(StockResult.OK, StockResult.RESTORED)) {
      val journal = Journal(failFinish = true)
      val funds = Funds()
      val result = AsyncTrade(journal, funds) { stock }.runImmediately("Buy", 10)
      assertEquals(TradeResult.HALTED, result)
      assertTrue(journal.halt)
      assertEquals("", journal.status)
      assertEquals(if (stock == StockResult.OK) 2 else 4, funds.calls)
    }
  }

  @Test
  fun compensationAtEachPhase() {
    for (kind in KINDS) {
      val count = if (kind in listOf("iBuy", "iSell")) 1 else 2
      for (failure in 1..count + 1) {
        val journal = Journal()
        val funds = Funds()
        if (failure <= count) funds.failAt = failure
        var stock = 0
        val result =
            AsyncTrade(journal, funds) {
                  stock++
                  StockResult.RESTORED
                }
                .runImmediately(kind, 10)
        assertEquals(TradeResult.FAILED, result, "$kind / $failure")
        assertEquals(mapOf("buyer" to 100L, "owner" to 100L), funds.balances)
        assertEquals(if (failure <= count) 0 else 1, stock)
        assertEquals(if (failure == 1) "failed" else "compensated", journal.status)
        assertEquals(false, journal.halt)
      }
    }
  }

  @Test
  fun asyncTradeWaitsForEachLegAndReversesInOrderBeforeStopping() {
    val journal = Journal()
    val calls = mutableListOf<String>()
    val pending = ArrayDeque<(MoneyResult) -> Unit>()
    val funds =
        object : AsyncTradeFunds {
          override fun withdraw(account: String, yen: Long, onResult: (MoneyResult) -> Unit) {
            calls += "-$account:$yen"
            pending.addLast(onResult)
          }

          override fun deposit(account: String, yen: Long, onResult: (MoneyResult) -> Unit) {
            calls += "+$account:$yen"
            pending.addLast(onResult)
          }
        }
    val outcomes = mutableListOf<TradeResult>()
    AsyncTrade(journal, funds) {
          calls += "stock"
          StockResult.RESTORED_HALT
        }
        .execute("Device", "buyer", "owner", 10) { outcomes += it }

    for (step in listOf("-buyer:10", "+owner:10", "-owner:10", "+buyer:10")) {
      assertEquals(step, calls.last())
      assertEquals(1, pending.size)
      assertEquals("", journal.status)
      assertTrue(outcomes.isEmpty())
      pending.removeFirst()(MoneyResult.OK)
    }
    assertEquals(listOf("-buyer:10", "+owner:10", "stock", "-owner:10", "+buyer:10"), calls)
    assertEquals("compensated", journal.status)
    assertTrue(journal.halt)
    assertEquals(listOf(TradeResult.HALTED), outcomes)
  }

  @Test
  fun failedCompensationHaltsOnlyItsShop() {
    val journal = Journal()
    val funds = Funds()
    funds.failAt = 3
    val result = AsyncTrade(journal, funds) { StockResult.RESTORED }.runImmediately("Buy", 10)
    assertEquals(TradeResult.HALTED, result)
    assertTrue(journal.halt)
    assertEquals("compensation_failed", journal.status)
    val other = Journal()
    assertEquals(
        TradeResult.SUCCESS,
        AsyncTrade(other, Funds()) { StockResult.OK }.runImmediately("Buy", 10),
    )
  }

  @Test
  fun freeShopSkipsEconomy() {
    val funds = Funds()
    val journal = Journal()
    assertEquals(
        TradeResult.SUCCESS,
        AsyncTrade(journal, funds) { StockResult.OK }.runImmediately("Buy", 0),
    )
    assertEquals(0, funds.calls)
  }

  @Test
  fun unknownMoneyLeavesPendingAndHalts() {
    for (step in 1..2) {
      val journal = Journal()
      val funds =
          Funds().apply {
            failAt = step
            failure = MoneyResult.UNKNOWN
          }
      val trade = AsyncTrade(journal, funds) { throw AssertionError("Stock must remain untouched") }
      assertEquals(TradeResult.HALTED, trade.runImmediately("Buy", 10))
      assertEquals(step, funds.calls)
      assertTrue(journal.halt)
      assertEquals("", journal.status)
    }
  }

  private val sample =
      """
      DataVersion: 8
      extra: retained
      sellers:
        sample/shop:
          owner: 00000000-0000-0000-0000-000000000001
          sign: 1/2/3/world
          shopworld: world
          containables: [2/2/3/world]
          activatables: []
          items: ['YAML:Zm9v']
          unknown: retained
      deferred_sellers:
        later/shop: {owner: example, items: []}
      invalid_sellers: {}
      """
          .trimIndent()

  @Test
  fun importIsAtomicAndOnlyOnce() {
    val dir = Files.createTempDirectory("signshop-test")
    val source = dir.resolve("sellers.yml")
    Files.writeString(source, sample)
    val originalSha =
        java.security.MessageDigest.getInstance("SHA-256")
            .digest(Files.readAllBytes(source))
            .toList()
    val db = dir.resolve("shops.db")
    ShopStore(db, source).use { store ->
      assertEquals(2, store.shops.size)
      assertEquals("retained", store.shops["sellers" to "sample/shop"]?.record?.get("unknown"))
    }
    assertEquals(
        originalSha,
        java.security.MessageDigest.getInstance("SHA-256")
            .digest(Files.readAllBytes(source))
            .toList(),
    )
    Files.writeString(source, "broken: [")
    ShopStore(db, source).use { assertEquals(2, it.shops.size) }
    val bad = Files.createTempDirectory("signshop-bad")
    Files.writeString(bad.resolve("sellers.yml"), "sellers: {a: {}, a: {}}")
    assertFailsWith<Exception> {
      ShopStore(bad.resolve("shops.db"), bad.resolve("sellers.yml")).close()
    }
    val malformed = Files.createTempDirectory("signshop-malformed")
    Files.writeString(malformed.resolve("sellers.yml"), "sellers: [broken]")
    assertFailsWith<Exception> {
      ShopStore(malformed.resolve("shops.db"), malformed.resolve("sellers.yml")).close()
    }
    assertFailsWith<Exception> { ShopYaml.read("a: &item value\nb: *item\n") }
    assertFailsWith<Exception> { ShopYaml.read("a: !!str value\n") }
  }

  @Test
  fun productionCopyIfProvided() {
    val path = System.getenv("SIGN_SHOP_REAL_YAML") ?: return
    val source = java.nio.file.Path.of(path)
    val dir = Files.createTempDirectory(source.parent, "roundtrip-")
    try {
      ShopStore(dir.resolve("shops.db"), source).use { store ->
        val root = ShopYaml.read(Files.readString(source))
        for (section in SECTIONS) {
          val expected = root[section] as Map<*, *>
          val actual = store.shops.values.filter { it.section == section }
          assertEquals(expected.keys, actual.map { it.key }.toSet())
          actual.forEach { assertEquals(expected[it.key], it.record) }
        }
      }
      val python = System.getenv("SIGN_SHOP_EXPORT_PYTHON") ?: return
      val tool = java.nio.file.Path.of("tools/export_sqlite_to_sellers.py").toAbsolutePath()
      val process =
          ProcessBuilder(
                  python,
                  tool.toString(),
                  "--input",
                  dir.resolve("shops.db").toString(),
                  "--output",
                  dir.resolve("export.yml").toString(),
              )
              .directory(java.nio.file.Path.of(".").toFile())
              .redirectErrorStream(true)
              .start()
      val output = process.inputStream.bufferedReader().readText()
      assertEquals(0, process.waitFor(), output)
      assertEquals(
          ShopYaml.read(Files.readString(source)),
          ShopYaml.read(Files.readString(dir.resolve("export.yml"))),
      )
    } finally {
      Files.list(dir).use { files -> files.forEach { Files.deleteIfExists(it) } }
      Files.deleteIfExists(dir)
    }
  }
}
