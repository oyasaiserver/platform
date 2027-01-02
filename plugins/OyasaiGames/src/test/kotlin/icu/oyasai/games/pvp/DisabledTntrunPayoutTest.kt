package icu.oyasai.games.pvp

import icu.oyasai.games.Fake
import icu.oyasai.games.FakeServer
import icu.oyasai.games.fake
import icu.oyasai.games.tntrun.TntrunModule
import icu.oyasai.games.tntrun.bankHasUncertainty
import io.oyasai.economy.api.EconomyOperation
import io.oyasai.economy.api.EconomyResult
import io.oyasai.economy.api.OyasaiEconomyApi
import java.io.File
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.test.*
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.plugin.Plugin
import org.bukkit.plugin.RegisteredServiceProvider
import org.bukkit.plugin.ServicePriority
import org.bukkit.plugin.ServicesManager
import org.bukkit.scheduler.BukkitTask
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.api.parallel.Isolated

@Isolated
class DisabledTntrunPayoutTest {
  private val id = UUID.randomUUID()
  private val match = UUID.randomUUID().toString()
  private val tasks = ConcurrentLinkedQueue<Runnable>()

  private fun recover(root: File, deposit: () -> EconomyOperation): TntrunModule {
    lateinit var module: TntrunModule
    FakeServer(root).use {
      config.set("games.tntrun.enabled", false)
      val manager = fake(plugin.server.pluginManager)
      manager.answers["getPlugins"] = { emptyArray<Plugin>() }
      manager.answers["isPluginEnabled"] = { it.first() == "OyasaiEconomy" }
      val economy = Fake(OyasaiEconomyApi::class.java)
      economy.answers["deposit"] = { args ->
        assertEquals(listOf("yen", id, 20L, false), args)
        deposit()
      }
      val services = Fake(ServicesManager::class.java)
      services.answers["getRegistration"] = {
        check(it.single() == OyasaiEconomyApi::class.java)
        RegisteredServiceProvider(
            OyasaiEconomyApi::class.java,
            economy.cast<OyasaiEconomyApi>(),
            ServicePriority.Normal,
            plugin,
        )
      }
      server.answers["getServicesManager"] = { services.proxy }
      fake(plugin.server.scheduler).answers["runTask"] = {
        check(it.first() === plugin)
        tasks.add(it[1] as Runnable)
        Fake(BukkitTask::class.java).proxy
      }
      module = TntrunModule(plugin)
      module.enable()
      assertFalse(module.enabled)
      assertNotNull(module.bank)
    }
    return module
  }

  @Test
  fun `disabled module honors the key of an already paid result`(@TempDir root: File) {
    var calls = 0
    repeat(3) {
      result(root)
      val restored =
          recover(root) {
            calls++
            EconomyOperation(true, CompletableFuture.completedFuture(EconomyResult.Success(20, 20)))
          }
      assertFalse(restored.bankHasUncertainty(id))
    }
    assertEquals(1, calls)
  }

  private fun result(root: File) {
    saveYaml(
        File(root, "tntrun/results/$match.yml"),
        YamlConfiguration().apply {
          set("match", match)
          set("winner", id.toString())
          set("money", 20)
        },
    )
  }

  @Test
  fun `disabled module retries rejection then reconciles a slow deposit`(@TempDir root: File) {
    result(root)
    var calls = 0
    recover(root) {
      calls++
      EconomyOperation(false, CompletableFuture())
    }
    PayoutDatabase(root, false).use { db ->
      db.join(id)
      try {
        val restored =
            recover(root) {
              calls++
              db.deposit(id, 20)
            }
        assertTrue(restored.bankHasUncertainty(id))
        result(root)
        recover(root) {
          calls++
          error("Replayed before completion")
        }
      } finally {
        db.start()
      }
      db.drain()
      tasks.remove().run()
    }
    result(root)
    val restarted =
        recover(root) {
          calls++
          error("Replayed after completion")
        }
    assertFalse(restarted.bankHasUncertainty(id))
    assertEquals(2, calls)
    assertTrue(tasks.isEmpty())
    PayoutDatabase(root, true).use { db ->
      assertEquals(listOf(20L, 1L), listOf(db.balance(id), db.deposits()))
    }
  }

  @Test
  fun `disabled module does not reissue an interrupted deposit`(@TempDir root: File) {
    result(root)
    var calls = 0
    repeat(3) {
      val module =
          recover(root) {
            calls++
            error("Simulated disconnection")
          }
      assertTrue(module.bankHasUncertainty(id))
    }
    assertEquals(1, calls)
  }
}
