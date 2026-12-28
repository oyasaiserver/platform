package icu.oyasai.games.slot

import icu.oyasai.games.OyasaiGamesPlugin
import io.oyasai.economy.api.EconomyOperation
import io.oyasai.economy.api.EconomyResult
import io.oyasai.economy.api.OyasaiEconomyApi
import java.io.File
import java.lang.reflect.Proxy
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.logging.Logger
import kotlin.test.*
import org.bukkit.Bukkit
import org.bukkit.OfflinePlayer
import org.bukkit.Server
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.command.PluginCommand
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockPistonExtendEvent
import org.bukkit.event.block.BlockPistonRetractEvent
import org.bukkit.event.player.PlayerInteractEntityEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.plugin.Plugin
import org.bukkit.plugin.PluginManager
import org.bukkit.plugin.RegisteredServiceProvider
import org.bukkit.plugin.ServicePriority
import org.bukkit.plugin.ServicesManager
import org.bukkit.plugin.java.JavaPlugin
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.api.parallel.Isolated
import sun.misc.Unsafe

@Isolated
class SlotModuleTest {
  @TempDir lateinit var directory: File
  private val folder
    get() = directory.resolve("games/slot")

  private val target = UUID(0, 11)
  private val link = UUID(0, 12)
  private val entity = UUID(0, 13)
  private val world = UUID(0, 14)
  private val user = UUID(0, 15)
  private val messages = mutableListOf<String>()
  private val deposits = mutableListOf<Pair<UUID, Long>>()
  private var admin = true
  private var externalSlot = false

