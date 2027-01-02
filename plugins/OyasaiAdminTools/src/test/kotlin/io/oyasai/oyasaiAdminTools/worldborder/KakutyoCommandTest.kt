package io.oyasai.oyasaiAdminTools.worldborder

import io.oyasai.economy.OyasaiEconomyPlugin
import io.oyasai.economy.api.EconomyOperation
import io.oyasai.economy.api.EconomyResult
import io.oyasai.economy.api.OyasaiEconomyApi
import io.oyasai.economy.api.TrackedWithdrawals
import io.oyasai.economy.api.WithdrawalStatus
import io.oyasai.oyasaiAdminTools.OyasaiAdminTools
import io.oyasai.oyasaiAdminTools.commands.KakutyoCommandExecutor
import io.oyasai.oyasaiAdminTools.commands.WorldBorderCommandExecutor
import io.oyasai.oyasaiAdminTools.storage.AdminDb
import java.lang.reflect.Proxy
import java.nio.file.Path
import java.sql.DriverManager
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.bukkit.Bukkit
import org.bukkit.Server
import org.bukkit.World
import org.bukkit.WorldBorder
import org.bukkit.command.Command
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.bukkit.plugin.PluginManager
import org.bukkit.plugin.ServicesManager
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.scheduler.BukkitScheduler
import org.bukkit.scheduler.BukkitTask
import org.junit.jupiter.api.io.TempDir
import sun.misc.Unsafe

class KakutyoCommandTest {
  @TempDir lateinit var dir: Path
  private val file
    get() = dir.resolve("admintools.db").toFile()

  private val logger = Logger.getAnonymousLogger()
  private val main = Thread.currentThread()
  private val tasks = ConcurrentLinkedQueue<Runnable>()
  private val delayed = ConcurrentLinkedQueue<Runnable>()
  private var accepted = true
  private var throwOnWithdraw = false
  private var failReset = false
  private var targetOnline = true
  private val senderMessages = mutableListOf<String>()
  private val targetMessages = mutableListOf<String>()
  private val payment = CompletableFuture<EconomyResult>()
  private var debits = 0
  private var resets = 0
  private val targetId = UUID(0, 2)
  private val command =
      object : Command("kakutyo") {
        override fun execute(sender: CommandSender, label: String, args: Array<out String>) = false
      }

