package io.oyasai.oyasaiAdminTools.worldborder

import io.oyasai.economy.api.EconomyOperation
import io.oyasai.economy.api.EconomyResult
import io.oyasai.economy.api.OyasaiEconomyApi
import io.oyasai.oyasaiAdminTools.OyasaiAdminTools
import io.oyasai.oyasaiAdminTools.commands.KakutyoCommandExecutor
import io.oyasai.oyasaiAdminTools.storage.AdminDb
import java.lang.reflect.Proxy
import java.nio.file.Path
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.bukkit.Bukkit
import org.bukkit.Server
import org.bukkit.World
import org.bukkit.WorldBorder
import org.bukkit.command.Command
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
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
        if (method == "reset") resets++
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
          "isOnline" -> true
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
  private val economy =
      fake<OyasaiEconomyApi> { method, args ->
        when (method) {
          "balance" -> 100L
          "withdraw" -> {
            check(Thread.currentThread() === main)
            check(args!!.take(3) == listOf("token", targetId, 100L))
            debits++
            EconomyOperation(true, payment)
          }
          else -> error("Unexpected economy operation $method")
        }
      }
  private val services =
      fake<ServicesManager> { method, _ -> if (method == "load") economy else null }
  private val scheduler =
      fake<BukkitScheduler> { method, args ->
        if (method == "runTask") tasks.add(args!![1] as Runnable)
        fake<BukkitTask> { _, _ -> null }
      }
  private val server =
      fake<Server> { method, args ->
        when (method) {
          "isPrimaryThread" -> Thread.currentThread() === main
          "getScheduler" -> scheduler
          "getWorlds" -> listOf(world)
          "getWorld" -> world
          "getPlayer" -> if (args!!.first() == sender.uniqueId) sender else target
          "getServicesManager" -> services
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
      db.saveBorder("test", WorldBorderData(0.0, 0.0, 100, 100))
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
}
