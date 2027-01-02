package icu.oyasai.games.kimodameshi

import icu.oyasai.games.OyasaiGamesPlugin
import java.io.File
import java.lang.reflect.Proxy
import java.sql.DriverManager
import java.sql.SQLException
import java.util.UUID
import java.util.logging.Logger
import kotlin.test.*
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.Server
import org.bukkit.command.CommandSender
import org.bukkit.command.ConsoleCommandSender
import org.bukkit.command.PluginCommand
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.configuration.serialization.ConfigurationSerialization
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.PlayerInventory
import org.bukkit.plugin.Plugin
import org.bukkit.plugin.PluginManager
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.scheduler.BukkitScheduler
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.api.parallel.Isolated
import sun.misc.Unsafe

@Isolated
class KimodameshiModuleTest {
  @TempDir lateinit var directory: File
  private val id = UUID(0, 11)
  private val messages = mutableListOf<String>()
  private val commands = mutableMapOf<String, PluginCommand>()
  private val nextTick = mutableListOf<Runnable>()
  private lateinit var tick: Runnable
  private var admin = false
  private val online = mutableListOf<Player>()

  private inline fun <reified T> proxy(crossinline call: (String, Array<out Any?>) -> Any?): T =
      Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args ->
        call(method.name, args ?: emptyArray())
      } as T

  private fun player(name: String, uuid: UUID) =
      proxy<Player> { method, args ->
        when (method) {
          "getUniqueId" -> uuid
          "getName" -> name
          "hasPermission" -> admin && args.single() == "op"
          "isOp" -> admin
          "sendMessage" -> messages.add(args.single() as String)
          else -> null
        }
      }

  private val alice = player("Alice", id)
  private val console =
      proxy<ConsoleCommandSender> { method, args ->
        if (method == "sendMessage") messages.add(args.single() as String) else null
      }

  private fun execute(sender: CommandSender, name: String, vararg args: String): Boolean {
    messages.clear()
    val command = commands.getValue(name)
    return command.executor.onCommand(sender, command, name, args)
  }

  // Bukkit のみ代替。登録されたコマンドから操作し、別接続で保存済みの状態を読む。
  private fun withGame(test: KimodameshiModule.() -> Unit) {
    val unsafe =
        Unsafe::class.java.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
            as Unsafe
    val plugin = unsafe.allocateInstance(OyasaiGamesPlugin::class.java) as OyasaiGamesPlugin
    val constructor =
        PluginCommand::class
            .java
            .getDeclaredConstructor(String::class.java, Plugin::class.java)
            .apply { isAccessible = true }
    val manager = proxy<PluginManager> { _, _ -> null }
    val scheduler =
        proxy<BukkitScheduler> { name, args ->
          when (name) {
            "runTaskTimer" -> {
              assertEquals(1L, args[2])
              assertEquals(1L, args[3])
              tick = args[1] as Runnable
            }
            "runTaskLater" -> if (args[2] == 1L) nextTick.add(args[1] as Runnable)
            else -> error("Unexpected scheduler operation: $name")
          }
          null
        }
    val server =
        proxy<Server> { name, args ->
          when (name) {
            "getPluginCommand" ->
                commands.getOrPut(args.single() as String) {
                  constructor.newInstance(args.single(), plugin)
                }
            "getPluginManager" -> manager
            "getScheduler" -> scheduler
            "getConsoleSender" -> console
            "dispatchCommand" -> true
            "getOnlinePlayers" -> online
            "getPlayer" -> online.find { it.uniqueId == args.single() }
            "getPlayerExact" -> online.find { it.name == args.single() }
            "broadcast" -> online.size
            "getWorld" -> null
            else -> error("Unexpected server operation: $name")
          }
        }
    fun setPluginField(name: String, value: Any) {
      JavaPlugin::class.java.getDeclaredField(name).apply { isAccessible = true }.set(plugin, value)
    }
    setPluginField("server", server)
    setPluginField("dataFolder", directory)
    setPluginField("logger", Logger.getAnonymousLogger())
    commands.clear()
    nextTick.clear()
    val field = Bukkit::class.java.getDeclaredField("server").apply { isAccessible = true }
    val previous = field.get(null)
    field.set(null, server)
    try {
      val game = KimodameshiModule(plugin)
      try {
        game.enable()
        game.test()
      } finally {
        game.disable()
      }
    } finally {
      field.set(null, previous)
    }
  }

  private fun <T> db(action: KimodameshiStore.() -> T) =
      KimodameshiStore(directory.resolve("kimodameshi.db")).use(action)

  private fun runtime() = YamlConfiguration().apply { loadFromString(db { runtime()!! }) }

  private fun recovery() =
      YamlConfiguration().apply {
        loadFromString(db { recoveries().getValue(id) })
      }

  private fun seedRound(state: String = "playing", checkpointed: Boolean = true) {
    db {
      setPoints(id, 20.0)
      saveRecovery(id, "gamemode: SURVIVAL\nheld-slot: 3\n")
      saveRuntime(
          """
          state: $state
          timer: 871
          inventory-checkpointed: $checkpointed
          participants: ['$id']
          team:
            $id: runner
          discovery:
            $id: 1.5
          kills:
            $id: 3
        """
              .trimIndent()
      )
    }
  }

  @Test
  fun `command gates run before argument parsing and failed startup reopens reservations`() =
      withGame {
        for (name in
            listOf(
                "startgame",
                "givemission",
                "setteam",
                "clearteams",
                "eventstats",
                "editpoints",
                "stopgame",
                "recovergameplayer",
            )) {
          assertTrue(execute(alice, name))
          assertEquals(
              "§cYou don't have the required permission to use this command",
              messages.single(),
          )
        }
        for (name in listOf("joingame", "leavegame", "points")) {
          assertTrue(execute(console, name))
          assertEquals("§cThis command can only be used by players", messages.single())
        }
        assertTrue(execute(alice, "checkmission"))
        assertEquals("§cThis command can only be used by the console", messages.single())
        assertFalse(execute(console, "checkmission", "0", "NaN", "0", "map"))
        assertFalse(execute(alice, "joingame"))
        admin = true
        assertTrue(execute(alice, "startgame"))
        assertEquals("§c[開始失敗] ゲームワールド 'flat' が見つかりません。", messages.single())
        assertEquals("waiting", runtime().getString("state"))
        assertTrue(execute(alice, "joingame", "hunter"))
        assertEquals(listOf(id.toString()), runtime().getStringList("joined.hunter"))
      }

  @Test
  fun `at capacity an existing player can switch roles but a new player must spectate`() {
    val others = (1L..9L).map { UUID(0, it).toString() }
    db { saveRuntime("joined:\n  normal: [${others.joinToString()}]\n") }
    withGame {
      assertTrue(execute(alice, "joingame", "normal"))
      assertEquals(others + id.toString(), runtime().getStringList("joined.normal"))
      assertTrue(execute(alice, "joingame", "HuNtEr"))
      assertEquals(others, runtime().getStringList("joined.normal"))
      assertEquals(listOf(id.toString()), runtime().getStringList("joined.hunter"))
      val extra = UUID(0, 12)
      val bob = player("Bob", extra)
      assertTrue(execute(bob, "joingame", "hunter"))
      assertEquals(listOf(extra.toString()), runtime().getStringList("joined.spectator"))
      assertTrue(execute(bob, "leavegame"))
      assertTrue(runtime().getStringList("joined.spectator").isEmpty())
    }
    withGame {
      assertTrue(execute(alice, "leavegame"))
      assertTrue(runtime().getStringList("joined.hunter").isEmpty())
      assertEquals(others, runtime().getStringList("joined.normal"))
    }
  }

  @Test
  fun `exact names win over prefixes and invalid edits leave persisted scores intact`() = withGame {
    online.add(alice)
    online.add(player("Alice2", UUID(0, 12)))
    admin = true
    assertTrue(execute(alice, "editpoints", "add", "al", "event", "5"))
    assertEquals(
        "§cThere are several players online whose names start with 'al'",
        messages.single(),
    )
    assertEquals(0.0, db { points(id) })
    assertTrue(execute(alice, "editpoints", "set", "Alice", "event", "7.5"))
    assertTrue(execute(alice, "editpoints", "remove", "Alice", "event", "2"))
    assertFalse(execute(alice, "editpoints", "add", "Alice", "event", "Infinity"))
    assertEquals(5.5, db { points(id) })
    assertTrue(execute(alice, "editpoints", "add", "Alice", "kill", "3"))
    assertEquals(3.0, runtime().getDouble("kills.$id"))
    assertTrue(execute(alice, "points"))
    assertEquals(
        listOf(
            "§e=== Alice のポイント情報 ===",
            "§b発見ポイント (現在のゲーム): 0",
            "§cキルポイント (現在のゲーム): 3",
            "§6イベント累計ポイント: 5.5",
        ),
        messages,
    )
  }

  @Test
  fun `an uncheckpointed round queues recovery instead of accepting a new reservation`() {
    seedRound(checkpointed = false)
    withGame {
      assertFalse(active())
      assertTrue(recovery().getBoolean("pending"))
      assertEquals(0, recovery().getInt("earned", -1))
      assertTrue(execute(alice, "joingame", "normal"))
      assertEquals("§c前回ゲームの復元処理が完了していません。再接続するか管理者に連絡してください。", messages.single())
      assertEquals("waiting", runtime().getString("state"))
      assertTrue(runtime().getStringList("joined.normal").isEmpty())
    }
  }

  @Test
  fun `last runner is recorded as spectator before the next tick settles points once`() {
    seedRound()
    withGame {
      assertTrue(active())
      onQuit(PlayerQuitEvent(alice, Component.empty(), PlayerQuitEvent.QuitReason.DISCONNECTED))
      assertEquals("spectator", runtime().getString("team.$id"))
      assertEquals("playing", runtime().getString("state"))
      assertEquals(20.0, db { points(id) })
      assertFalse(recovery().getBoolean("pending"))
      nextTick.single().run()
      assertFalse(active())
      assertEquals("waiting", runtime().getString("state"))
      assertTrue(runtime().getStringList("participants").isEmpty())
      assertFalse(runtime().contains("discovery.$id"))
      assertFalse(runtime().contains("kills.$id"))
      assertEquals(24.5, db { points(id) })
      assertTrue(recovery().getBoolean("pending"))
      assertEquals(4.5, recovery().getDouble("earned"))
      assertEquals(9.0, recovery().getDouble("reward"))
    }
    withGame {
      admin = true
      assertTrue(execute(alice, "stopgame"))
      assertEquals("§c現在ゲームは進行していません。", messages.single())
      assertEquals(24.5, db { points(id) })
      assertEquals(9.0, recovery().getDouble("reward"))
    }
  }

  @Test
  fun `disable saves the current round and suppresses queued elimination after closing SQLite`() {
    seedRound("grace")
    withGame {
      repeat(19) { tick.run() }
      assertEquals("grace", runtime().getString("state"))
      tick.run()
      assertEquals("playing", runtime().getString("state"))
      assertEquals(870, runtime().getInt("timer"))
      onQuit(PlayerQuitEvent(alice, Component.empty(), PlayerQuitEvent.QuitReason.DISCONNECTED))
      discovery[id] = 8.0
    }
    nextTick.single().run()
    assertEquals(8.0, runtime().getDouble("discovery.$id"))
    assertEquals("playing", runtime().getString("state"))
    assertEquals(20.0, db { points(id) })
    withGame {
      assertTrue(active())
      assertEquals("spectator", team(alice))
      admin = true
      assertTrue(execute(alice, "stopgame"))
      assertFalse(active())
      assertEquals(31.0, db { points(id) })
      assertEquals(22.0, recovery().getDouble("reward"))
    }
  }

  private fun sql(block: java.sql.Statement.() -> Unit) {
    DriverManager.getConnection("jdbc:sqlite:${directory.resolve("kimodameshi.db")}").use { db ->
      db.createStatement().use { it.block() }
    }
  }

  private fun watchRuntime() = sql {
    execute("CREATE TABLE writes(yaml TEXT)")
    for (event in listOf("INSERT", "UPDATE")) {
      execute(
          "CREATE TRIGGER log_$event AFTER $event ON kimodameshi_runtime BEGIN INSERT INTO writes VALUES (NEW.yaml); END"
      )
    }
  }

  private fun writes(): List<String> = buildList {
    sql {
      executeQuery("SELECT yaml FROM writes ORDER BY rowid").use {
        while (it.next()) add(it.getString(1))
      }
    }
  }

  // ワールドやチェストを用意せず、準備待ちや保存障害の境界から進める。
  private fun KimodameshiModule.session() =
      KimodameshiModule::class
          .java
          .getDeclaredField("session")
          .apply { isAccessible = true }
          .get(this) as KimodameshiSession

  @Test
  fun `idle ticks and score queries never write but reservations persist immediately`() {
    withGame {
      watchRuntime()
      repeat(1200) { tick.run() }
      assertTrue(writes().isEmpty())
      assertTrue(execute(alice, "joingame", "normal"))
      assertTrue(execute(alice, "points"))
      repeat(40) { tick.run() }
      assertEquals(1, writes().size)
      assertEquals(listOf(id.toString()), runtime().getStringList("joined.normal"))
    }
    assertEquals(2, writes().size) // 停止時の最終保存
    withGame {
      repeat(40) { tick.run() }
      assertEquals(2, writes().size)
      assertEquals(listOf(id.toString()), session().joined.getValue("normal").map(UUID::toString))
    }
  }

  @Test
  fun `preparation saves only changes and checkpoints immediately before the first timer tick`() =
      withGame {
        val game = session()
        watchRuntime()
        game.state = "preparing"
        game.pending = 3
        repeat(100) { tick.run() }
        assertEquals(1, writes().size)
        assertEquals(3, runtime().getInt("preparation_pending"))
        game.pending--
        repeat(10) { tick.run() }
        assertEquals(2, writes().size)
        assertEquals(2, runtime().getInt("preparation_pending"))
        game.pending = 0
        tick.run()
        assertEquals(3, writes().size)
        assertEquals("grace", runtime().getString("state"))
        assertTrue(runtime().getBoolean("inventory-checkpointed"))
        assertEquals(900, runtime().getInt("timer"))
        repeat(9) { tick.run() }
        assertEquals(4, writes().size)
        assertEquals(899, runtime().getInt("timer"))
      }

  @Test
  fun `a failed reservation write retries the current state without losing a later edit`() =
      withGame {
        watchRuntime()
        sql {
          execute(
              "CREATE TRIGGER fail BEFORE INSERT ON kimodameshi_runtime BEGIN SELECT RAISE(ABORT,'blocked'); END"
          )
        }
        assertFailsWith<SQLException> { execute(alice, "joingame", "normal") }
        assertTrue(writes().isEmpty())
        sql { execute("DROP TRIGGER fail") }
        repeat(20) { tick.run() }
        assertEquals(listOf(id.toString()), runtime().getStringList("joined.normal"))
        assertTrue(execute(alice, "joingame", "hunter"))
        repeat(20) { tick.run() }
        assertEquals(2, writes().size)
        assertEquals(listOf(id.toString()), runtime().getStringList("joined.hunter"))
        assertTrue(runtime().getStringList("joined.normal").isEmpty())
      }

  @Test
  fun `a failed load must not replace the original runtime when the module shuts down`() {
    val broken = "state: playing\nparticipants: [broken-uuid]\n"
    db { saveRuntime(broken) }
    assertFailsWith<IllegalArgumentException> { withGame { fail("invalid runtime") } }
    assertEquals(broken, db { runtime() })
  }

  @Test
  fun `rollback of the last write leaves points and recovery untouched for one retry`() {
    seedRound()
    withGame {
      admin = true
      watchRuntime()
      sql {
        execute(
            "CREATE TRIGGER fail BEFORE UPDATE ON kimodameshi_runtime BEGIN SELECT RAISE(ABORT,'blocked'); END"
        )
      }
      try {
        assertFailsWith<SQLException> { execute(alice, "stopgame") }
      } finally {
        sql { execute("DROP TRIGGER fail") }
      }
      assertEquals(20.0, db { points(id) })
      assertFalse(recovery().getBoolean("pending"))
      assertFalse(session().recovery.getValue(id).getBoolean("pending"))
      assertTrue(active())
      assertEquals("playing", runtime().getString("state"))
      assertEquals(1.5, discovery[id])
      assertTrue(execute(alice, "stopgame"))
      assertFalse(active())
      assertEquals(1, writes().size)
      assertEquals(24.5, db { points(id) })
      assertTrue(recovery().getBoolean("pending"))
      assertEquals(4.5, recovery().getDouble("earned"))
      assertEquals(3, recovery().getInt("held-slot"))
      assertTrue(execute(alice, "stopgame"))
      assertEquals(1, writes().size)
    }
    withGame {
      assertFalse(active())
      assertTrue(execute(alice, "stopgame"))
      assertEquals(24.5, db { points(id) })
      assertEquals(4.5, recovery().getDouble("earned"))
    }
  }

  @Test
  fun `timer expiry commits waiting once and remains settled across restart`() {
    seedRound()
    withGame {
      session().timer = 0
      watchRuntime()
      repeat(80) { tick.run() }
      assertEquals(1, writes().size)
      assertEquals("waiting", runtime().getString("state"))
      assertFalse(runtime().getBoolean("inventory-checkpointed"))
      assertEquals(24.5, db { points(id) })
    }
    withGame {
      assertFalse(active())
      assertEquals(24.5, db { points(id) })
      assertEquals(9.0, recovery().getDouble("reward"))
    }
  }

  @Test
  fun `a failed preparation queues original inventory without awarding match points`() {
    seedRound()
    withGame {
      val game = session()
      game.state = "preparing"
      game.inventoryCheckpointed = false
      game.failed = true
      tick.run()
      assertEquals("waiting", runtime().getString("state"))
      assertTrue(recovery().getBoolean("pending"))
      assertEquals(0.0, recovery().getDouble("earned"))
      assertEquals(3, recovery().getInt("held-slot"))
      assertEquals(20.0, db { points(id) })
    }
    withGame {
      assertFalse(active())
      assertEquals(20.0, db { points(id) })
      assertFalse(participant(alice))
    }
  }

  class SavedItem(val fields: Map<String, Any>) : ItemStack() {
    override fun serialize() = fields
  }

  @Test
  fun `a failed player save keeps all slots for one recovery after restart and never pays twice`() {
    ConfigurationSerialization.registerClass(SavedItem::class.java)
    try {
      seedRound()
      val data = recovery()
      for (slot in listOf(0, 42)) data.set("slot.$slot", SavedItem(mapOf("slot" to slot)))
      db { saveRecovery(id, data.saveToString()) }
      withGame {
        admin = true
        execute(alice, "stopgame")
      }

      var selected = 8
      var slots = arrayOfNulls<ItemStack>(43)
      var mode = GameMode.ADVENTURE
      var saves = 0
      var kicks = 0
      val inventory =
          proxy<PlayerInventory> { method, args ->
            when (method) {
              "getSize" -> 43
              "getHeldItemSlot" -> selected
              "setHeldItemSlot" -> {
                selected = args.single() as Int
              }
              "clear" -> slots.fill(null)
              "setContents" -> {
                @Suppress("UNCHECKED_CAST") val items = args.single() as Array<ItemStack?>
                slots = items
              }
              else -> error(method)
            }
          }
      lateinit var retry: () -> Unit
      val player =
          proxy<Player> { method, args ->
            when (method) {
              "isOnline",
              "performCommand" -> true
              "getName" -> "Alice"
              "getUniqueId" -> id
              "getInventory" -> inventory
              "getGameMode" -> mode
              "setGameMode" -> {
                mode = args.single() as GameMode
              }
              "kick" -> kicks++
              "saveData" -> {
                saves++
                assertTrue(db { recoveries().containsKey(id) })
                retry()
                if (saves == 1) error("failed player save")
              }
              else -> null
            }
          }
      repeat(2) { attempt ->
        withGame {
          val game = session()
          retry = { game.finalize(player) { 20.0 } }
          retry()
          if (attempt == 1) {
            // 旧タスクが残っていても、置き換え後の退避を適用・削除しない。
            game.recovery[id] = recovery()
            retry()
            nextTick.removeAt(0).run()
            assertEquals(1, saves)
            assertTrue(db { recoveries().containsKey(id) })
          }
          retry()
          nextTick.single().run()
          assertEquals(1, nextTick.size)
          assertEquals(attempt + 1, saves)
          assertEquals(1, kicks)
          assertEquals(GameMode.SURVIVAL, mode)
          assertEquals(3, selected)
          assertEquals(43, slots.size)
          assertEquals(0, (slots[0] as SavedItem).fields["slot"])
          assertEquals(42, (slots[42] as SavedItem).fields["slot"])
          assertTrue(slots.slice(1..41).all { it == null })
          assertEquals(attempt == 0, db { recoveries().containsKey(id) })
          assertEquals(24.5, db { points(id) })
        }
      }
      withGame {
        session().finalize(player)
        assertTrue(nextTick.isEmpty())
        assertEquals(24.5, db { points(id) })
      }
    } finally {
      ConfigurationSerialization.unregisterClass(SavedItem::class.java)
    }
  }

  @Test
  fun `game inventory is saved before the round is resumable and failure aborts without points`() {
    for (success in listOf(true, false)) {
      var calls = 0
      online.clear()
      online.add(
          proxy<Player> { method, _ ->
            when (method) {
              "getUniqueId" -> id
              "isOnline" -> success
              "saveData" -> {
                calls++
                assertEquals("preparing", runtime().getString("state"))
                assertFalse(runtime().getBoolean("inventory-checkpointed"))
                if (!success) error("game inventory save failed")
              }
              else -> null
            }
          }
      )
      seedRound()
      withGame {
        val game = session()
        game.state = "preparing"
        game.teams[id] = "hunter"
        game.inventoryCheckpointed = false
        game.persistRuntime()
        tick.run()
        assertEquals(1, calls)
        assertEquals(success, active())
        assertEquals(success, runtime().getBoolean("inventory-checkpointed"))
        assertEquals(!success, recovery().getBoolean("pending"))
      }
      withGame {
        assertEquals(success, active())
        assertEquals(20.0, db { points(id) })
        assertEquals(3, recovery().getInt("held-slot"))
      }
    }
  }

  @Test
  fun `restart drops unfinished match scores but preserves the recovery and unrelated edits`() {
    val other = UUID(0, 12)
    seedRound("preparing", checkpointed = false)
    val saved = runtime()
    saved.set("kills.$other", 7.0)
    db { saveRuntime(saved.saveToString()) }
    repeat(2) {
      withGame {
        assertEquals("waiting", runtime().getString("state"))
        assertFalse(participant(alice))
        assertNull(team(alice))
        assertNull(kills[id])
        assertNull(discovery[id])
        assertEquals(7.0, kills[other])
        assertTrue(recovery().getBoolean("pending"))
        assertEquals(3, recovery().getInt("held-slot"))
        assertEquals(20.0, db { points(id) })
      }
    }
  }
}
