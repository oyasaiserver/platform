package icu.oyasai.games.pvp

import icu.oyasai.games.tntrun.RunData
import icu.oyasai.games.tntrun.deliverResult
import io.oyasai.economy.api.EconomyOperation
import io.oyasai.economy.api.EconomyResult
import io.oyasai.economy.api.OyasaiEconomyApi
import java.io.File
import java.lang.reflect.Proxy
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.TimeUnit
import kotlin.test.*
import org.bukkit.configuration.file.YamlConfiguration
import org.junit.jupiter.api.io.TempDir

class PayoutRecoveryTest {
  private val id = UUID.randomUUID()
  private val match = UUID.randomUUID().toString()
  private val success = EconomyResult.Success(20, 20)
  private val tasks = ConcurrentLinkedQueue<Runnable>()
  private val games = listOf("pvp", "bedwars", "tntrun")

  private fun bank(folder: File, deposit: () -> EconomyOperation): PvpEconomy {
    val api =
        Proxy.newProxyInstance(
            OyasaiEconomyApi::class.java.classLoader,
            arrayOf(OyasaiEconomyApi::class.java),
        ) { _, method, args ->
          check(method.name == "deposit")
          assertEquals(listOf("yen", id, 20L, false), args!!.toList())
          deposit()
        } as OyasaiEconomyApi
    return PvpEconomy(folder, api) { tasks.add(it) }
  }

  private fun submit(folder: File, bank: PvpEconomy) {
    when (folder.name) {
      "pvp" -> bank.pay(id, 20, match)
      "bedwars" -> bank.payOnce("$match:win:$id", id, 20)
      "tntrun" -> {
        val result = File(folder, "results/$match.yml")
        if (!result.exists()) {
          saveYaml(
              result,
              YamlConfiguration().apply {
                set("match", match)
                set("winner", id.toString())
                set("money", 20)
              },
          )
        }
        deliverResult(result, folder, RunData(folder), bank)
      }
      else -> error("Unknown game")
    }
  }

  private fun state(folder: File): String? {
    val y = YamlConfiguration().apply { load(File(folder, "payments.yml")) }
    val key = y.getConfigurationSection("credits")!!.getKeys(false).single()
    assertEquals(id.toString(), y.getString("credits.$key.player"))
    assertEquals(20L, y.getLong("credits.$key.amount"))
    return y.getString("credits.$key.state")
  }

  @Test fun pvpDelayedSave(@TempDir root: File) = delayedSave(File(root, "pvp"))

  @Test fun bedWarsDelayedSave(@TempDir root: File) = delayedSave(File(root, "bedwars"))

  @Test fun tntRunDelayedSave(@TempDir root: File) = delayedSave(File(root, "tntrun"))

  private fun delayedSave(folder: File) {
    folder.mkdirs()
    // Only start processing the FIFO after Games returns. Lose the completion on shutdown.
    PayoutDatabase(folder, false).use { db ->
      db.join(id)
      val first =
          bank(folder) {
            assertEquals("uncertain", state(folder))
            db.deposit(id, 20)
          }
      try {
        submit(folder, first)
      } finally {
        db.start()
      }
      db.drain()
      assertEquals(1L, db.deposits())
      tasks.clear()
    }
    PayoutDatabase(folder, true).use { db ->
      val restarted = bank(folder) { db.deposit(id, 20) }
      repeat(2) { restarted.retry() }
      submit(folder, restarted)
      db.drain()
    }
    PayoutDatabase(folder, true).use { reopened ->
      assertEquals(listOf(20L, 1L), listOf(reopened.balance(id), reopened.deposits()))
    }
    assertEquals("uncertain", state(folder))
  }

