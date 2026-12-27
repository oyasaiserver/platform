package icu.oyasai.games.headhunt.command

import icu.oyasai.games.headhunt.manager.FindOutcome
import icu.oyasai.games.headhunt.manager.GameManager
import icu.oyasai.games.headhunt.manager.TeamManager
import icu.oyasai.games.headhunt.manager.TreasureFileStore
import icu.oyasai.games.headhunt.manager.TreasureManager
import icu.oyasai.games.headhunt.model.GameMode
import icu.oyasai.games.headhunt.model.TeamMode
import icu.oyasai.games.headhunt.model.Treasure
import java.io.File
import java.lang.reflect.Proxy
import java.util.UUID
import java.util.logging.Logger
import kotlin.test.*
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import org.bukkit.Bukkit
import org.bukkit.NamespacedKey
import org.bukkit.Server
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.Skull
import org.bukkit.command.Command
import org.bukkit.command.CommandSender
import org.bukkit.command.ConsoleCommandSender
import org.bukkit.entity.Player
import org.bukkit.persistence.PersistentDataContainer
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.api.parallel.Isolated

@Isolated
class HeadHuntCommandTest {
  @TempDir lateinit var directory: File
  private val logger = Logger.getAnonymousLogger().apply { useParentHandlers = false }
  private val file
    get() = directory.resolve("treasures.yml")

  private val disk
    get() = TreasureFileStore(file, logger)

  private val first = Treasure(UUID(0, 1), "arena", 1, 64, 3)
  private val second = Treasure(UUID(0, 2), "arena", 2, 64, 3)
  private val teams = TeamManager()
  private lateinit var treasures: TreasureManager
  private lateinit var game: GameManager
  private lateinit var executor: HeadHuntCommand
  private val messages = mutableListOf<String>()
  private val prefix = "§6[HeadHunt] §r"
  private val command =
      object : Command("headhunt") {
        override fun execute(sender: CommandSender, label: String, args: Array<out String>) = false
      }

