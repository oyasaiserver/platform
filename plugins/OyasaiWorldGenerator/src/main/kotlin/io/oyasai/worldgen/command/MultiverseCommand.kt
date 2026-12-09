package io.oyasai.worldgen.command

import io.oyasai.worldgen.config.OwgConfig
import io.oyasai.worldgen.config.worldGameModeValues
import io.oyasai.worldgen.portal.Portals
import io.oyasai.worldgen.world.NormalWorld
import io.oyasai.worldgen.world.NormalWorlds
import io.oyasai.worldgen.world.WorldLifecycle
import io.oyasai.worldgen.world.booleanProperties
import io.oyasai.worldgen.world.createOptions
import io.oyasai.worldgen.world.gameRule
import io.oyasai.worldgen.world.importOptions
import io.oyasai.worldgen.world.parseSpawn
import io.oyasai.worldgen.world.parseWorldOptions
import io.oyasai.worldgen.world.portalForms
import io.oyasai.worldgen.world.setProperty
import io.oyasai.worldgen.world.setRule
import io.oyasai.worldgen.world.spawnValues
import io.oyasai.worldgen.world.valuelessOptions
import io.oyasai.worldgen.world.worldProperties
import java.io.IOException
import java.util.Locale
import java.util.logging.Level
import java.util.logging.Logger
import org.bukkit.Bukkit
import org.bukkit.Difficulty
import org.bukkit.GameRules
import org.bukkit.Location
import org.bukkit.NamespacedKey
import org.bukkit.Registry
import org.bukkit.World
import org.bukkit.WorldType
import org.bukkit.command.CommandSender
import org.bukkit.configuration.InvalidConfigurationException
import org.bukkit.entity.Player
import org.bukkit.entity.SpawnCategory