  private inline fun <reified T> fake(crossinline call: (String, Array<out Any?>?) -> Any?): T =
      Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args ->
        call(method.name, args)
      } as T

  private val vanilla =
      fake<WorldBorder> { method, _ ->
        check(Thread.currentThread() === main)
        if (method == "reset") {
          check(!failReset) { "world unavailable" }
          resets++
        }
        null
      }
  private val world =
      fake<World> { method, _ ->
        when (method) {
          "getName" -> "test"
          "getWorldBorder" -> vanilla
          else -> null
        }
      }

  private fun player(name: String, id: UUID, output: MutableList<String>) =
      fake<Player> { method, args ->
        check(Thread.currentThread() === main)
        when (method) {
          "getUniqueId" -> id
          "getName" -> name
          "isOnline" -> id != targetId || targetOnline
          "hasPermission" -> true
          "getWorld" -> world
          "sendMessage" -> {
            output += args!!.first() as String
            null
          }
          else -> null
        }
      }

  private val sender = player("Staff", UUID(0, 1), senderMessages)
  private val target = player("Builder", targetId, targetMessages)
  private var lookup = WithdrawalStatus.UNKNOWN
  private val economy =
      fake<TrackedWithdrawals> { method, args ->
        when (method) {
          "balance" -> 100L
          "withdrawalStatus" -> lookup
          "withdrawTracked" -> {
            check(Thread.currentThread() === main)
            check(args!!.take(3) == listOf("token", targetId, 100L))
            debits++
            check(!throwOnWithdraw) { "provider disconnected" }
            EconomyOperation(accepted, payment)
          }
          else -> error("Unexpected economy operation $method")
        }
      }
  private var provider: OyasaiEconomyApi = economy
  private val services =
      fake<ServicesManager> { method, _ -> if (method == "load") provider else null }
  private val pluginManager =
      fake<PluginManager> { method, _ ->
        check(method == "callEvent" && Thread.currentThread() === main)
        null
      }
  private val scheduler =
      fake<BukkitScheduler> { method, args ->
        if (method == "runTask") tasks.add(args!![1] as Runnable)
        if (method == "runTaskLater") delayed.add(args!![1] as Runnable)
        fake<BukkitTask> { _, _ -> null }
      }
  private val server =
      fake<Server> { method, args ->
        when (method) {
          "isPrimaryThread" -> Thread.currentThread() === main
          "getScheduler" -> scheduler
          "getWorlds" -> listOf(world)
          "getWorld" -> world
          "getPlayer" ->
              if (args!!.first() == sender.uniqueId) sender else target.takeIf { targetOnline }
          "getServicesManager" -> services
          "getPluginManager" -> pluginManager
          else -> null
        }
      }

  private fun runCommand() {
    assertTrue(
        KakutyoCommandExecutor.onCommand(sender, command, "kakutyo", arrayOf("Builder", "100"))
    )
  }

  private fun AdminDb.pump() {
    repeat(10) {
      flush()
      while (true) (tasks.poll() ?: break).run()
    }
  }

  private fun fixture(test: AdminDb.() -> Unit) {
    val unsafe =
        Unsafe::class.java.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
            as Unsafe
    val plugin = unsafe.allocateInstance(OyasaiAdminTools::class.java) as OyasaiAdminTools
    val bukkit = Bukkit::class.java.getDeclaredField("server").apply { isAccessible = true }
    val previous = bukkit.get(null)
    val instance =
        OyasaiAdminTools::class.java.getDeclaredField("plugin").apply { isAccessible = true }
    val previousPlugin = instance.get(null)
    fun set(type: Class<*>, name: String, value: Any) {
      type.getDeclaredField(name).apply { isAccessible = true }.set(plugin, value)
    }
    AdminDb(file, logger).use { db ->
      db.open()
      if (db.loadBorders().isEmpty()) db.saveBorder("test", WorldBorderData(0.0, 0.0, 100, 100))
      set(JavaPlugin::class.java, "server", server)
      set(JavaPlugin::class.java, "isEnabled", true)
      set(JavaPlugin::class.java, "logger", logger)
      set(JavaPlugin::class.java, "configFile", dir.resolve("config.yml").toFile())
      set(JavaPlugin::class.java, "classLoader", javaClass.classLoader)
      set(OyasaiAdminTools::class.java, "db", db)
      set(OyasaiAdminTools::class.java, "worldborderAvailable", true)
      try {
        bukkit.set(null, server)
        OyasaiAdminTools.plugin = plugin
        WorldBorderManager.enable()
        resets = 0
        db.test()
      } finally {
        WorldBorderManager.disable()
        tasks.clear()
        delayed.clear()
        bukkit.set(null, previous)
        instance.set(null, previousPlugin)
      }
    }
  }

  private fun observe(): List<Any> =
      listOf(
          senderMessages.count { "拡張成功" in it },
          targetMessages.count { "消費しました" in it },
          WorldBorderManager.getBorder("test")!!.radiusX,
          WorldBorderManager.getBorder("test")!!.inside(125.0, 0.0, false),
          resets,
      )

  private fun reloaded() =
      AdminDb(file, logger).use { db ->
        db.open()
        db.loadBorders().getValue("test").radiusX
      }

  @Test
  fun acceptedIsNotDurable() {
    fixture {
      runCommand()
      pump()
      assertEquals(1, debits)
      assertEquals(listOf(0, 0, 100, false, 0), observe())
      payment.complete(EconomyResult.Failed("rollback"))
      pump()
      assertEquals(listOf(0, 0, 100, false, 0), observe())
    }
    assertEquals(100, reloaded())
  }

  @Test
  fun failedBorderUpdateMustNotAnnounceOrApplyExpansion() {
    fixture {
      writeFeature { db ->
        db.createStatement().use {
          it.execute(
              "CREATE TRIGGER fail_border BEFORE UPDATE ON worldborder_borders BEGIN SELECT RAISE(ABORT, 'border unavailable'); END"
          )
        }
      }
      payment.complete(EconomyResult.Success(0, -100))
      runCommand()
      pump()
      assertEquals(1, debits)
      assertEquals(100, loadBorders().getValue("test").radiusX)
      assertEquals(listOf(0, 0, 100, false, 0), observe())
    }
    assertEquals(100, reloaded())
  }

  @Test
  fun durablePaymentAndBorderAreReportedOnce() {
    fixture {
      runCommand()
      pump()
      payment.complete(EconomyResult.Success(0, -100))
      pump()
      assertEquals(1, debits)
      assertEquals(listOf(1, 1, 150, true, 1), observe())
    }
    assertEquals(150, reloaded())
  }

  private val economyPath
    get() = dir.resolve("economy.db").toString()

  private fun withLedger(test: TokenLedgerFixture.() -> Unit) {
    val unsafe =
        Unsafe::class.java.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
            as Unsafe
    val plugin = unsafe.allocateInstance(OyasaiEconomyPlugin::class.java) as OyasaiEconomyPlugin
    JavaPlugin::class
        .java
        .getDeclaredField("server")
        .apply { isAccessible = true }
        .set(plugin, server)
    provider = plugin
    try {
      TokenLedgerFixture(plugin, economyPath, targetId).use {
        assertTrue(it.drain())
        it.test()
      }
    } finally {
      provider = economy
    }
  }

  private fun ledgerSnapshot(): Pair<Long, Int> =
      DriverManager.getConnection("jdbc:sqlite:$economyPath").use { db ->
        db.createStatement().use { st ->
          st.executeQuery(
                  "SELECT balance,(SELECT COUNT(*) FROM transactions WHERE reason='api_withdraw') FROM accounts WHERE currency='token'"
              )
              .use {
                assertTrue(it.next())
                it.getLong(1) to it.getInt(2)
              }
        }
      }

  private fun AdminDb.sql(statement: String) {
    writeFeature { db -> db.createStatement().use { it.execute(statement) } }
  }

  private fun AdminDb.states(): List<String> = readFeature { conn ->
    conn.createStatement().use { st ->
      st.executeQuery("SELECT state FROM expansion_orders ORDER BY rowid").use {
        buildList { while (it.next()) add(it.getString(1)) }
      }
    }
  }

  @Test
  fun realTokenDebitSurvivesBorderFailureAndOnlyBorderIsRetried() {
    lateinit var beforeRestart: List<Any>
    withLedger {
      fixture {
        sql(
            "CREATE TRIGGER deny BEFORE UPDATE ON worldborder_borders BEGIN SELECT RAISE(ABORT,'disk'); END"
        )
        runCommand()
        pump()
        assertTrue(drain())
        pump()
        beforeRestart = observe()
        sql("DROP TRIGGER deny")
      }
    }
    assertEquals(0L to 1, ledgerSnapshot())
    assertEquals(100, reloaded())
    assertEquals(listOf(0, 0, 100, false, 0), beforeRestart)
    withLedger {
      fixture {
        pump()
        assertEquals(listOf("APPLIED"), states())
        assertEquals(listOf(1, 1, 150, true, 1), observe())
      }
      fixture {
        pump()
        assertEquals(listOf(1, 1, 150, true, 0), observe())
      }
    }
    assertEquals(0L to 1, ledgerSnapshot())
    assertEquals(150, reloaded())
  }

  @Test
  fun realTokenPaymentAndBorderCommitOnceAcrossRepeatedRestarts() {
    withLedger {
      fixture {
        sql("CREATE TABLE updates(radius INTEGER)")
        sql(
            "CREATE TRIGGER count_updates AFTER UPDATE ON worldborder_borders BEGIN INSERT INTO updates VALUES(new.radius_x); END"
        )
        runCommand()
        pump()
        assertTrue(drain())
        pump()
        assertEquals(listOf(1, 1, 150, true, 1), observe())
      }
    }
    repeat(2) {
      assertEquals(0L to 1, ledgerSnapshot())
      assertEquals(150, reloaded())
      fixture {
        pump()
        assertEquals(listOf(1, 1, 150, true, 0), observe())
        val updates = readFeature { db ->
          db.createStatement().use { st ->
            st.executeQuery("SELECT radius FROM updates").use { rows ->
              buildList { while (rows.next()) add(rows.getInt(1)) }
            }
          }
        }
        assertEquals(listOf(150), updates)
      }
    }
  }

  @Test
  fun realTokenStorageFailureLeavesOriginalBalanceAndBorder() {
    withLedger {
      DriverManager.getConnection("jdbc:sqlite:$economyPath").use { db ->
        db.createStatement().use {
          it.execute(
              "CREATE TRIGGER deny BEFORE INSERT ON transactions BEGIN SELECT RAISE(ABORT,'disk'); END"
          )
        }
      }
      fixture {
        runCommand()
        pump()
        assertFalse(drain())
        pump()
        assertEquals(listOf("CHECK_PAYMENT"), states())
        assertEquals(listOf(0, 0, 100, false, 0), observe())
      }
    }
    assertEquals(100L to 0, ledgerSnapshot())
    withLedger {
      fixture {
        pump()
        assertEquals(listOf("REJECTED"), states())
        assertEquals(listOf(0, 0, 100, false, 0), observe())
      }
    }
    assertEquals(100, reloaded())
  }

  @Test
  fun paymentWithoutLocalReceiptIsHeldUntilTheRealLedgerIsAvailable() {
    withLedger {
      fixture {
        sql(
            "CREATE TRIGGER deny BEFORE UPDATE OF state ON expansion_orders BEGIN SELECT RAISE(ABORT,'disk'); END"
        )
        runCommand()
        pump()
        assertTrue(drain())
        pump()
        assertEquals(listOf("CHECK_PAYMENT"), states())
        assertTrue(senderMessages.last().contains("支払い済み"))
        assertEquals(listOf(0, 0, 100, false, 0), observe())
        sql("DROP TRIGGER deny")
      }
    }
    assertEquals(0L to 1, ledgerSnapshot())
    fixture {
      runCommand()
      pump()
      val order = BorderExpansionStore(this).pending().single().first
      assertEquals(targetId, order.payer)
      assertEquals(100L, order.points)
      assertTrue(senderMessages.last().contains(order.id.toString()))
      assertEquals(0, debits)
      assertEquals(100, loadBorders().getValue("test").radiusX)
    }
    withLedger {
      fixture {
        pump()
        assertEquals(listOf("APPLIED"), states())
        assertEquals(listOf(1, 1, 150, true, 1), observe())
        assertEquals(0, debits)
      }
    }
    assertEquals(0L to 1, ledgerSnapshot())
    assertEquals(150, reloaded())
  }

  @Test
  fun delayedCompletionBlocksOtherEditsAndStillAppliesOnce() {
    fixture {
      runCommand()
      runCommand()
      pump()
      delayed.remove().run()
      assertTrue(senderMessages.last().contains("確認中"))
      for (args in listOf(arrayOf("set", "300"), arrayOf("radius", "+50"), arrayOf("clear"))) {
        WorldBorderCommandExecutor.onCommand(sender, command, "wb", args)
        assertTrue(senderMessages.last().contains("再実行しないで"))
      }
      WorldBorderManager.reload()
      runCommand()
      pump()
      assertEquals(1, debits)
      assertEquals(listOf("CHECK_PAYMENT"), states())
      assertEquals(100, loadBorders().getValue("test").radiusX)
      resets = 0
      Thread { payment.complete(EconomyResult.Success(0, -100)) }
          .apply {
            start()
            join()
          }
      pump()
      assertEquals(listOf(1, 1, 150, true, 1), observe())
      assertEquals(listOf("APPLIED"), states())
    }
    assertEquals(150, reloaded())
  }

  @Test
  fun failedJournalInsertNeverWithdraws() {
    fixture {
      sql(
          "CREATE TRIGGER deny BEFORE INSERT ON expansion_orders BEGIN SELECT RAISE(ABORT,'disk'); END"
      )
      runCommand()
      pump()
      assertEquals(0, debits)
      assertTrue(states().isEmpty())
      assertEquals(listOf(0, 0, 100, false, 0), observe())
    }
  }

  @Test
  fun stopAfterJournalBeforeWithdrawalDoesNotIssuePaymentOnRestart() {
    fixture {
      runCommand()
      flush()
      assertEquals(listOf("CHECK_PAYMENT"), states())
    }
    fixture {
      runCommand()
      pump()
      assertEquals(0, debits)
      assertEquals(listOf(0, 0, 100, false, 0), observe())
    }
  }

  @Test
  fun paymentCompletingAfterShutdownCannotTouchNewSession() {
    fixture {
      runCommand()
      pump()
      assertEquals(1, debits)
    }
    fixture {
      payment.complete(EconomyResult.Success(0, -100))
      runCommand()
      pump()
      assertEquals(1, debits)
      assertEquals(listOf("CHECK_PAYMENT"), states())
      assertEquals(listOf(0, 0, 100, false, 0), observe())
    }
  }

  @Test
  fun crashAfterCommitBeforeMainThreadDoesNotReapplyOrSendStaleSuccess() {
    fixture {
      runCommand()
      pump()
      payment.complete(EconomyResult.Success(0, -100))
      repeat(3) { flush() }
      assertEquals(listOf("APPLIED"), states())
      assertEquals(listOf(0, 0, 100, false, 0), observe())
    }
    assertEquals(150, reloaded())
    fixture {
      pump()
      assertEquals(1, debits)
      assertEquals(listOf(0, 0, 150, true, 0), observe())
    }
  }

  @Test
  fun worldFailureAfterCommitIsRecoverableWithoutNewPayment() {
    fixture {
      failReset = true
      payment.complete(EconomyResult.Success(0, -100))
      runCommand()
      pump()
      assertEquals(listOf("APPLIED"), states())
      assertEquals(listOf(0, 0, 100, false, 0), observe())
      assertTrue(senderMessages.last().contains("ワールドへの反映"))
      runCommand()
      failReset = false
      WorldBorderManager.reload()
      pump()
      assertEquals(1, debits)
      assertEquals(listOf(0, 0, 150, true, 1), observe())
    }
    assertEquals(150, reloaded())
  }

  @Test
  fun immediateRefusalAndDisconnectBeforeDebitAreNotChargedAgain() {
    fixture {
      accepted = false
      runCommand()
      pump()
      assertEquals(1, debits)
      runCommand()
      targetOnline = false
      pump()
      assertEquals(1, debits)
      assertEquals(listOf("REJECTED", "REJECTED"), states())
      assertEquals(listOf(0, 0, 100, false, 0), observe())
    }
  }

  @Test
  fun exceptionalCompletionRetainsReservationAcrossReload() {
    fixture {
      runCommand()
      pump()
      payment.completeExceptionally(IllegalStateException("response lost"))
      pump()
      WorldBorderManager.reload()
      runCommand()
      pump()
      assertEquals(1, debits)
      assertEquals(listOf("CHECK_PAYMENT"), states())
    }
    assertEquals(100, reloaded())
  }

  @Test
  fun thrownWithdrawalIsNotResubmitted() {
    fixture {
      throwOnWithdraw = true
      runCommand()
      pump()
      runCommand()
      pump()
      assertEquals(1, debits)
      assertEquals(listOf("CHECK_PAYMENT"), states())
      assertEquals(listOf(0, 0, 100, false, 0), observe())
    }
  }

  @Test
  fun mismatchedSuccessIsNotProofOfPayment() {
    fixture {
      payment.complete(EconomyResult.Success(90, -10))
      runCommand()
      pump()
      assertEquals(listOf("CHECK_PAYMENT"), states())
      assertEquals(listOf(0, 0, 100, false, 0), observe())
    }
  }

  @Test
  fun aDifferentStoredBorderStopsPaymentBeforeItIsSubmitted() {
    fixture {
      sql("UPDATE worldborder_borders SET radius_z=120")
      runCommand()
      pump()
      assertEquals(0, debits)
      assertTrue(states().isEmpty())
      assertEquals(120, loadBorders().getValue("test").radiusZ)
      assertEquals(listOf(0, 0, 100, false, 0), observe())
    }
  }

  @Test
  fun sameAccountAndSameAmountUnderAnotherIdNeverProvePayment() {
    withLedger {
      fixture {
        runCommand()
        flush()
        val order = BorderExpansionStore(this).pending().single().first
        val api = provider as TrackedWithdrawals
        val otherId = UUID.randomUUID()
        assertTrue(api.withdrawTracked("token", targetId, 100, otherId).accepted)
        assertTrue(drain())
        assertEquals(
            WithdrawalStatus.ABSENT,
            api.withdrawalStatus("token", targetId, 100, order.id),
        )
      }
    }
    withLedger {
      fixture {
        pump()
        assertEquals(listOf("REJECTED"), states())
        assertEquals(listOf(0, 0, 100, false, 0), observe())
        assertFalse(WorldBorderManager.expansions.busy(sender, "test"))
      }
    }
    assertEquals(0L to 1, ledgerSnapshot())
    assertEquals(100, reloaded())
  }

  @Test
  fun untrackedProviderCannotChargeOrResolveAnOrder() {
    fixture {
      runCommand()
      flush()
    }
    provider = fake<OyasaiEconomyApi> { _, _ -> error("legacy provider should not be called") }
    fixture {
      pump()
      assertEquals(listOf("CHECK_PAYMENT"), states())
      assertEquals(listOf(0, 0, 100, false, 0), observe())
    }
  }

  @Test
  fun aNewOrderRequiresReceiptSupport() {
    provider = fake<OyasaiEconomyApi> { _, _ -> error("legacy provider should not be called") }
    fixture {
      runCommand()
      pump()
      assertTrue(senderMessages.last().contains("取引番号"))
      assertTrue(states().isEmpty())
      assertEquals(0, debits)
    }
  }

  @Test
  fun externallyChangedCenterIsNotOverwrittenOnRecovery() {
    lookup = WithdrawalStatus.COMMITTED
    fixture {
      runCommand()
      pump()
      sql("UPDATE worldborder_borders SET x=10")
      payment.complete(EconomyResult.Success(0, -100))
      pump()
      assertEquals(listOf("PAID"), states())
      assertEquals(listOf(0, 0, 100, false, 0), observe())
    }
    fixture {
      pump()
      runCommand()
      pump()
      assertEquals(1, debits)
      assertEquals(listOf("PAID"), states())
      assertEquals(WorldBorderData(10.0, 0.0, 100, 100), loadBorders().getValue("test"))
      assertEquals(listOf(0, 0, 100, false, 0), observe())
    }
  }

  @Test
  fun differentRadiiShapeAndCenterSurvivePaidRestart() {
    lookup = WithdrawalStatus.COMMITTED
    val before = WorldBorderData(1.5, -2.25, 90, 120, false)
    AdminDb(file, logger).use { db ->
      db.open()
      db.saveBorder("test", before)
      val order = BorderExpansion("test", targetId, sender.uniqueId, 200, before)
      val store = BorderExpansionStore(db)
      store.prepare(order).get()
      store.payment(order, true).get()
    }
    fixture {
      pump()
      val expected = before.copy(radiusX = 190, radiusZ = 220)
      assertEquals(expected, loadBorders().getValue("test"))
      assertEquals(expected, WorldBorderManager.getBorder("test"))
      assertEquals(0, debits)
      assertEquals(listOf("APPLIED"), states())
    }
  }
}
