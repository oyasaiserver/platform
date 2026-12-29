package icu.oyasai.games.bedwars

import icu.oyasai.games.OyasaiGamesPlugin
import io.papermc.paper.plugin.configuration.PluginMeta
import java.io.File
import java.lang.reflect.Proxy
import java.util.UUID
import java.util.logging.Logger
import kotlin.test.*
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.*
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.command.Command
import org.bukkit.command.CommandSender
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import org.bukkit.event.Event
import org.bukkit.event.block.Action
import org.bukkit.event.block.BlockBurnEvent
import org.bukkit.event.player.PlayerCommandPreprocessEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerTeleportEvent
import org.bukkit.inventory.*
import org.bukkit.plugin.PluginManager
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.util.Transformation
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.api.parallel.Isolated
import sun.misc.Unsafe

@Isolated
class BedWarsModuleTest {
  @TempDir lateinit var directory: File
  private lateinit var game: BedWarsModule
  private lateinit var match: BwMatch
  private lateinit var files: BedWarsFiles
  private val messages = mutableListOf<String>()

  private inline fun <reified T> proxy(crossinline call: (String, Array<out Any?>) -> Any?): T =
      Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args ->
        call(method.name, args ?: emptyArray())
      } as T

  private val world =
      proxy<World> { name, _ ->
        when (name) {
          "getName" -> "arena"
          "getNearbyEntities" -> emptyList<org.bukkit.entity.Entity>()
          else -> error("Unexpected world call: $name")
        }
      }

  private fun block(x: Int) =
      proxy<Block> { name, _ ->
        when (name) {
          "getLocation" -> Location(world, x.toDouble(), 4.0, 4.0)
          "getType" -> Material.ENDER_CHEST
          else -> null
        }
      }

  private fun player(id: Long, allowed: Boolean = true) =
      proxy<Player> { name, args ->
        when (name) {
          "getUniqueId" -> UUID(0, id)
          "getName" -> "Player$id"
          "isDead" -> false
          "hasPermission" -> allowed && args.single() == "oyasaigames.bedwars.use"
          "sendMessage" -> messages.add(args.single() as String)
          "openInventory" -> throw Opened(args.single() as Inventory)
          else -> null
        }
      }

  private fun field(name: String) =
      BedWarsModule::class.java.getDeclaredField(name).apply { isAccessible = true }

  private fun withArena(test: () -> Unit) {
    val server =
        proxy<Server> { name, args ->
          when (name) {
            "getWorld" -> world
            "getPluginManager" ->
                proxy<PluginManager> { method, _ ->
                  if (method == "getPlugin") null else error(method)
                }
            "createInventory" -> {
              assertEquals(27, args[1])
              proxy<Inventory> { method, _ ->
                when (method) {
                  "getHolder" -> args[0]
                  else -> null
                }
              }
            }
            else -> error("Unexpected server call: $name")
          }
        }
    val serverField = Bukkit::class.java.getDeclaredField("server").apply { isAccessible = true }
    val previous = serverField.get(null)
    serverField.set(null, server)
    try {
      val unsafe =
          Unsafe::class.java.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
              as Unsafe
      val plugin = unsafe.allocateInstance(OyasaiGamesPlugin::class.java) as OyasaiGamesPlugin
      fun pluginField(name: String, value: Any) {
        JavaPlugin::class
            .java
            .getDeclaredField(name)
            .apply { isAccessible = true }
            .set(plugin, value)
      }
      pluginField(
          "pluginMeta",
          proxy<PluginMeta> { name, _ ->
            when (name) {
              "getName" -> "OyasaiGames"
              "namespace",
              "getNamespace" -> "oyasaigames"
              else -> error(name)
            }
          },
      )
      pluginField("dataFolder", directory)
      pluginField("server", server)
      game = BedWarsModule(plugin)
      files = BedWarsFiles(directory, Logger.getAnonymousLogger())
      field("files").set(game, files)
      val arena = directory.resolve("arena.yml")
      arena.writeText(
          """
          name: Test
          world: arena
          pos1: 0;0;0
          pos2: 20;20;20
          lobbySpawn: 1;4;1
          specSpawn: 3;6;3
          teams:
            Red: {color: RED, maxPlayers: 2, bed: '2;3;2', spawn: '2;4;2'}
            Blue: {color: BLUE, maxPlayers: 2, bed: '18;3;18', spawn: '18;4;18'}
          spawners:
          - {location: '4;4;4', type: Emerald, team: Red, maxSpawnedResources: 0}
          - {location: '14;4;14', type: emerald, team: Blue}
          """
              .trimIndent()
      )
      match = BwMatch(BwArena.load(arena), directory)
      @Suppress("UNCHECKED_CAST")
      (field("matches").get(game) as MutableMap<String, BwMatch>)[match.config.name] = match
      test()
    } finally {
      serverField.set(null, previous)
    }
  }

  @Test
  fun `both emeralds advance even when one is full and only one announcement is due`() = withArena {
    val generators = field("generators").get(game) as BedWarsGenerators
    val labels = mutableMapOf<Int, String>()
    val transforms = mutableMapOf<Int, Transformation>()
    for (i in match.config.generators.indices) {
      match.displays[i] =
          proxy<TextDisplay> { name, args ->
            when (name) {
              "isValid" -> true
              "text" -> {
                labels[i] =
                    PlainTextComponentSerializer.plainText().serialize(args.single() as Component)
                null
              }
              else -> error(name)
            }
          }
      match.floatingDisplays[i] =
          proxy<ItemDisplay> { name, args ->
            when (name) {
              "isValid" -> true
              "setTransformation" -> {
                transforms[i] = args.single() as Transformation
                null
              }
              "setInterpolationDelay" -> assertEquals(0, args.single())
              "setInterpolationDuration" -> assertEquals(5, args.single())
              else -> error(name)
            }
          }
    }
    match.generatorNext.fill(780.0)
    match.elapsed = 719.75
    generators.generate(match)
    assertContentEquals(intArrayOf(1, 1), match.generatorTier)
    assertTrue(match.announcedTiers.isEmpty())
    val previous = transforms.getValue(0)
    match.elapsed = 720.0
    generators.generate(match)
    assertContentEquals(intArrayOf(2, 2), match.generatorTier)
    assertContentEquals(doubleArrayOf(1.5, 1.5), match.generatorLevel)
    assertContentEquals(doubleArrayOf(760.0, 760.0), match.generatorNext)
    assertEquals(setOf("emerald" to 2), match.announcedTiers)
    assertEquals("Tier II\nエメラルド\n満杯", labels[0])
    assertEquals("Tier II\nエメラルド\n残り 40 秒", labels[1])
    val current = transforms.getValue(0)
    assertEquals(current, transforms[1])
    assertNotEquals(previous.translation.y, current.translation.y)
    assertNotEquals(previous.leftRotation, current.leftRotation)
    match.elapsed = 1440.0
    match.generatorNext.fill(1500.0)
    generators.generate(match)
    assertContentEquals(intArrayOf(3, 3), match.generatorTier)
    assertContentEquals(doubleArrayOf(1470.0, 1470.0), match.generatorNext)
    assertEquals(setOf("emerald" to 2, "emerald" to 3), match.announcedTiers)
  }

  // Stop at the server boundary before the sound is played.
  private class Opened(val inventory: Inventory) : RuntimeException()

  @Suppress("UNCHECKED_CAST")
  private fun addMember(who: Player, team: String): BwMember {
    val member = BwMember(who, match, team, false)
    (field("members").get(game) as MutableMap<UUID, BwMember>)[who.uniqueId] = member
    match.members[who.uniqueId] = member
    return member
  }

  @Test
  fun `match chat allows chat aliases and broadcasts shout exactly once per participant`() =
      withArena {
        val sender = player(1)
        addMember(sender, "Red")
        addMember(player(2), "Blue")
        fun blocked(command: String) =
            PlayerCommandPreprocessEvent(sender, command, mutableSetOf())
                .also { game.command(it) }
                .isCancelled
        assertTrue(blocked("/spawn"))
        assertFalse(blocked("/bw team"))
        assertFalse(blocked("/minecraft:tell Player2 hello"))
        assertTrue(blocked("/shout hello"))
        assertEquals(List(2) { "§6[ALL] §cPlayer1§f: hello" }, messages)
      }

  @Test
  fun `arena overrides take precedence over inherited settings and defaults`() = withArena {
    val key = "friendlyfire"
    assertFalse(files.setting(match, key))
    assertTrue(files.setting(match, key, true))
    files.config.set(key, true)
    assertTrue(files.setting(match, key))
    match.config.yaml.set("constant.$key", "false")
    assertFalse(files.setting(match, key))
    match.config.yaml.set("constant.$key", "inherit")
    assertTrue(files.setting(match, key))
  }

  @Test
  fun `ender chests follow the player and match across blocks and teams`() = withArena {
    match.phase = BwPhase.RUNNING
    val first = player(1)
    val ally = player(2)
    val enemy = player(3)
    addMember(first, "Red")
    addMember(ally, "Red")
    addMember(enemy, "Blue")
    fun open(who: Player, x: Int): Inventory {
      val event =
          PlayerInteractEvent(
              who,
              Action.RIGHT_CLICK_BLOCK,
              null,
              block(x),
              BlockFace.UP,
              EquipmentSlot.HAND,
          )
      val opened = assertFailsWith<Opened> { game.interact(event) }
      assertEquals(Event.Result.DENY, event.useInteractedBlock())
      return opened.inventory
    }
    // InventoryType requires a live menu registry. Exercise the ownership check directly.
    fun allowed(who: Player, chest: Inventory) =
        isOwnEnderChest(match.members.getValue(who.uniqueId), chest)
    val own = open(first, 4)
    assertSame(own, open(first, 14))
    assertNotSame(own, open(ally, 4))
    assertNotSame(own, open(enemy, 4))
    assertTrue(allowed(first, own))
    assertFalse(allowed(ally, own))
    assertFalse(allowed(enemy, own))
    match.id = UUID.randomUUID().toString()
    assertFalse(allowed(first, own))
  }

  @Test
  fun `commands preserve permission gates list output and completion order`() = withArena {
    val bw =
        object : Command("bw") {
          override fun execute(
              sender: CommandSender,
              commandLabel: String,
              args: Array<out String>,
          ) = false
        }
    val alice = player(1)
    fun list(sender: Player): String {
      messages.clear()
      assertTrue(game.onCommand(sender, bw, "bw", arrayOf("list")))
      return messages.single()
    }
    assertEquals("BedWars は無効です。", list(alice))
    field("enabled").setBoolean(game, true)
    assertEquals("BedWars: 権限がありません", list(player(2, false)))
    assertEquals("Test: WAITING 0/4", list(alice))
    assertEquals(listOf("stats", "shop"), game.onTabComplete(alice, bw, "bw", arrayOf("s")))
    assertEquals(listOf("Test"), game.onTabComplete(alice, bw, "bw", arrayOf("join", "te")))
  }

  @Test
  fun `arena protection follows waiting settings and blocks outside pearl entry only`() =
      withArena {
        fun burn(x: Int) = BlockBurnEvent(block(x), null).also { game.burn(it) }.isCancelled
        assertFalse(burn(21))
        assertTrue(burn(20))
        files.config.set("preventArenaFromGriefing", false)
        assertFalse(burn(20))
        field("files").set(game, BedWarsFiles(directory, Logger.getAnonymousLogger()))
        assertTrue(burn(20))
        field("files").set(game, files)
        assertFalse(burn(20))
        match.phase = BwPhase.RUNNING
        assertTrue(burn(20))
        fun teleport(cause: PlayerTeleportEvent.TeleportCause) =
            PlayerTeleportEvent(player(4), block(21).location, block(4).location, cause)
                .also { game.teleport(it) }
                .isCancelled
        assertTrue(teleport(PlayerTeleportEvent.TeleportCause.ENDER_PEARL))
        assertFalse(teleport(PlayerTeleportEvent.TeleportCause.PLUGIN))
      }
}
