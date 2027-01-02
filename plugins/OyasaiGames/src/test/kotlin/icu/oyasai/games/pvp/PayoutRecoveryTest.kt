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
import kotlin.test.*
import org.bukkit.configuration.file.YamlConfiguration
import org.junit.jupiter.api.io.TempDir

class PayoutRecoveryTest {
  private val id = UUID.randomUUID()
  private val match = UUID.randomUUID().toString()
  private val success = EconomyResult.Success(20, 20)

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
    return PvpEconomy(folder, api)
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
      val first = bank(folder) { db.deposit(id, 20) }
      try {
        submit(folder, first)
      } finally {
        db.start()
      }
      db.drain()
      assertEquals(1L, db.deposits())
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
    for (game in listOf("pvp", "bedwars", "tntrun")) {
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
  fun `known rejection or failed save is retried once`(@TempDir root: File) {
    for (game in listOf("pvp", "bedwars", "tntrun")) {
      for (accepted in listOf(false, true)) {
        val folder = File(root, "$accepted/$game")
        submit(
            folder,
            bank(folder) {
              EconomyOperation(
                  accepted,
                  CompletableFuture.completedFuture(EconomyResult.Failed("rejected")),
              )
            },
        )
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
  }
}