  private inline fun <reified T> proxy(crossinline call: (String, Array<out Any?>) -> Any?): T =
      Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args ->
        call(method.name, args ?: emptyArray())
      } as T

  private inline fun <reified T : CommandSender> sender(
      name: String,
      permission: String,
      id: Long = 0,
  ): T =
      proxy<T> { method, args ->
        when (method) {
          "getUniqueId" -> UUID(0, id)
          "getName" -> name
          "hasPermission" -> args.single() == permission
          "sendMessage" -> {
            val message = args.single()
            if (message is String) messages.add(message)
            else if (name == "Console")
                messages.add(
                    LegacyComponentSerializer.legacySection().serialize(message as Component)
                )
          }
          else -> error(method)
        }
      }

  private val admin = sender<Player>("Alice", "headhunt.admin", 10)
  private val user = sender<Player>("bob", "headhunt.use", 11)
  private val console = sender<ConsoleCommandSender>("Console", "headhunt.admin")

  // 登録済みの頭ブロックを座標ごとに返す。検証・削除・ファイルの更新は本物のマネージャーを通す。
  private fun arena(): World =
      proxy<World> { method, args ->
        when (method) {
          "getMinHeight" -> -64
          "getMaxHeight" -> 320
          "getBlockAt" -> {
            val x = args[0] as Int
            val data =
                proxy<PersistentDataContainer> { operation, _ ->
                  when (operation) {
                    "get" -> UUID(0, x.toLong()).toString()
                    "remove" -> null
                    else -> error(operation)
                  }
                }
            val skull =
                proxy<Skull> { operation, _ ->
                  when (operation) {
                    "getPersistentDataContainer" -> data
                    "update" -> true
                    else -> error(operation)
                  }
                }
            proxy<Block> { operation, _ ->
              if (operation == "getState") skull else error(operation)
            }
          }
          else -> error(method)
        }
      }

  private fun withHunt(vararg initial: Treasure, test: () -> Unit) {
    if (initial.isNotEmpty()) assertTrue(disk.save(initial.toList()))
    val world = arena()
    treasures =
        TreasureManager(
            file,
            NamespacedKey("headhunt", "treasure_id"),
            logger,
            { if (it == "arena") world else null },
        )
    treasures.load()
    game = GameManager(treasures, teams)
    executor = HeadHuntCommand(treasures, teams, game)
    val players = listOf(admin, user)
    val server =
        proxy<Server> { method, args ->
          when (method) {
            "getConsoleSender" -> console
            "getOnlinePlayers" -> players
            "getPlayer" -> players.find { it.name == args.single() }
            "getOfflinePlayer" -> players.single { it.uniqueId == args.single() }
            else -> error(method)
          }
        }
    val field = Bukkit::class.java.getDeclaredField("server").apply { isAccessible = true }
    val original = field.get(null)
    field.set(null, server)
    try {
      test()
    } finally {
      field.set(null, original)
    }
  }

  private fun runAs(who: CommandSender, vararg args: String): List<String> {
    messages.clear()
    assertTrue(executor.onCommand(who, command, "headhunt", args))
    return messages.toList()
  }

  private fun complete(who: CommandSender, vararg args: String) =
      executor.onTabComplete(who, command, "headhunt", args)

  @Test
  fun `permissions restrict dispatch and suggestions before subcommand parsing`() = withHunt {
    val guest = sender<Player>("Guest", "", 12)
    val denied = prefix + "この操作を行う権限がありません。"
    assertEquals(denied, runAs(guest, "team", "list").single())
    assertEquals(emptyList(), complete(guest, ""))
    val adminOnly =
        listOf("setmode", "start", "reset", "stop", "list", "deleteall", "validate", "repair")
    for (sub in adminOnly) assertEquals(denied, runAs(user, sub).single())
    assertEquals(denied, runAs(user, "team", "create", "red").single())
    assertNull(teams.find("red"))
    assertEquals(listOf("team"), complete(user, ""))
    assertEquals(adminOnly + "team", complete(admin, ""))
    assertEquals(listOf("list", "info"), complete(user, "TEAM", ""))
    assertEquals(
        listOf("create", "join", "leave", "delete", "list", "info"),
        complete(admin, "team", ""),
    )
    assertEquals(listOf("individual"), complete(admin, "Start", "Team", "I"))
    assertEquals(emptyList(), complete(user, "start", "team", ""))
    assertEquals(listOf("confirm"), complete(console, "DELETEALL", "C"))
  }

  @Test
  fun `completion lowercases the prefix but preserves the case and order of names`() = withHunt {
    runAs(admin, "team", "create", "TeamA")
    runAs(admin, "team", "create", "teamB")
    assertEquals(listOf("TeamA", "teamB"), complete(user, "team", "info", ""))
    assertEquals(listOf("teamB"), complete(user, "team", "info", "T"))
    assertEquals(listOf("teamB"), complete(admin, "team", "join", "T"))
    assertEquals(emptyList(), complete(user, "team", "join", ""))
    assertEquals(listOf("Alice", "bob"), complete(admin, "team", "leave", ""))
    assertEquals(emptyList(), complete(admin, "team", "join", "TeamA", "A"))
    assertEquals(listOf("bob"), complete(admin, "team", "join", "TeamA", "B"))
  }

  @Test
  fun `teams resolve the sender or a named player and reject duplicate membership`() = withHunt {
    runAs(admin, "team", "create", "red")
    runAs(admin, "team", "create", "blue")
    runAs(admin, "team", "join", "red")
    assertEquals("red", teams.teamOf(admin.uniqueId)?.name)
    assertEquals(prefix + "このコマンドはプレイヤーのみ実行できます。", runAs(console, "team", "join", "blue").single())
    runAs(console, "team", "join", "blue", "bob")
    assertEquals(
        prefix + "bob は既にチーム blue に所属しています。",
        runAs(admin, "team", "join", "red", "bob").single(),
    )
    assertEquals(listOf(prefix + "チーム blue [1人]", "メンバー: bob"), runAs(user, "team", "info"))
    runAs(console, "team", "leave", "bob")
    assertNull(teams.teamOf(user.uniqueId))
    runAs(admin, "team", "leave")
    assertNull(teams.teamOf(admin.uniqueId))
    runAs(admin, "team", "delete", "red")
    assertNull(teams.find("red"))
  }

  @Test
  fun `team start locks changes until stop and reset preserves the running teams`() =
      withHunt(first, second) {
        runAs(admin, "setmode", "on")
        assertTrue(game.isSetModeEnabled(admin.uniqueId))
        assertEquals(prefix + "メンバーがいる参加チームが2つ以上必要です。", runAs(admin, "start", "team").single())
        for ((team, name) in listOf("red" to "Alice", "blue" to "bob")) {
          runAs(admin, "team", "create", team)
          runAs(admin, "team", "join", team, name)
        }
        assertTrue(runAs(admin, "start", "team").single().endsWith("チーム戦 (共有)] 対象: 2件 / 2チーム・2人"))
        assertFalse(game.isSetModeEnabled(admin.uniqueId))
        assertEquals(GameMode.TEAM, game.mode)
        assertEquals(TeamMode.SHARED, game.teamMode)
        for (action in listOf("create", "delete", "join", "leave")) {
          assertEquals(prefix + "イベント進行中はチーム編成を変更できません。", runAs(admin, "team", action).single())
        }
        assertEquals(
            prefix + "イベント進行中はdeleteallを実行できません。先に /headhunt stop を実行してください。",
            runAs(admin, "deleteall").single(),
        )
        assertEquals(
            prefix + "イベント進行中は修復できません。先に /headhunt stop を実行してください。",
            runAs(admin, "repair").single(),
        )
        assertIs<FindOutcome.Found>(game.onTreasureFound(user.uniqueId, first.id))
        assertIs<FindOutcome.AlreadyFoundByTeammate>(game.onTreasureFound(user.uniqueId, first.id))
        runAs(admin, "reset")
        assertIs<FindOutcome.Found>(game.onTreasureFound(user.uniqueId, first.id))
        runAs(admin, "stop")
        assertFalse(game.isRunning)
        assertEquals(0, game.activeParticipantCount)
        assertEquals(2, teams.all().size)
        runAs(admin, "start", "team", "individual")
        assertEquals(TeamMode.INDIVIDUAL, game.teamMode)
        runAs(admin, "stop")
        runAs(admin, "team", "leave")
        assertNull(teams.teamOf(admin.uniqueId))
      }

  @Test
  fun `delete confirmation belongs to one sender and saves only the retained entries once`() {
    val retained = second.copy(worldName = "absent")
    withHunt(first, retained) {
      val timeout = prefix + "確認がタイムアウトしました。もう一度 /headhunt deleteall を実行してください。"
      assertTrue(runAs(admin, "deleteall").single().contains("30秒以内"))
      assertEquals(timeout, runAs(console, "deleteall", "confirm").single())
      val other = HeadHuntCommand(treasures, teams, game)
      messages.clear()
      assertTrue(other.onCommand(admin, command, "headhunt", arrayOf("deleteall", "confirm")))
      assertEquals(timeout, messages.single())
      assertEquals(listOf(first, retained), disk.load().values.toList())
      assertEquals(2, treasures.size)
      val result = runAs(admin, "deleteall", "CONFIRM")
      assertEquals(prefix + "1件の宝HEAD情報を削除しました。", result.first())
      assertEquals(prefix + "§e1件はワールドまたはブロックを更新できず保持しました。", result[1])
      assertEquals(listOf(retained), treasures.all().toList())
      assertEquals(listOf(retained), disk.load().values.toList())
      assertEquals(
          listOf(first, retained),
          TreasureFileStore(directory.resolve("treasures.yml.bak"), logger).load().values.toList(),
      )
      assertEquals(timeout, runAs(admin, "deleteall", "confirm").single())
    }
  }

  @Test
  fun `invalid world entries block start and cap validation output at ten details`() {
    val entries = (1L..12L).map { Treasure(UUID(0, it), "absent", it.toInt(), 64, 3) }
    withHunt(*entries.toTypedArray()) {
      val issues = runAs(admin, "validate")
      assertEquals(12, issues.size)
      assertEquals("- ${first.id}: absent (1, 64, 3) - ワールドが読み込まれていません。", issues[1])
      assertEquals(prefix + "ほか2件の問題があります。", issues.last())
      val start = runAs(admin, "start", "solo")
      assertEquals(prefix + "宝HEADの登録情報に12件の問題があるため開始できません。", start.first())
      assertEquals(issues.drop(1), start.drop(1).dropLast(1))
      assertEquals(prefix + "/headhunt repair で修復してから再確認してください。", start.last())
      assertFalse(game.isRunning)
    }
  }

  @Test
  fun `repair removes invalid heights before saving and leaves the remaining head playable`() =
      withHunt(first, second.copy(y = 320)) {
        assertEquals(
            prefix + "宝HEAD情報を修復しました。PDC修復: 0件、無効定義削除: 1件",
            runAs(admin, "repair").single(),
        )
        assertEquals(listOf(first), disk.load().values.toList())
        runAs(admin, "start", "solo")
        assertEquals(GameMode.SOLO, game.mode)
        assertEquals(prefix + "既にイベントが進行中です。", runAs(admin, "start", "solo").single())
      }
}