internal class MultiverseCommand(
    private val registry: NormalWorlds,
    private val lifecycle: WorldLifecycle,
    private val portals: Portals?,
    private val logger: Logger,
) {
  private val commands =
      mapOf(
          "list" to "multiverse.core.list.worlds",
          "info" to "multiverse.core.info",
          "create" to "multiverse.core.create",
          "import" to "multiverse.core.import",
          "load" to "multiverse.core.load",
          "unload" to "multiverse.core.unload",
          "remove" to "multiverse.core.remove",
          "reload" to "multiverse.core.reload",
          "copysettings" to "multiverse.core.copysettings",
          "who" to "multiverse.core.list.who",
          "spawn" to "multiverse.core.spawn",
          "setspawn" to "multiverse.core.spawn.set",
          "modify" to "multiverse.core.modify",
          "entity-spawn-config" to "multiverse.core.entityspawnconfig.modify",
          "gamerule" to "multiverse.core.gamerule.set",
      )
  private val kinds = listOf("normal", "flat", "void", "nether", "the_end")
  private val importKinds = listOf("normal", "nether", "the_end")
  private val categories = SpawnCategory.entries.map { it.name.lowercase(Locale.ROOT) }
  private val booleans = listOf("true", "false")

  private fun node(sub: String, action: String?) =
      when {
        sub == "gamerule" && action.equals("list", true) -> "multiverse.core.gamerule.list"
        sub == "who" && action == null -> "multiverse.core.list.who.all"
        else -> commands[sub]
      }

  private fun permitted(sender: CommandSender, sub: String): Boolean =
      when (sub) {
        "spawn" -> Bukkit.getOnlinePlayers().any { canSpawn(sender, it) }
        "gamerule" ->
            sender.hasPermission("multiverse.core.gamerule.set") ||
                sender.hasPermission("multiverse.core.gamerule.list")
        "who" ->
            sender.hasPermission("multiverse.core.list.who") ||
                sender.hasPermission("multiverse.core.list.who.all")
        else -> commands[sub]?.let(sender::hasPermission) == true
      }

  private fun canSpawn(sender: CommandSender, player: Player): Boolean {
    val scope = if (sender == player) "self" else "other"
    val base = "multiverse.core.spawn.$scope"
    return sender.hasPermission("$base.${player.world.name}") || sender.hasPermission(base)
  }

  fun suggest(sender: CommandSender, name: String, args: Array<String>): Collection<String> {
    val height = lifecycle.configSnapshot()
    val entries = registry.entries()
    val loaded = entries.filter {
      !it.hidden && Bukkit.getWorld(it.name)?.let(registry::entry) != null
    }
    val loadedNames =
        loaded.flatMap { entry ->
          listOf(entry.name, entry.alias).filter(String::isNotEmpty).map { it to entry.name }
        } + height.worlds.keys.filter { Bukkit.getWorld(it) != null }.map { it to it }
    val choices =
        if (name.equals("mvtp", true)) {
          when (args.size) {
            0,
            1 ->
                Bukkit.getOnlinePlayers()
                    .filter {
                      it != sender &&
                          loadedNames.any { (_, world) ->
                            sender.hasPermission("multiverse.teleport.other.w.$world")
                          }
                    }
                    .map { it.name } +
                    loadedNames
                        .filter { (_, world) ->
                          sender.hasPermission("multiverse.teleport.self.w.$world")
                        }
                        .map { it.first }
            2 ->
                if (Bukkit.getPlayerExact(args[0]) != null)
                    loadedNames
                        .filter { (_, world) ->
                          sender.hasPermission("multiverse.teleport.other.w.$world")
                        }
                        .map { it.first }
                else emptyList()
            else -> emptyList()
          }
        } else {
          val sub = args.firstOrNull()?.lowercase(Locale.ROOT).orEmpty()
          if (args.size <= 1) commands.keys.filter { permitted(sender, it) }
          else if (!permitted(sender, sub)) emptyList()
          else
              when (sub) {
                "info" ->
                    if (args.size == 2) registry.entries().map { it.name } + height.worlds.keys
                    else emptyList()
                "load" ->
                    if (args.size == 2)
                        registry
                            .entries()
                            .filter { Bukkit.getWorld(it.name) == null }
                            .map { it.name }
                    else emptyList()
                "unload",
                "remove" ->
                    if (args.size == 2)
                        entries
                            .filter { sub == "remove" || Bukkit.getWorld(it.name) != null }
                            .map { it.name }
                    else emptyList()
                "create",
                "import" ->
                    when (args.size) {
                      2 -> if (sub == "import") registry.importCandidates() else emptyList()
                      3 -> if (sub == "create") kinds else importKinds
                      else -> suggestOptions(args.drop(3), sub == "create")
                    }
                "modify" ->
                    when (args.size) {
                      2 -> entries.map { it.name }
                      3 -> listOf("set")
                      4 -> if (args[2].equals("set", true)) worldProperties else emptyList()
                      5 -> propertyValues(args[3].lowercase())
                      else -> emptyList()
                    }
                "setspawn" ->
                    when (args.size) {
                      2 -> loaded.map { it.name }
                      in 3..7 -> {
                        val player = sender as? Player
                        val world = registry.find(args[1])?.name?.let(Bukkit::getWorld)
                        if (world != null)
                            listOf(
                                (player?.location ?: world.spawnLocation)
                                    .spawnValues()[args.size - 3]
                                    .toString()
                            )
                        else emptyList()
                      }
                      else -> emptyList()
                    }
                "copysettings" ->
                    when (args.size) {
                      2 -> Bukkit.getWorlds().map { it.name }
                      3 -> entries.filter { it.name != args[1] }.map { it.name }
                      else -> emptyList()
                    }
                "spawn" ->
                    if (args.size == 2)
                        Bukkit.getOnlinePlayers().filter { canSpawn(sender, it) }.map { it.name }
                    else emptyList()
                "who" ->
                    if (args.size == 2 && sender.hasPermission("multiverse.core.list.who"))
                        loadedNames.map { it.first }
                    else emptyList()
                "entity-spawn-config" ->
                    when (args.size) {
                      2 -> listOf("modify")
                      3 ->
                          if (args[1].equals("modify", true)) registry.entries().map { it.name }
                          else emptyList()
                      4 -> if (args[1].equals("modify", true)) categories else emptyList()
                      5 -> listOf("set")
                      6 -> listOf("spawn")
                      7 -> booleans
                      else -> emptyList()
                    }
                "gamerule" -> suggestGameRule(sender, args, loadedNames.map { it.first })
                else -> emptyList()
              }
        }
    return choices.filter { it.startsWith(args.lastOrNull().orEmpty(), true) }.distinct()
  }

  private fun propertyValues(property: String): List<String> =
      when (property) {
        in booleanProperties -> booleans
        "difficulty" -> Difficulty.entries.map { it.name.lowercase() }
        "gamemode" -> worldGameModeValues
        "portal-form" -> portalForms
        "player-limit" -> listOf("-1")
        "scale" -> listOf("1.0", "8.0")
        else -> emptyList()
      }

  private fun suggestOptions(args: List<String>, create: Boolean): Collection<String> {
    val allowed = if (create) createOptions else importOptions
    val prefix = args.last()
    val prior = args.dropLast(1)
    val option = prior.lastOrNull { it.startsWith("--") }
    val choices =
        if (
            !prefix.startsWith("--") &&
                option in (allowed - valuelessOptions) &&
                (prior.lastOrNull() == option ||
                    option in setOf("--generator-settings", "--properties"))
        ) {
          when (option) {
            "--world-type" -> WorldType.entries.map { it.name.lowercase() }
            "--biome" ->
                Registry.BIOME.stream()
                    .map { it.key.toString() }
                    .toList()
                    .flatMap { listOf(it, it.removePrefix("minecraft:")) }
            "--generator" ->
                Bukkit.getPluginManager().plugins.filter { it.isEnabled }.map { it.name } +
                    listOf("OyasaiWorldGenerator:void", "OyasaiWorldGenerator:void-end")
            "--generator-settings" -> listOf("{}")
            "--seed" -> listOf("0")
            "--force-spawn-position" -> listOf("0,64,0", "0,64,0:0:0")
            "--properties" -> {
              val base =
                  prefix.substringBeforeLast(',', "").let { if (it.isEmpty()) "" else "$it," }
              val assignment = prefix.substringAfterLast(',')
              if ('=' in assignment) {
                val property = assignment.substringBefore('=')
                propertyValues(property).map { "$base$property=$it" }
              } else worldProperties.map { "$base$it=" }
            }
            else -> emptyList()
          }
        } else emptyList()
    return choices + (allowed - prior.toSet())
  }

  private fun suggestGameRule(
      sender: CommandSender,
      args: Array<String>,
      worlds: List<String>,
  ): List<String> {
    if (args.size == 2)
        return listOf("set", "list", "reset").filter {
          sender.hasPermission(checkNotNull(node("gamerule", it)))
        }
    val action = args[1].lowercase()
    if (!sender.hasPermission(checkNotNull(node("gamerule", action)))) return emptyList()
    return when {
      args.size == 3 && action == "list" -> worlds
      args.size == 3 && action in listOf("set", "reset") ->
          Registry.GAME_RULE.stream()
              .map { it.key.toString() }
              .toList()
              .flatMap { listOf(it, it.removePrefix("minecraft:")) }
      args.size == 4 && action == "set" ->
          when (gameRule(args[2])?.type) {
            Boolean::class.javaObjectType -> booleans
            Int::class.javaObjectType -> listOf("0")
            else -> emptyList()
          }
      args.size == 4 && action == "reset" || args.size == 5 && action == "set" -> worlds
      else -> emptyList()
    }
  }

  fun execute(sender: CommandSender, name: String, args: Array<out String>): Boolean {
    if (name.equals("mvtp", true)) return teleport(sender, args)
    val sub = args.firstOrNull()?.lowercase(Locale.ROOT).orEmpty()
    val node = node(sub, args.getOrNull(1))
    if (node == null) {
      sender.sendMessage("[MV] 使い方: /mv <${commands.keys.joinToString("|")}>")
      return true
    }
    if (sub != "spawn" && !sender.hasPermission(node)) {
      sender.sendMessage("[MV] 権限がありません: $node")
      return true
    }
    try {
      runCommand(sender, args, sub)
    } catch (e: IllegalArgumentException) {
      sender.sendMessage("[MV] ${e.message}")
    } catch (e: IOException) {
      logger.log(Level.WARNING, "[OWG][normal] Could not read or write registry", e)
      sender.sendMessage("[MV] 台帳を読み書きできません。ログを確認してください")
    } catch (e: InvalidConfigurationException) {
      sender.sendMessage("[MV] 台帳の YAML 形式が不正です: ${e.message}")
    }
    return true
  }

  private fun runCommand(sender: CommandSender, args: Array<out String>, sub: String): Boolean {
    when (sub) {
      "list" -> {
        if (args.size != 1) sender.sendMessage("[MV] 使い方: /mv list")
        else
            sender.sendMessage(
                "[MV] ワールド: " +
                    (registry.entries().filterNot { it.hidden }.map { it.name } +
                            lifecycle.configSnapshot().worlds.keys.map { "$it (OWG)" })
                        .joinToString(", ")
            )
      }
      "info" -> {
        if (args.size != 2) return usage(sender, "/mv info <ワールド>")
        val height = lifecycle.configSnapshot().worlds[args[1]]
        val entry = registry.find(args[1])
        sender.sendMessage(
            when {
              height != null ->
                  "[MV] ${height.name}: 高さ用、範囲=${height.heightSpec.minY}..${height.heightSpec.maxHeight - 1}、種類=${height.kind.id}、読み込み済み=${Bukkit.getWorld(height.name) != null}"
              entry != null ->
                  "[MV] ${entry.name}: 種類=${entry.kind}、環境=${entry.environment}、難易度=${entry.difficulty}、PVP=${entry.pvp}、飛行=${entry.allowFlight}、別名=${entry.alias}、モード=${entry.gameMode?.name?.lowercase() ?: "指定なし"}、自動読込=${entry.autoLoad}、縮尺=${entry.scale}、読み込み済み=${Bukkit.getWorld(entry.name) != null}"
              else -> "[MV] ワールドが見つかりません: ${args[1]}"
            }
        )
      }
      "create",
      "import" -> createOrImport(sender, args, sub == "create")
      "load",
      "unload" -> {
        if (args.size != 2) return usage(sender, "/mv $sub <ワールド>")
        if (args[1] in lifecycle.configSnapshot().configuredWorldNames) {
          sender.sendMessage("[MV] 高さ用ワールドは /owg $sub を使ってください")
          return true
        }
        val entry = registry.find(args[1])
        if (entry == null) sender.sendMessage("[MV] ワールドが見つかりません: ${args[1]}")
        else if (sub == "load")
            sender.sendMessage(
                if (registry.load(entry)) "[MV] ${entry.name} を読み込みました"
                else "[MV] ${entry.name} を読み込めませんでした。フォルダとログを確認してください"
            )
        else {
          val world = Bukkit.getWorld(entry.name)
          sender.sendMessage(
              when {
                world == null -> "[MV] ${entry.name} は読み込まれていません"
                Bukkit.unloadWorld(world, true) -> "[MV] ${entry.name} を保存してアンロードしました"
                else -> "[MV] ${entry.name} をアンロードできませんでした。プレイヤーが残っていないか確認してください"
              }
          )
        }
      }
      "setspawn" -> setSpawn(sender, args)
      "spawn" -> spawn(sender, args)
      "who" -> who(sender, args)
      "remove" -> remove(sender, args)
      "copysettings" -> copySettings(sender, args)
      "reload" -> {
        if (args.size != 1) return usage(sender, "/mv reload")
        portals?.initialize()
        registry.reload()
        sender.sendMessage("[MV] 通常ワールドとポータルの台帳を再読み込みしました")
      }
      "modify" -> modify(sender, args)
      "entity-spawn-config" -> entitySpawn(sender, args)
      "gamerule" -> gamerule(sender, args)
    }
    return true
  }

  private fun teleport(sender: CommandSender, args: Array<out String>): Boolean {
    if (args.size !in 1..2) return usage(sender, "/mvtp [プレイヤー] <ワールド>")
    val player = if (args.size == 1) sender as? Player else Bukkit.getPlayerExact(args[0])
    if (player == null) {
      sender.sendMessage("[MV] プレイヤーが見つかりません")
      return true
    }
    val height = lifecycle.configSnapshot().worlds[args.last()]
    val entry = if (height == null) registry.find(args.last()) else null
    val worldName = height?.name ?: entry?.name
    val world = worldName?.let(Bukkit::getWorld)
    if (world == null) {
      sender.sendMessage("[MV] 読み込み済みワールドが見つかりません: ${args.last()}")
      return true
    }
    val scope = if (sender == player) "self" else "other"
    val node = "multiverse.teleport.$scope.w.$worldName"
    if (!sender.hasPermission(node)) {
      sender.sendMessage("[MV] 権限がありません: $node")
      return true
    }
    if (height != null) {
      val moved = lifecycle.teleport(player, worldName)
      if (sender != player)
          sender.sendMessage(if (moved) "[MV] $worldName に移動しました" else "[MV] 移動に失敗しました")
      return true
    }
    val spawn = registry.spawn(world)
    sender.sendMessage(
        if (player.teleport(spawn)) "[MV] ${world.name} に移動しました" else "[MV] 移動に失敗しました"
    )
    return true
  }

  private fun createOrImport(sender: CommandSender, args: Array<out String>, create: Boolean) {
    val sub = if (create) "create" else "import"
    if (args.size < 3) {
      usage(
          sender,
          "/mv $sub <名前> <${if (create) kinds.joinToString("|") else "normal|nether|the_end"}> [オプション]",
      )
      return
    }
    val name = args[1]
    val kind = args[2].lowercase(Locale.ROOT)
    if (kind !in (if (create) kinds else listOf("normal", "nether", "the_end"))) {
      sender.sendMessage(
          "[MV] 種類は ${if (create) kinds.joinToString(" / ") else "normal / nether / the_end"} のどれかです"
      )
      return
    }
    if (!OwgConfig.isSafeWorldName(name) || name == "." || name == "..") {
      sender.sendMessage("[MV] 名前には英数字、_、-、. のみ使えます")
      return
    }
    if (
        lifecycle.configSnapshot().configuredWorldNames.any { it.equals(name, true) } ||
            registry.hasName(name) ||
            Bukkit.getWorld(name) != null
    ) {
      sender.sendMessage("[MV] その名前のワールドは既にあります")
      return
    }
    val key =
        runCatching { NamespacedKey.fromString("minecraft:${name.lowercase(Locale.ROOT)}") }
            .getOrNull()
    if (key == null || registry.entries().any { it.key == key } || Bukkit.getWorld(key) != null) {
      sender.sendMessage("[MV] その名前のワールドキーは既に使われているか、不正です")
      return
    }
    val folder = registry.folder(key)
    if (folder == null) {
      sender.sendMessage("[MV] 既定ワールドの保存先を確認できません")
      return
    }
    if (if (create) folder.exists() else !folder.isDirectory) {
      sender.sendMessage(if (create) "[MV] 同じワールドキーのフォルダが既にあります" else "[MV] 取り込むワールドのフォルダがありません")
      return
    }
    val environment =
        when (kind) {
          "nether" -> World.Environment.NETHER
          "the_end" -> World.Environment.THE_END
          else -> World.Environment.NORMAL
        }
    val entry = NormalWorld(name, key, environment, kind = kind)
    parseWorldOptions(entry, args.drop(3), create)
    registry.validateAlias(entry)
    if (registry.load(entry, create, registering = true)) {
      registry.store(entry)
      sender.sendMessage("[MV] $name を${if (create) "作成し" else "取り込み"}ました（$kind）")
    } else {
      sender.sendMessage("[MV] ワールドを開けませんでした。ログを確認してください")
    }
  }

  private fun modify(sender: CommandSender, args: Array<out String>) {
    if (args.size != 5 || !args[2].equals("set", true)) {
      usage(sender, "/mv modify <ワールド> set <項目> <値>")
      return
    }
    val entry = normalEntry(args[1]).copy()
    val property = args[3].lowercase(Locale.ROOT)
    entry.setProperty(property, args[4])
    if (property == "pvp") entry.gameRules = entry.gameRules - GameRules.PVP.key.toString()
    registry.validateAlias(entry)
    registry.store(entry)
    Bukkit.getWorld(entry.name)?.let { world ->
      registry.entry(world)?.let { registry.apply(it, world) }
    }
    sender.sendMessage("[MV] ${entry.name} の $property を ${args[4]} に保存しました")
  }

  private fun entitySpawn(sender: CommandSender, args: Array<out String>) {
    if (
        args.size != 7 ||
            !args[1].equals("modify", true) ||
            !args[4].equals("set", true) ||
            !args[5].equals("spawn", true)
    ) {
      usage(sender, "/mv entity-spawn-config modify <ワールド> <カテゴリ> set spawn <true|false>")
      return
    }
    val entry = normalEntry(args[2]).copy()
    val value =
        args[6].lowercase().toBooleanStrictOrNull()
            ?: throw IllegalArgumentException("true または false を指定してください")
    val category =
        SpawnCategory.entries.firstOrNull { it.name.equals(args[3], true) }
            ?: throw IllegalArgumentException("不明なカテゴリです: ${args[3]}")
    when (category) {
      SpawnCategory.MONSTER -> entry.monsterSpawn = value
      SpawnCategory.ANIMAL -> entry.animalSpawn = value
      else -> entry.spawnCategories = entry.spawnCategories + (category to value)
    }
    registry.store(entry)
    Bukkit.getWorld(entry.name)?.let { world ->
      registry.entry(world)?.let { registry.apply(it, world) }
    }
    sender.sendMessage("[MV] ${entry.name} の ${args[3]} の湧き設定を $value に保存しました")
  }

  private fun gamerule(sender: CommandSender, args: Array<out String>) {
    val action = args.getOrNull(1)?.lowercase(Locale.ROOT)
    val required =
        when (action) {
          "list" -> 2
          "reset" -> 3
          "set" -> 4
          else -> 0
        }
    if (required == 0 || args.size !in required..required + 1) {
      usage(sender, "/mv gamerule list [ワールド] | set <ルール> <値> [ワールド] | reset <ルール> [ワールド]")
      return
    }
    val worldName = args.getOrNull(required)
    val world =
        if (worldName == null)
            (sender as? Player)?.world ?: throw IllegalArgumentException("コンソールからはワールドを指定してください")
        else loadedWorld(worldName)
    if (action == "list") {
      sender.sendMessage("[MV] ${world.name} のゲームルール")
      worldRules(world).forEach { (key, value) -> sender.sendMessage("$key = $value") }
      return
    }
    val rule = gameRule(args[2]) ?: throw IllegalArgumentException("不明なゲームルールです: ${args[2]}")
    val value = if (action == "set") args[3] else null
    require(setRule(world, rule, value)) { "ゲームルール ${rule.key} に設定できない値です: $value" }
    registry.entry(world)?.let { entry ->
      registry.store(
          entry.copy(
              pvp =
                  if (rule.key == GameRules.PVP.key) world.getGameRuleValue(GameRules.PVP)
                  else entry.pvp,
              gameRules =
                  entry.gameRules +
                      (rule.key.toString() to world.getGameRuleValue(rule).toString()),
          )
      )
    }
    sender.sendMessage("[MV] ${world.name} の ${rule.key} = ${world.getGameRuleValue(rule)}")
  }

  private fun worldRules(world: World): Map<String, String> =
      world.gameRules
          .mapNotNull { name ->
            gameRule(name)?.let { it.key.toString() to world.getGameRuleValue(it).toString() }
          }
          .toMap()

  private fun normalEntry(name: String): NormalWorld =
      registry.find(name) ?: throw IllegalArgumentException("登録済みの通常ワールドが見つかりません: $name")

  private fun loadedWorld(name: String): World =
      Bukkit.getWorld(registry.find(name)?.name ?: name)
          ?: throw IllegalArgumentException("読み込み済みワールドが見つかりません: $name")

  private fun remove(sender: CommandSender, args: Array<out String>) {
    if (args.size != 2) {
      usage(sender, "/mv remove <ワールド>")
      return
    }
    require(lifecycle.configSnapshot().configuredWorldNames.none { it.equals(args[1], true) }) {
      "高さ管理ワールドは SSH で config.yml を編集して完全再起動してください"
    }
    val entry = normalEntry(args[1])
    val world = Bukkit.getWorld(entry.name)
    if (world != null) {
      require(registry.entry(world) == entry) { "読み込み済みワールドと台帳のキーまたは環境が一致しません" }
      require(Bukkit.unloadWorld(world, true)) {
        "${entry.name} をアンロードできませんでした。プレイヤーが残っていないか、既定ワールドかを確認してください"
      }
    }
    registry.remove(entry.name)
    sender.sendMessage("[MV] ${entry.name} を台帳から外しました。フォルダは保持しています。再登録は /mv import を使ってください")
  }

  private fun copySettings(sender: CommandSender, args: Array<out String>) {
    if (args.size != 3) {
      usage(sender, "/mv copysettings <コピー元> <コピー先>")
      return
    }
    val source = loadedWorld(args[1])
    val target = normalEntry(args[2])
    require(source.key != target.key) { "コピー元とコピー先に別のワールドを指定してください" }
    val rules = worldRules(source)
    val height = lifecycle.configSnapshot().worlds[source.name]
    val copied =
        registry
            .entry(source)
            ?.copy(
                name = target.name,
                key = target.key,
                environment = target.environment,
                kind = target.kind,
                generator = target.generator,
                spawn = target.spawn,
                alias = target.alias,
                gameRules = rules,
            )
            ?: target.copy(
                gameRules = rules,
                gameMode = if (height != null) height.gameMode else target.gameMode,
                allowFlight = height?.allowFlight ?: target.allowFlight,
            )
    registry.store(copied)
    Bukkit.getWorld(target.name)?.let { world ->
      registry.entry(world)?.let { registry.apply(it, world) }
    }
    sender.sendMessage("[MV] ${source.name} の設定とゲームルールを ${target.name} にコピーしました")
  }

  private fun setSpawn(sender: CommandSender, args: Array<out String>) {
    if (args.size != 1 && args.size !in 5..7) {
      usage(sender, "/mv setspawn [<ワールド> <x> <y> <z> [yaw] [pitch]]")
      return
    }
    val world: World
    val position: Location
    if (args.size == 1) {
      val player = sender as? Player ?: throw IllegalArgumentException("コンソールからはワールドと座標を指定してください")
      world = player.world
      position = player.location
    } else {
      world = loadedWorld(args[1])
      val values = parseSpawn(args.drop(2))
      position =
          Location(world, values[0], values[1], values[2], values[3].toFloat(), values[4].toFloat())
    }
    val entry = registry.entry(world) ?: throw IllegalArgumentException("登録済みの通常ワールドを指定してください")
    require(position.y >= world.minHeight && position.y < world.maxHeight) {
      "Y 座標は ${world.minHeight} 以上 ${world.maxHeight} 未満を指定してください"
    }
    require(world.setSpawnLocation(position)) { "スポーン地点を変更できませんでした" }
    val updated = entry.copy(spawn = position.spawnValues())
    registry.store(updated)
    registry.applySpawnTicket(updated, world)
    sender.sendMessage("[MV] ${entry.name} のスポーン地点を保存しました")
  }

  private fun spawn(sender: CommandSender, args: Array<out String>) {
    if (args.size !in 1..2) {
      usage(sender, "/mv spawn [プレイヤー]")
      return
    }
    val player = if (args.size == 1) sender as? Player else Bukkit.getPlayerExact(args[1])
    requireNotNull(player) { "オンラインのプレイヤーを指定してください" }
    require(canSpawn(sender, player)) {
      "権限がありません: multiverse.core.spawn.${if (sender == player) "self" else "other"}.${player.world.name}"
    }
    val world = player.world
    sender.sendMessage(
        if (player.teleport(registry.spawn(world))) "[MV] ${world.name} のスポーンへ移動しました"
        else "[MV] スポーンへ移動できませんでした"
    )
  }

  private fun who(sender: CommandSender, args: Array<out String>) {
    if (args.size !in 1..2) {
      usage(sender, "/mv who [ワールド]")
      return
    }
    val worlds =
        if (args.size == 2) listOf(loadedWorld(args[1]))
        else Bukkit.getWorlds().filter { registry.entry(it)?.hidden != true }
    worlds.forEach { world ->
      val players = world.players.filter { sender !is Player || sender.canSee(it) }
      sender.sendMessage(
          "[MV] ${world.name} (${players.size}人): ${players.joinToString(", ") { it.name }}"
      )
    }
  }

  private fun usage(sender: CommandSender, command: String): Boolean {
    sender.sendMessage("[MV] 使い方: $command")
    return true
  }
}