  @Test
  fun `exceptional completion remains blocked across replay`(@TempDir root: File) {
    for (game in games) {
      val folder = File(root, game)
      submit(
          folder,
          bank(folder) {
            EconomyOperation(true, CompletableFuture.failedFuture(IllegalStateException()))
          },
      )
      val restarted = bank(folder) { error("Unknown deposit replayed") }
      restarted.retry()
      submit(folder, restarted)
      assertTrue(restarted.hasUncertain(id))
    }
  }

  @Test
  fun `legacy pending may already have been deposited`(@TempDir folder: File) {
    saveYaml(
        File(folder, "payments.yml"),
        YamlConfiguration().apply {
          set("credits.$match.player", id.toString())
          set("credits.$match.amount", 20)
          set("credits.$match.state", "pending")
        },
    )
    val restarted = bank(folder) { error("Legacy payment replayed") }
    restarted.retry()
    assertTrue(restarted.hasUncertain(id))
    assertEquals("uncertain", state(folder))
  }

  @Test
  fun `reconciliation releases only the verified unpaid legacy credit`(@TempDir folder: File) {
    val file = File(folder, "payments.yml")
    fun read() = YamlConfiguration().apply { load(file) }
    val initial = YamlConfiguration()
    for (key in listOf("received", "unpaid", "unknown", "paid")) {
      initial.set("credits.$key.player", id.toString())
      initial.set("credits.$key.amount", 20)
      initial.set(
          "credits.$key.state",
          when (key) {
            "paid" -> "paid"
            "unknown" -> "uncertain"
            else -> "pending"
          },
      )
    }
    saveYaml(file, initial)
    val old = bank(folder) { error("Unverified retry") }
    old.retry()
    assertTrue(old.hasUncertain(id))
    val reviewed = read()
    assertEquals("uncertain", reviewed.getString("credits.received.state"))
    assertEquals("uncertain", reviewed.getString("credits.unpaid.state"))
    reviewed.set("credits.received.state", "paid")
    reviewed.set("credits.unpaid.state", "retryable")
    saveYaml(file, reviewed)
    var calls = 0
    repeat(2) {
      bank(folder) {
            assertEquals("uncertain", read().getString("credits.unpaid.state"))
            calls++
            EconomyOperation(true, CompletableFuture.completedFuture(success))
          }
          .retry()
    }
    assertEquals(1, calls)
    val after = read()
    assertEquals("uncertain", after.getString("credits.unknown.state"))
    for (key in listOf("received", "unpaid", "paid")) {
      assertEquals("paid", after.getString("credits.$key.state"))
      assertEquals(20L, after.getLong("credits.$key.amount"))
    }
  }

  @Test
  fun `rejection needs no completion and keeps a retryable payment`(@TempDir root: File) {
    for (game in games) {
      val folder = File(root, game)
      submit(folder, bank(folder) { EconomyOperation(false, CompletableFuture()) })
      assertEquals("retryable", state(folder))
      var deposits = 0
      val restarted =
          bank(folder) {
            deposits++
            EconomyOperation(true, CompletableFuture.completedFuture(success))
          }
      repeat(2) { restarted.retry() }
      submit(folder, restarted)
      assertEquals(1, deposits)
      assertEquals("paid", state(folder))
    }
  }

  @Test
  fun `accepted failure can follow a real commit`(@TempDir root: File) {
    for (game in games) {
      val folder = File(root, game).apply { mkdirs() }
      PayoutDatabase(folder, true).use { db ->
        db.join(id)
        db.loseCommitReply()
        lateinit var operation: EconomyOperation
        submit(folder, bank(folder) { db.deposit(id, 20).also { operation = it } })
        assertTrue(operation.accepted)
        assertIs<EconomyResult.Failed>(operation.completion.get(10, TimeUnit.SECONDS))
      }
      while (tasks.isNotEmpty()) tasks.remove().run()
      val restarted = bank(folder) { error("Lost acknowledgement replayed") }
      restarted.retry()
      submit(folder, restarted)
      assertEquals("uncertain", state(folder))
      PayoutDatabase(folder, true).use { db ->
        assertEquals(listOf(20L, 1L), listOf(db.balance(id), db.deposits()))
      }
    }
  }