  private inline fun <reified T> proxy(crossinline call: (String, Array<out Any?>) -> Any?): T =
      Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args ->
        call(method.name, args ?: emptyArray())
      } as T

  private val player =
      proxy<Player> { name, args ->
        when (name) {
          "getUniqueId" -> user
          "getName" -> "Alice"
          "hasPermission" -> admin && args.first() == "oyasaigames.slot.admin"
          "sendMessage" -> messages.add(args.single() as String)
          else -> null
        }
      }

  private lateinit var command: PluginCommand

  private fun execute(vararg args: String): List<String> {
    messages.clear()
    assertTrue(command.executor.onCommand(player, command, "oslot", args))
    return messages.toList()
  }

  private fun complete(vararg args: String) =
      command.tabCompleter!!.onTabComplete(player, command, "oslot", args)

  private fun withSlot(test: SlotModule.() -> Unit) {
    // キャンセルや復旧は本物のイベントとファイルで検証し、サーバー境界だけを代替する。
    val unsafe =
        Unsafe::class.java.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
            as Unsafe
    val plugin = unsafe.allocateInstance(OyasaiGamesPlugin::class.java) as OyasaiGamesPlugin
    command =
        PluginCommand::class
            .java
            .getDeclaredConstructor(String::class.java, Plugin::class.java)
            .apply { isAccessible = true }
            .newInstance("oslot", plugin)
    val manager =
        proxy<PluginManager> { name, args ->
          if (name == "isPluginEnabled")
              args.first() == "OyasaiEconomy" || (externalSlot && args.first() == "SlotMachine")
          else null
        }
    val economy =
        proxy<OyasaiEconomyApi> { name, args ->
          when (name) {
            "deposit" -> {
              assertEquals("yen", args[0])
              deposits.add((args[1] as UUID) to (args[2] as Long))
              EconomyOperation(
                  true,
                  CompletableFuture.completedFuture<EconomyResult>(
                      EconomyResult.Success(100, args[2] as Long)
                  ),
              )
            }
            "format" -> args[1].toString()
            "balance" -> 0L
            else -> error("unexpected economy operation: $name")
          }
        }
    val services =
        proxy<ServicesManager> { name, args ->
          if (name == "getRegistration" && args.single() == OyasaiEconomyApi::class.java)
              RegisteredServiceProvider(
                  OyasaiEconomyApi::class.java,
                  economy,
                  ServicePriority.Normal,
                  plugin,
              )
          else null
        }
    val server =
        proxy<Server> { name, args ->
          when (name) {
            "getOnlinePlayers" -> emptyList<Player>()
            "getPluginManager" -> manager
            "getServicesManager" -> services
            "getPluginCommand" -> command.takeIf { args.single() == "oslot" }
            "getOfflinePlayer" ->
                proxy<OfflinePlayer> { method, _ ->
                  if (method == "getUniqueId") args.single() else null
                }
            else -> null
          }
        }
    fun setPluginField(name: String, value: Any) {
      JavaPlugin::class.java.getDeclaredField(name).apply { isAccessible = true }.set(plugin, value)
    }
    setPluginField("server", server)
    setPluginField("dataFolder", directory.resolve("games"))
    setPluginField("newConfig", YamlConfiguration())
    setPluginField("logger", Logger.getAnonymousLogger())
    val field = Bukkit::class.java.getDeclaredField("server").apply { isAccessible = true }
    val previous = field.get(null)
    field.set(null, server)
    try {
      SlotModule(plugin).test()
    } finally {
      field.set(null, previous)
    }
  }

  private fun writeMachines() {
    val machines = folder.resolve("machines").apply { mkdirs() }
    folder.resolve("config.yml").writeText("backupMachinesOnPluginUnload: true\n")
    machines
        .resolve("b.yml")
        .writeText(
            """
        machineType: ENTITY
        machineUUID: $target
        entityUID: $entity
        slotMachineName: Main Hall
        visualType: SLOTMACHINE
        pullPrice: 120
        chanceToWin: 0.25
        timesUsed: 7
        cooldown: 60
        """
                .trimIndent()
        )
    val placed =
        """
        machineType: BLOCK_LINK
        machineUUID: $link
        worldUID: $world
        blockX: 3
        blockY: 80
        blockZ: -5
        locked: true
        linkTo: $target
        slotMachineName: Main Entrance
        """
            .trimIndent()
    machines.resolve("a.yml").writeText(placed)
    machines
        .resolve("c.yml")
        .writeText(
            placed
                .replace(link.toString(), UUID(0, 20).toString())
                .replace(target.toString(), UUID(0, 21).toString())
        )
  }

  @Test
  fun `inactive module still checks permission before disclosing its state`() = withSlot {
    externalSlot = true
    enable()
    admin = false
    assertEquals(listOf("権限がありません。"), execute("reload"))
    assertEquals(emptyList(), complete(""))
    admin = true
    assertEquals(listOf("slotモジュールは無効です。"), execute("list"))
    assertFalse(folder.exists())
    externalSlot = false
    reload()
    assertTrue(folder.resolve("config.yml").isFile)
    assertEquals(listOf("/oslot list | info <台UUID/台名> | reload"), execute())
    assertEquals(listOf("reload"), complete("Re"))
    disable()
    assertEquals(listOf("slotモジュールは無効です。"), execute("list"))
  }

  @Test
  fun `list and completion omit broken links and info follows valid ones by name or UUID`() =
      withSlot {
        writeMachines()
        enable()
        assertEquals(listOf("$link: Main Entrance", "$target: Main Hall"), execute("LIST"))
        assertEquals(listOf(link.toString(), target.toString()), complete("info", ""))
        assertEquals(emptyList(), complete("INFO", ""))
        val expected =
            listOf(
                "$link: Main Hall / BLOCK_LINK / SLOTMACHINE / price=120 / chance=0.25 / timesUsed=7 / cooldown=60 / 景品=0"
            )
        assertEquals(expected, execute("INFO", "main", "entrance"))
        assertEquals(expected, execute("info", link.toString()))
        assertEquals(listOf("slot: 台UUIDまたは一意な台名を指定してください。"), execute("info", "unknown"))
      }

  @Test
  fun `bad reload keeps previous machines then valid reload replaces them and backs up original bytes`() =
      withSlot {
        writeMachines()
        enable()
        val config = folder.resolve("config.yml")
        config.writeText("broken: [\n")
        val error = execute("reload").single()
        assertTrue(error.startsWith("slot: ") && '\n' !in error)
        assertEquals(listOf(link.toString(), target.toString()), complete("info", ""))
        config.writeText("backupMachinesOnPluginUnload: true\n")
        val machine = folder.resolve("machines/b.yml")
        machine.writeText(machine.readText().replace("Main Hall", "Hall 2") + "\n# preserved\n")
        assertEquals(listOf("slotを再読み込みしました。"), execute("reload"))
        assertEquals("$target: Hall 2", execute("list").last())
        disable()
        assertContentEquals(
            machine.readBytes(),
            folder.resolve("machinesLastBackup/b.yml").readBytes(),
        )
      }

  @Test
  fun `only main hand interaction with the loaded entity is cancelled and an empty machine cannot open`() =
      withSlot {
        writeMachines()
        enable()
        fun use(id: UUID, hand: EquipmentSlot): Boolean {
          val clicked = proxy<Entity> { name, _ -> if (name == "getUniqueId") id else null }
          val event = PlayerInteractEntityEvent(player, clicked, hand)
          this.entity(event)
          return event.isCancelled
        }
        assertFalse(use(target, EquipmentSlot.HAND))
        assertFalse(use(entity, EquipmentSlot.OFF_HAND))
        assertTrue(messages.isEmpty())
        assertTrue(use(entity, EquipmentSlot.HAND))
        assertEquals(listOf("§cこの台には景品が設定されていません。"), messages)
        disable()
        assertFalse(use(entity, EquipmentSlot.HAND))
      }

  @Test
  fun `locked link blocks breaks and piston moves only in the matching world at the exact position`() =
      withSlot {
        writeMachines()
        enable()
        fun block(id: UUID, x: Int): Block = proxy { name, _ ->
          when (name) {
            "getWorld" -> proxy<World> { property, _ -> if (property == "getUID") id else null }
            "getX" -> x
            "getY" -> 80
            "getZ" -> -5
            else -> null
          }
        }
        val locked = block(world, 3)
        val adjacent = block(world, 4)
        assertFalse(BlockBreakEvent(block(UUID(0, 22), 3), player).also(::breakBlock).isCancelled)
        assertFalse(BlockBreakEvent(adjacent, player).also(::breakBlock).isCancelled)
        assertTrue(BlockBreakEvent(locked, player).also(::breakBlock).isCancelled)
        val moved = listOf(adjacent, locked)
        assertTrue(
            BlockPistonExtendEvent(adjacent, moved, BlockFace.EAST).also(::piston).isCancelled
        )
        assertTrue(
            BlockPistonRetractEvent(adjacent, moved, BlockFace.WEST).also(::pistonBack).isCancelled
        )
      }

  @Test
  fun `startup refunds paid and failed payments once but never replays uncertain phases`() =
      withSlot {
        val payments = folder.resolve("payments").apply { mkdirs() }
        folder.resolve("config.yml").writeText("")
        fun payment(index: Long, phase: String) =
            payments.resolve("${user}_${UUID(1, index)}.yml").apply {
              writeText("phase: $phase\nprice: $index\n")
            }
        val paid = payment(10, "PAID")
        val failed = payment(20, "REFUND_FAILED")
        val uncertain =
            mapOf(
                "CHARGING" to payment(30, "CHARGING"),
                "REFUNDING" to payment(40, "REFUNDING"),
                "DELIVERING" to payment(50, "DELIVERING"),
            )
        enable()
        reload()
        assertEquals(listOf(user to 10L, user to 20L), deposits.sortedBy { it.second })
        for (file in listOf(paid, failed)) assertEquals(
            "REFUNDED",
            loadSlotYaml(file).getString("phase"),
        )
        for ((phase, file) in uncertain) assertEquals(phase, loadSlotYaml(file).getString("phase"))
      }
}