  @Test
  fun `a late success is applied once on the game thread`(@TempDir root: File) {
    for (game in games) {
      val folder = File(root, game).apply { mkdirs() }
      PayoutDatabase(folder, false).use { db ->
        db.join(id)
        try {
          submit(folder, bank(folder) { db.deposit(id, 20) })
          val reloaded = bank(folder) { error("In-flight payment replayed") }
          reloaded.retry()
          submit(folder, reloaded)
          assertTrue(reloaded.hasUncertain(id))
        } finally {
          db.start()
        }
        db.drain()
        assertEquals("uncertain", state(folder))
        tasks.remove().run()
        assertEquals("paid", state(folder))
        assertTrue(tasks.isEmpty())
      }
      val restarted = bank(folder) { error("Paid twice") }
      restarted.retry()
      submit(folder, restarted)
      assertFalse(restarted.hasUncertain(id))
      PayoutDatabase(folder, true).use { db ->
        assertEquals(listOf(20L, 1L), listOf(db.balance(id), db.deposits()))
      }
    }
  }

  @Test
  fun `thrown cancelled and inconsistent deposits stay blocked`(@TempDir root: File) {
    for (game in games) {
      val folder = File(root, "throw/$game")
      assertFailsWith<IllegalStateException> { submit(folder, bank(folder) { error("provider") }) }
      val restarted = bank(folder) { error("Thrown deposit replayed") }
      restarted.retry()
      submit(folder, restarted)
      assertTrue(restarted.hasUncertain(id))
      for (cancel in listOf(true, false)) {
        val dir = File(root, "$cancel/$game")
        val future = CompletableFuture<EconomyResult>()
        submit(dir, bank(dir) { EconomyOperation(true, future) })
        if (cancel) future.cancel(false) else future.complete(EconomyResult.Success(19, 19))
        tasks.remove().run()
        bank(dir) { error("Uncertain deposit replayed") }.retry()
        assertEquals("uncertain", state(dir))
      }
    }
  }

  @Test
  fun `out of order completions reload the file and ignore superseded attempts`(
      @TempDir folder: File
  ) {
    val a = CompletableFuture<EconomyResult>()
    val b = CompletableFuture<EconomyResult>()
    bank(folder) { EconomyOperation(true, a) }.pay(id, 20, "a")
    bank(folder) { EconomyOperation(true, b) }.pay(id, 20, "b")
    val file = File(folder, "payments.yml")
    fun ledger() = YamlConfiguration().apply { load(file) }
    val current = ledger()
    current.set("credits.a.attempt", "replacement")
    saveYaml(file, current)
    b.complete(success)
    a.complete(success)
    repeat(2) { tasks.remove().run() }
    assertEquals("paid", ledger().getString("credits.b.state"))
    assertEquals("uncertain", ledger().getString("credits.a.state"))
    assertEquals("replacement", ledger().getString("credits.a.attempt"))
  }

  @Test
  fun `failure to publish a new state never authorizes a duplicate`(@TempDir folder: File) {
    val obstacle = File(folder, "payments.yml.tmp")
    val rejected = bank(folder) { EconomyOperation(false, CompletableFuture()) }
    rejected.pay(id, 20, match)
    assertTrue(obstacle.mkdir())
    assertFailsWith<java.io.IOException> {
      bank(folder) { error("Sent without a journal") }.retry()
    }
    assertEquals("retryable", state(folder))
    assertTrue(obstacle.delete())
    val done = CompletableFuture<EconomyResult>()
    bank(folder) { EconomyOperation(true, done) }.retry()
    assertTrue(obstacle.mkdir())
    done.complete(success)
    tasks.remove().run()
    assertTrue(obstacle.delete())
    bank(folder) { error("Replayed after a failed save") }.retry()
    assertEquals("uncertain", state(folder))
  }
}
