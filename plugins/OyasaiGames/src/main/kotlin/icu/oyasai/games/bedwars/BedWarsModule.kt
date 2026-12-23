package icu.oyasai.games.bedwars

import icu.oyasai.games.OyasaiGamesPlugin
import icu.oyasai.games.pvp.*
import icu.oyasai.games.wholeMoney
import java.io.File
import java.time.Duration
import java.util.UUID
import java.util.logging.Level
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import net.kyori.adventure.title.Title
import org.bukkit.*
import org.bukkit.attribute.Attribute
import org.bukkit.block.Container
import org.bukkit.block.data.type.Bed
import org.bukkit.command.*
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.*
import org.bukkit.event.*
import org.bukkit.event.block.*
import org.bukkit.event.entity.*
import org.bukkit.event.inventory.*
import org.bukkit.event.player.*
import org.bukkit.event.server.PluginEnableEvent
import org.bukkit.inventory.*
import org.bukkit.persistence.PersistentDataType
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.scheduler.BukkitTask
import org.bukkit.util.Transformation
import org.joml.AxisAngle4f
import org.joml.Vector3f

internal enum class BwPhase {
  WAITING,
  COUNTDOWN,
  RUNNING,
  ENDING,
  FAILED,
}

internal class BwMember(
    val player: Player,
    val match: BwMatch,
    var team: String,
    var spectator: Boolean,
) {
  var selectedTeam: String? = null
  var respawnAt = 0.0
  var lastRespawnSecond = -1
  var protectedUntil = 0L
  var trapImmuneUntil = 0.0
  var attacker: UUID? = null
  var attackedAt = 0L
  var deaths = 0
  var recovering = false
  var armorHidden = false
  var invisSyncTick = 0
  var lastInvisX = Double.NaN
  var lastInvisZ = Double.NaN
}

private class EnderChestHolder(val matchId: String, val owner: UUID) : InventoryHolder {
  lateinit var contents: Inventory

  override fun getInventory(): Inventory = contents
}

internal class BwMatch(val config: BwArena, folder: File) {
  var id = UUID.randomUUID().toString()
  var dirty = true
  var phase = BwPhase.WAITING
  var elapsed = 0.0
  var countdown = config.countdown.toDouble()
  var lastCountdownSecond = -1
  var waitingForTeams = false
  var ending = 0.0
  var rules = BwRules()
  var chatSession: BedWarsChatBridge.MatchChatSession? = null
  val members = linkedMapOf<UUID, BwMember>()
  val roster = linkedMapOf<UUID, String>()
  val placed = hashSetOf<String>()
  val upgrades = linkedMapOf<String, MutableMap<String, Int>>()
  val traps = linkedMapOf<String, MutableList<BedWarsShopEntry>>()
  val trapCooldownUntil = linkedMapOf<String, Double>()
  val enderChests = linkedMapOf<UUID, Inventory>()
  val gear = linkedMapOf<UUID, BwPlayerGear>()
  val entities = hashSetOf<UUID>()
  val generatorNext = DoubleArray(config.generators.size)
  val generatorLevel = DoubleArray(config.generators.size) { config.generators[it].startLevel }
  val generatorTier = IntArray(config.generators.size) { 1 }
  val generatorFull = BooleanArray(config.generators.size)
  val announcedTiers = hashSetOf<Pair<String, Int>>()
  val baseEmeraldNext = linkedMapOf<String, Double>()
  val displays = linkedMapOf<Int, TextDisplay>()
  val floatingDisplays = linkedMapOf<Int, ItemDisplay>()
  val tickets = mutableListOf<Pair<Int, Int>>()
  var specials: BedWarsSpecials? = null
  var shop: BedWarsShop? = null
  val terrain =
      PvpTerrain(
          folder,
          ArenaConfig(
              config.name,
              YamlConfiguration().also {
                it.set("mods", listOf("BlockRestore"))
                it.set("modules.blockrestore.restoreblocks", true)
                it.set("modules.blockrestore.restorecontainers", true)
              },
              Goal.TeamLives,
              emptyMap(),
              listOf(
                  Region(
                      "arena",
                      config.world,
                      listOf(
                          kotlin.math.floor(config.pos1.x).toInt(),
                          kotlin.math.floor(config.pos1.y).toInt(),
                          kotlin.math.floor(config.pos1.z).toInt(),
                          kotlin.math.floor(config.pos2.x).toInt(),
                          kotlin.math.floor(config.pos2.y).toInt(),
                          kotlin.math.floor(config.pos2.z).toInt(),
                      ),
                      "BATTLE",
                      emptySet(),
                      emptySet(),
                  )
              ),
          ),
      )
}

/** Paper API only. Persistent player/terrain/payment journals are shared with PvP. */
class BedWarsModule(private val plugin: OyasaiGamesPlugin) : Listener, TabExecutor {
  private val folder = File(plugin.dataFolder, "bedwars")
  private val store = PlayerStore(File(folder, "players"))
  private val matches = linkedMapOf<String, BwMatch>()
  private val members = linkedMapOf<UUID, BwMember>()
  private val rejoin = linkedMapOf<UUID, Triple<String, String, String>>()
  private lateinit var files: BedWarsFiles
  private var enabled = false
  private var task: BukkitTask? = null
  private var recoveryTask: BukkitTask? = null
  private var economy: PvpEconomy? = null
  private var explosion: BedWarsExplosion? = null
  private val chatPlayers = java.util.concurrent.ConcurrentHashMap.newKeySet<UUID>()
  private val chatBridge = BedWarsChatBridge(plugin)
  private val lobbyItemKey = NamespacedKey(plugin, "bedwars_lobby_item")
  private lateinit var stats: BedWarsStats
  private lateinit var display: BedWarsDisplay
  private lateinit var party: BedWarsParty
  private val shoutUntil = mutableMapOf<UUID, Long>()
  private val catalogs = linkedMapOf<String, BedWarsShopCatalog>()
  private val entityKey = NamespacedKey(plugin, "bedwars_match")
  private val ownerKey = NamespacedKey(plugin, "bedwars_owner")
  private val restoreListener =
      object : Listener {
        @EventHandler
        fun join(e: PlayerJoinEvent) {
          recover(e.player)
        }

        @EventHandler
        fun respawn(e: PlayerRespawnEvent) {
          val member = members[e.player.uniqueId]
          if (member != null && member.match.phase == BwPhase.RUNNING && enabled) {
            e.respawnLocation = member.match.config.spec.location()
          }
          Bukkit.getScheduler()
              .runTask(
                  plugin,
                  Runnable {
                    members[e.player.uniqueId]?.let { p ->
                      guarded(p.match) {
                        if (p.match.phase == BwPhase.RUNNING && enabled) {
                          if (p.spectator || (p.respawnAt > 0 && p.match.elapsed < p.respawnAt)) {
                            p.player.gameMode = GameMode.SPECTATOR
                            p.player.teleport(p.match.config.spec.location())
                            if (p.spectator) {
                              equipSpectator(p)
                              p.match.chatSession?.moveToSpectator(p.player)
                            }
                          } else if (p.respawnAt > 0) {
                            afterDeath(p)
                          } else {
                            p.player.teleport(team(p.match, p.team).spawn.location())
                            equip(p)
                          }
                        } else leave(p, false)
                      }
                    } ?: recover(e.player)
                  },
              )
        }
      }

  fun enable() {
    HandlerList.unregisterAll(restoreListener)
    plugin.server.pluginManager.registerEvents(restoreListener, plugin)
    Bukkit.getOnlinePlayers().forEach { recover(it) }
    recoveryTask?.cancel()
    recoveryTask =
        Bukkit.getScheduler()
            .runTaskTimer(
                plugin,
                Runnable {
                  members.values
                      .toList()
                      .filter { !enabled || it.match.phase == BwPhase.FAILED }
                      .forEach { p ->
                        runCatching { leave(p, false) }
                            .onFailure {
                              plugin.logger.severe(
                                  "BedWars recovery still pending (${it.javaClass.simpleName})"
                              )
                            }
                      }
                  matches.values
                      .toList()
                      .filter {
                        (!enabled || it.phase == BwPhase.FAILED) && it.members.isEmpty() && it.dirty
                      }
                      .forEach { match ->
                        val phase = match.phase
                        runCatching { reset(match) }
                            .onFailure {
                              plugin.logger.severe(
                                  "BedWars terrain recovery pending (${it.javaClass.simpleName})"
                              )
                            }
                        match.phase = if (enabled) phase else BwPhase.FAILED
                      }
                },
                20L,
                20L,
            )
    check(members.isEmpty()) { "BedWars inventory recovery is pending; cannot restart the module" }
    check(matches.values.none { it.dirty }) {
      "BedWars terrain recovery is pending; cannot restart the module"
    }
    matches.clear()
    catalogs.clear()
    economy = null
    if (!plugin.config.getBoolean("games.bedwars.enabled", false)) {
      if (folder.isDirectory && !externalEnabled()) {
        files = BedWarsFiles(folder, plugin.logger)
        files.loadArenas().forEach { config ->
          runCatching {
                val match = BwMatch(config, folder)
                match.terrain.restore()
                cleanupEntities(match)
              }
              .onFailure {
                plugin.logger.severe(
                    "BedWars disabled arena recovery pending (${it.javaClass.simpleName})"
                )
              }
        }
      }
      return
    }
    if (externalEnabled()) {
      plugin.logger.warning("External BedWars is enabled; OyasaiGames bedwars will not start")
      return
    }
    importLegacy(
        folder,
        File(plugin.dataFolder.parentFile, "BedWars"),
        File(plugin.dataFolder.parentFile, "SBA"),
        plugin.logger,
    )
    folder.mkdirs()
    files = BedWarsFiles(folder, plugin.logger)
    party =
        BedWarsParty(
            files.sba.getBoolean("party.enabled", false),
            files.sba.getInt("party.invite-expiration-time", 60),
            files.sba.getBoolean("party.leader-autojoin-autoleave", true),
        )
    stats = BedWarsStats(folder)
    stats.importLegacy(folder)
    BedWarsSettings.report(files)
    display = BedWarsDisplay(plugin, { p, name -> commandJoin(p, name) }, { p -> commandRejoin(p) })
    plugin.server.pluginManager.registerEvents(display, plugin)
    if (plugin.server.pluginManager.isPluginEnabled("OyasaiEconomy")) {
      Bukkit.getServicesManager()
          .getRegistration(io.oyasai.economy.api.OyasaiEconomyApi::class.java)
          ?.provider
          ?.let { economy = PvpEconomy(folder, it).also { bank -> bank.retry() } }
    }
    for (arena in files.loadArenas()) {
      try {
        val match = BwMatch(arena, folder)
        match.terrain.restore()
        cleanupEntities(match)
        match.dirty = false
        for (store in arena.stores) catalog(store.shop)
        matches[arena.name] = match
      } catch (e: Exception) {
        plugin.logger.warning(
            "BedWars arena could not initialize (${e.javaClass.simpleName}); recovery retained"
        )
      }
    }
    if (files.config.getBoolean("economy.enable") && rewardConfigured())
        check(economy != null) { "BedWars rewards require OyasaiEconomy" }
    plugin.server.pluginManager.registerEvents(this, plugin)
    for (name in listOf("bw", "bwparty", "shout")) plugin.getCommand(name)!!.let {
      it.setExecutor(this)
      it.tabCompleter = this
    }
    explosion =
        BedWarsExplosion(
                plugin,
                files.sba,
                { entity, player ->
                  members[player.uniqueId]?.let { victim ->
                    if (
                        !combatReady(victim) ||
                            entity.persistentDataContainer.get(
                                entityKey,
                                PersistentDataType.STRING,
                            ) != victim.match.id ||
                            victim.protectedUntil > System.currentTimeMillis()
                    )
                        return@let false
                    val ownerId =
                        entity.persistentDataContainer
                            .get(ownerKey, PersistentDataType.STRING)
                            ?.let { runCatching { UUID.fromString(it) }.getOrNull() }
                    val ownerMember = ownerId?.let { members[it] }
                    val ownerTeam =
                        ownerMember
                            ?.takeIf { it.match === victim.match }
                            ?.team
                            ?.takeIf {
                              it.isNotEmpty()
                            } ?: ownerId?.let { victim.match.roster[it] }
                    ownerTeam == null ||
                        ownerMember === victim ||
                        ownerTeam != victim.team ||
                        setting(victim.match, "friendlyfire")
                  } == true
                },
                { player -> members[player.uniqueId]?.let { combatReady(it) } == true },
            )
            .also { plugin.server.pluginManager.registerEvents(it, plugin) }
    enabled = true
    task =
        Bukkit.getScheduler()
            .runTaskTimer(
                plugin,
                Runnable {
                  matches.values.toList().forEach { match -> guarded(match) { tick(match) } }
                },
                5L,
                5L,
            )
    plugin.logger.info("BedWars loaded ${matches.size} arenas")
  }

  private fun externalEnabled() =
      plugin.server.pluginManager.plugins.any {
        it.isEnabled &&
            (it.name.equals("BedWars", true) || it.name.equals("ScreamingBedWars", true))
      }

  fun disable() {
    enabled = false
    task?.cancel()
    task = null
    matches.values.toList().forEach { match ->
      runCatching { abort(match) }
          .onFailure {
            plugin.logger.severe("BedWars shutdown recovery pending (${it.javaClass.simpleName})")
          }
    }
    members.values.toList().forEach { p ->
      if (p.player.isOnline) p.player.kick(Component.text("BedWars の持ち物復元が未完了です。再接続してください。"))
    }
    explosion?.close()
    explosion = null
    if (::display.isInitialized) display.close()
    HandlerList.unregisterAll(this)
    // Login recovery remains available while the plugin itself is running.
  }

  private fun guarded(match: BwMatch, action: () -> Unit) {
    try {
      action()
    } catch (e: Exception) {
      plugin.logger.log(
          Level.SEVERE,
          "BedWars operation failed; arena stopped and journals retained (${e.javaClass.simpleName})",
      )
      match.phase = BwPhase.FAILED
      Bukkit.getScheduler()
          .runTask(
              plugin,
              Runnable {
                runCatching { abort(match) }
                    .onFailure {
                      plugin.logger.severe("BedWars recovery deferred (${it.javaClass.simpleName})")
                    }
                match.phase = BwPhase.FAILED
              },
          )
    }
  }

  private fun recover(player: Player) {
    if (members.containsKey(player.uniqueId) || !store.pending(player)) return
    try {
      store.restore(player)
    } catch (e: Exception) {
      plugin.logger.severe(
          "BedWars player recovery failed; journal retained (${e.javaClass.simpleName})"
      )
      if (player.isOnline) player.kick(Component.text("持ち物の復元が未完了です。管理者に連絡してください。"))
    }
  }

  override fun onCommand(
      sender: CommandSender,
      command: Command,
      label: String,
      args: Array<out String>,
  ): Boolean {
    if (!enabled) {
      sender.sendMessage("BedWars は無効です。")
      return true
    }
    try {
      check(sender.hasPermission("oyasaigames.bedwars.use")) { "権限がありません" }
      if (command.name == "bwparty") {
        partyCommand(sender as? Player ?: error("プレイヤー専用です"), args)
        return true
      }
      if (command.name == "shout") {
        shout(sender as? Player ?: error("プレイヤー専用です"), args.joinToString(" "))
        return true
      }
      when (args.firstOrNull()?.lowercase()) {
        "list" ->
            matches.values.forEach {
              sender.sendMessage(
                  "${it.config.name}: ${it.phase} ${it.members.size}/${it.config.maxPlayers}"
              )
            }
        "stats" -> {
          val player = sender as? Player ?: error("プレイヤー専用です")
          sender.sendMessage(stats.get(player.uniqueId).toString())
        }
        "leaderboard" ->
            stats.leaderboard(BedWarsStat.SCORE, 10).forEachIndexed { index, row ->
              sender.sendMessage("${index + 1}. ${row.name}: ${row.value}")
            }
        else -> {
          val player = sender as? Player ?: error("プレイヤー専用です")
          when (args.firstOrNull()?.lowercase()) {
            "join" ->
                if (args.size > 1) commandJoin(player, args[1])
                else display.openModes(player, views())
            "leave" -> commandLeave(player)
            "rejoin" -> commandRejoin(player)
            "gui" ->
                if (args.size > 1) display.openMode(player, args[1], views())
                else display.openModes(player, views())
            "shop" -> openShop(player, false)
            "upgrades" -> openShop(player, true)
            "team" -> {
              val p = members[player.uniqueId] ?: error("試合に参加してください")
              check(!p.spectator && p.match.phase in setOf(BwPhase.WAITING, BwPhase.COUNTDOWN)) {
                "試合開始後はチームを変更できません"
              }
              if (args.size > 1) selectLobbyTeam(p, args[1]) else openTeamSelector(p)
            }
            else -> {
              player.sendMessage(
                  "/bw join <arena> | team [name] | leave | rejoin | list | stats | leaderboard"
              )
              display.openModes(player, views())
            }
          }
        }
      }
    } catch (e: Exception) {
      sender.sendMessage("BedWars: ${e.message ?: e.javaClass.simpleName}")
    }
    return true
  }

  override fun onTabComplete(
      sender: CommandSender,
      command: Command,
      alias: String,
      args: Array<out String>,
  ): List<String> =
      when (command.name.lowercase()) {
        "bwparty" ->
            (if (args.size == 1) listOf("invite", "accept", "leave", "kick", "disband")
                else if (args[0].lowercase() in setOf("invite", "accept", "kick"))
                    Bukkit.getOnlinePlayers().map { it.name }
                else emptyList())
                .filter { it.startsWith(args.lastOrNull().orEmpty(), true) }
        "shout" -> emptyList()
        else ->
            (if (args.size == 1)
                    listOf(
                        "join",
                        "leave",
                        "rejoin",
                        "team",
                        "list",
                        "stats",
                        "leaderboard",
                        "gui",
                        "shop",
                        "upgrades",
                    )
                else if (args[0].equals("join", true)) matches.keys.toList()
                else if (args[0].equals("gui", true)) listOf("solo", "double", "triples", "squads")
                else if (args[0].equals("team", true) && sender is Player)
                    members[sender.uniqueId]?.match?.config?.teams?.map { it.name }.orEmpty()
                else emptyList())
                .filter { it.startsWith(args.lastOrNull().orEmpty(), true) }
      }

  private fun views(): List<ArenaView> {
    check(files.sba.getBoolean("games-inventory.enabled", true)) { "参加 GUI は無効です" }
    return matches.values.map {
      ArenaView(
          it.config.name,
          it.config.teams.maxOf { t -> t.maxPlayers },
          it.members.values.count { p -> !p.spectator },
          it.config.maxPlayers,
          it.phase in setOf(BwPhase.WAITING, BwPhase.COUNTDOWN),
      )
    }
  }

  private fun matchName(name: String) =
      matches.values.singleOrNull { it.config.name.equals(name, true) }
          ?: error("アリーナ名が見つからないか曖昧です")

  private fun commandJoin(player: Player, name: String) {
    val match = matchName(name)
    check(match.phase in setOf(BwPhase.WAITING, BwPhase.COUNTDOWN, BwPhase.RUNNING)) {
      "このアリーナは利用できません"
    }
    val followers =
        party.autoMembers(player.uniqueId).map {
          Bukkit.getPlayer(it) ?: error("パーティーメンバーがオフラインです")
        }
    val group = listOf(player) + followers
    group.forEach { who ->
      check(
          who.uniqueId !in members &&
              !who.isDead &&
              !who.isInsideVehicle &&
              who.itemOnCursor.type.isAir
      ) {
        "パーティーメンバーが参加できません"
      }
      recover(who)
      check(!store.pending(who))
      requireExclusiveSnapshot(File(folder, "players"), "${who.uniqueId}.yml")
    }
    if (match.phase != BwPhase.RUNNING)
        check(
            group.size <= match.config.maxPlayers - match.members.values.count { !it.spectator }
        ) {
          "パーティー全員分の空きがありません"
        }
    val preferredTeam =
        if (match.phase != BwPhase.RUNNING && group.size > 1)
            chooseTeamForGroup(
                match.config.teams.associate { it.name to it.maxPlayers },
                match.members.values
                    .filter { !it.spectator && it.selectedTeam != null }
                    .associate { it.player.uniqueId to it.selectedTeam!! },
                group.size,
            )
        else null
    val joined = mutableListOf<BwMember>()
    try {
      group.forEach {
        join(it, match, null, preferredTeam)
        members[it.uniqueId]?.let(joined::add)
      }
    } catch (error: Exception) {
      joined.asReversed().forEach { runCatching { leave(it, false) } }
      throw error
    }
  }

  private fun commandLeave(player: Player) {
    val group = listOf(player.uniqueId) + party.autoMembers(player.uniqueId)
    group.forEach { id ->
      members[id]?.let { guarded(it.match) { leave(it) } } ?: Bukkit.getPlayer(id)?.let(::recover)
    }
  }

  private fun partyCommand(player: Player, args: Array<out String>) {
    fun target() =
        Bukkit.getPlayerExact(args.getOrNull(1) ?: error("プレイヤー名を指定してください"))
            ?: error("オンラインのプレイヤーを指定してください")
    when (args.firstOrNull()?.lowercase()) {
      "invite" -> {
        val who = target()
        party.invite(player.uniqueId, who.uniqueId)
        who.sendMessage("${player.name} から BedWars パーティー招待。/bwparty accept ${player.name}")
      }
      "accept" -> {
        party.accept(player.uniqueId, target().uniqueId)
        player.sendMessage("パーティーに参加しました。")
      }
      "leave" -> {
        party.leave(player.uniqueId)
        player.sendMessage("パーティーから退出しました。")
      }
      "kick" -> party.kick(player.uniqueId, target().uniqueId)
      "disband" -> party.disband(player.uniqueId)
      else ->
          player.sendMessage(
              "/bwparty invite <player> | accept <leader> | leave | kick <player> | disband"
          )
    }
  }

  private fun shout(player: Player, message: String) {
    val p = members[player.uniqueId] ?: error("試合に参加してください")
    check(message.isNotBlank()) { "メッセージを入力してください" }
    val session = p.match.chatSession
    if (session != null) {
      val color = if (p.spectator || p.team.isEmpty()) "§7" else teamColor(p.match, p.team)
      session.shout(player, color, message)
    } else {
      val color = if (p.spectator || p.team.isEmpty()) "§7" else teamColor(p.match, p.team)
      broadcast(p.match, "§6[ALL] $color${player.name}§f: $message")
    }
  }

  private fun ensureChatSession(match: BwMatch): BedWarsChatBridge.MatchChatSession? {
    if (!chatBridge.isAvailable()) return null
    val existing = match.chatSession
    if (existing != null) return existing
    val teams = match.config.teams.map { it.name to teamColor(match, it.name) }
    val created = chatBridge.createSession(match.id, match.config.mode == "solo", teams)
    match.chatSession = created
    return created
  }

  private fun selectLobbyTeam(p: BwMember, rawName: String?) {
    if (rawName == null || rawName.equals("auto", true) || rawName.equals("random", true)) {
      p.selectedTeam = null
      p.player.sendMessage("§eチーム選択を §7おまかせ（自動） §eに変更しました。")
      equipLobby(p)
      return
    }
    val resolved =
        resolveBwName(rawName, p.match.config.teams.map { it.name }) ?: error("指定されたチームが見つかりません")
    val info = team(p.match, resolved)
    val chosenCount =
        p.match.members.values.count { !it.spectator && it !== p && it.selectedTeam == resolved }
    check(chosenCount < info.maxPlayers) { "そのチームは満員です" }
    p.selectedTeam = resolved
    p.player.sendMessage("§eチーム希望を ${teamColor(p.match, resolved)}$resolved §eに設定しました。")
    equipLobby(p)
  }

  private fun openTeamSelector(p: BwMember) {
    val views =
        p.match.config.teams.map { t ->
          val count = p.match.members.values.count { !it.spectator && it.selectedTeam == t.name }
          TeamChoiceView(t.name, t.color, teamColor(p.match, t.name), count, t.maxPlayers)
        }
    display.openTeamSelector(p.player, views, p.selectedTeam) { who, selected ->
      val current = members[who.uniqueId] ?: return@openTeamSelector
      if (current.match.phase !in setOf(BwPhase.WAITING, BwPhase.COUNTDOWN)) return@openTeamSelector
      runCatching { selectLobbyTeam(current, selected) }
          .onFailure { who.sendMessage("BedWars: ${it.message}") }
    }
  }

  private fun equipLobby(p: BwMember) {
    val player = p.player
    player.inventory.clear()
    val woolMat =
        p.selectedTeam?.let { name ->
          val color = team(p.match, name).color
          Material.matchMaterial("${color}_WOOL")
        } ?: Material.WHITE_WOOL
    val teamItem = ItemStack(woolMat)
    teamItem.editMeta { meta ->
      val label = p.selectedTeam?.let { "${teamColor(p.match, it)}$it §e(チーム変更)" } ?: "§aチーム選択"
      meta.displayName(
          LegacyComponentSerializer.legacySection()
              .deserialize(label)
              .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE)
      )
      meta.persistentDataContainer.set(lobbyItemKey, PersistentDataType.STRING, "team")
    }
    player.inventory.setItem(0, teamItem)
    val leaveItem = ItemStack(Material.RED_BED)
    leaveItem.editMeta { meta ->
      meta.displayName(
          Component.text("§c退出")
              .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE)
      )
      meta.persistentDataContainer.set(lobbyItemKey, PersistentDataType.STRING, "leave")
    }
    player.inventory.setItem(8, leaveItem)
  }

  private fun commandRejoin(player: Player) {
    val previous = rejoin[player.uniqueId] ?: error("再参加できる試合がありません")
    val match = matches[previous.first] ?: error("試合がありません")
    check(
        match.id == previous.second &&
            match.phase == BwPhase.RUNNING &&
            match.rules.bed(previous.third)
    ) {
      "この試合には再参加できません"
    }
    check(
        player.uniqueId !in members &&
            !player.isDead &&
            !player.isInsideVehicle &&
            player.itemOnCursor.type.isAir
    ) {
      "今は再参加できません"
    }
    recover(player)
    check(!store.pending(player))
    requireExclusiveSnapshot(File(folder, "players"), "${player.uniqueId}.yml")
    join(player, match, previous.third)
    rejoin.remove(player.uniqueId)
  }

  private fun join(
      player: Player,
      match: BwMatch,
      returningTeam: String?,
      preferredTeam: String? = null,
  ) {
    check(
        enabled && members[player.uniqueId] == null && !player.isDead && !player.isInsideVehicle
    ) {
      "今は参加できません"
    }
    recover(player)
    check(!store.pending(player)) { "復元が未完了です" }
    check(match.phase in setOf(BwPhase.WAITING, BwPhase.COUNTDOWN, BwPhase.RUNNING)) {
      "このアリーナは利用できません"
    }
    val spectate = match.phase == BwPhase.RUNNING && returningTeam == null
    check(!spectate || setting(match, "allow-spectator-join", true)) { "試合中です" }
    val lobbyJoin = match.phase in setOf(BwPhase.WAITING, BwPhase.COUNTDOWN) && !spectate
    val team = if (spectate || lobbyJoin) "" else returningTeam ?: error("満員です")
    if (!spectate && !lobbyJoin)
        check(
            match.members.values.count { !it.spectator && it.team == team } <
                match.config.teams.single { it.name == team }.maxPlayers
        ) {
          "チームは満員です"
        }
    val target =
        if (spectate || returningTeam != null) match.config.spec.location()
        else match.config.lobby.location()
    store.capture(player)
    val p = BwMember(player, match, team, spectate)
    if (lobbyJoin && preferredTeam != null) {
      val info = match.config.teams.firstOrNull { it.name == preferredTeam }
      if (
          info != null &&
              match.members.values.count { !it.spectator && it.selectedTeam == preferredTeam } <
                  info.maxPlayers
      ) {
        p.selectedTeam = preferredTeam
      }
    }
    members[player.uniqueId] = p
    match.members[player.uniqueId] = p
    chatPlayers.add(player.uniqueId)
    try {
      player.inventory.clear()
      player.setItemOnCursor(null)
      clearEffects(player)
      player.gameMode =
          if (spectate || returningTeam != null) GameMode.SPECTATOR else GameMode.ADVENTURE
      resetHealth(player)
      check(player.teleport(target)) { "テレポートできませんでした" }
      val session = ensureChatSession(match)
      if (spectate) {
        equipSpectator(p)
        session?.moveToSpectator(player)
      } else if (returningTeam != null) {
        check(match.rules.rejoin(player.uniqueId.toString(), team, respawning = true))
        p.deaths = match.rules.fighters.getValue(player.uniqueId.toString()).deaths
        val respawnSec =
            if (files.config.getBoolean("respawn-cooldown.enabled", true))
                files.config.getInt("respawn-cooldown.time", 5).coerceAtLeast(1).toDouble()
            else 0.25
        p.respawnAt = match.elapsed + respawnSec
        p.lastRespawnSecond = -1
        session?.moveToTeam(player, team)
        sendTitle(player, "§e再参加しました", "§f${kotlin.math.ceil(respawnSec).toInt()}秒後に復活します", 1500L)
      } else {
        equipLobby(p)
        player.inventory.heldItemSlot = 0
        session?.joinLobby(player)
        val count = match.members.values.count { !it.spectator }
        broadcast(match, "§a${player.name} §eが参加しました (§a$count§e/§a${match.config.maxPlayers}§e)")
      }
      player.sendMessage("${match.config.name} に参加しました。/bw leave で戻ります。")
    } catch (e: Exception) {
      runCatching { leave(p, false) }
      throw e
    }
  }

  private fun setting(match: BwMatch, key: String, default: Boolean = false): Boolean {
    val override = match.config.yaml.getString("constant.$key", "inherit")
    return if (override == "inherit") files.config.getBoolean(key, default)
    else override.equals("true", true)
  }

  private fun resetHealth(player: Player) {
    player.getAttribute(Attribute.MAX_HEALTH)!!.baseValue = 20.0
    player.health = 20.0
    player.foodLevel = 20
    player.saturation = 10f
    player.fireTicks = 0
    player.fallDistance = 0f
    player.velocity = org.bukkit.util.Vector(0, 0, 0)
    player.arrowsInBody = 0
    player.allowFlight = false
    player.isFlying = false
  }

  private fun clearEffects(player: Player) {
    player.activePotionEffects.forEach { player.removePotionEffect(it.type) }
  }

  private fun makeUnbreakable(item: ItemStack, enabled: Boolean) {
    if (enabled && BedWarsShop.isDurableGear(item.type.name)) {
      item.editMeta { it.isUnbreakable = true }
    }
  }

  private fun toolItemFromLadder(match: BwMatch, suffix: String, tier: Int): ItemStack? {
    if (tier <= 0) return null
    val shop = match.shop
    val defaultMaterial =
        when (suffix) {
          "_PICKAXE" ->
              listOf("WOODEN_PICKAXE", "IRON_PICKAXE", "GOLDEN_PICKAXE", "DIAMOND_PICKAXE")
                  .getOrNull(tier - 1)
          "_AXE" -> listOf("WOODEN_AXE", "STONE_AXE", "IRON_AXE", "DIAMOND_AXE").getOrNull(tier - 1)
          else -> null
        }
    val defaultEfficiency =
        when (suffix) {
          "_PICKAXE" -> listOf(1, 2, 3, 3).getOrNull(tier - 1) ?: 0
          "_AXE" -> listOf(1, 1, 2, 3).getOrNull(tier - 1) ?: 0
          else -> 0
        }
    val ladder =
        match.config.stores
            .firstOrNull { it.shop != "upgradeShop.yml" }
            ?.let { runCatching { BedWarsShop.toolLadder(catalog(it.shop), suffix) }.getOrNull() }
            .orEmpty()
    val entry = ladder.getOrNull((tier - 1).coerceAtMost((ladder.size - 1).coerceAtLeast(0)))
    val unbreakable = files.sba.getBoolean("disable-item-damage", true)
    return if (entry != null && shop != null) {
      shop.item(entry, "WHITE", unbreakable)
    } else if (defaultMaterial != null) {
      val material = Material.matchMaterial(defaultMaterial) ?: return null
      ItemStack(material).also { item ->
        if (defaultEfficiency > 0) {
          item.addUnsafeEnchantment(
              org.bukkit.enchantments.Enchantment.EFFICIENCY,
              defaultEfficiency,
          )
        }
        makeUnbreakable(item, unbreakable)
      }
    } else {
      null
    }
  }

  private fun equip(p: BwMember) {
    val player = p.player
    player.inventory.clear()
    clearEffects(player)
    resetHealth(player)
    player.gameMode = GameMode.SURVIVAL
    val unbreakable = files.sba.getBoolean("disable-item-damage", true)
    val leatherColor = org.bukkit.DyeColor.valueOf(team(p.match, p.team).color).color
    val gear = p.match.gear.getOrPut(player.uniqueId) { BwPlayerGear() }
    var gaveSword = false
    for (material in
        gameStartMaterials(
            setting(p.match, "game-start-items", true),
            files.config.getStringList("gived-game-start-items"),
        )) {
      val item = ItemStack(Material.matchMaterial(material) ?: error("Invalid game start item"))
      val meta = item.itemMeta
      if (meta is org.bukkit.inventory.meta.LeatherArmorMeta) {
        meta.setColor(leatherColor)
        item.itemMeta = meta
      }
      makeUnbreakable(item, unbreakable)
      when {
        material.endsWith("HELMET") -> player.inventory.setHelmet(item)
        material.endsWith("CHESTPLATE") -> player.inventory.setChestplate(item)
        material.endsWith("LEGGINGS") -> player.inventory.setLeggings(item)
        material.endsWith("BOOTS") -> player.inventory.setBoots(item)
        material.endsWith("SWORD") -> {
          if (player.inventory.getItem(0) == null) player.inventory.setItem(0, item)
          else player.inventory.addItem(item)
          gaveSword = true
        }
        else -> player.inventory.addItem(item)
      }
    }
    // Always restore purchased armor tier (Hypixel permanent armor).
    gear.armorTier?.let { tier ->
      val leggingsMat = Material.matchMaterial("${tier}_LEGGINGS")
      val bootsMat = Material.matchMaterial("${tier}_BOOTS")
      if (leggingsMat != null) {
        player.inventory.setLeggings(
            ItemStack(leggingsMat).also { makeUnbreakable(it, unbreakable) }
        )
      }
      if (bootsMat != null) {
        player.inventory.setBoots(ItemStack(bootsMat).also { makeUnbreakable(it, unbreakable) })
      }
    }
    if (!gaveSword && setting(p.match, "game-start-items", true)) {
      val sword = ItemStack(Material.WOODEN_SWORD).also { makeUnbreakable(it, unbreakable) }
      if (player.inventory.getItem(0) == null) player.inventory.setItem(0, sword)
      else player.inventory.addItem(sword)
    }
    if (gear.hasShears) {
      player.inventory.addItem(ItemStack(Material.SHEARS).also { makeUnbreakable(it, unbreakable) })
    }
    toolItemFromLadder(p.match, "_PICKAXE", gear.pickaxeTier)?.let { player.inventory.addItem(it) }
    toolItemFromLadder(p.match, "_AXE", gear.axeTier)?.let { player.inventory.addItem(it) }
    p.protectedUntil =
        System.currentTimeMillis() +
            if (files.config.getBoolean("respawn.protection-enabled", true))
                files.config.getInt("respawn.protection-time", 3) * 1000L
            else 0L
    p.armorHidden = false
    applyUpgrades(p)
  }

  private fun sendTitle(player: Player, title: String, subtitle: String, stayMs: Long = 1500L) {
    val legacy = LegacyComponentSerializer.legacySection()
    player.showTitle(
        Title.title(
            legacy.deserialize(title),
            legacy.deserialize(subtitle),
            Title.Times.times(
                Duration.ofMillis(100),
                Duration.ofMillis(stayMs),
                Duration.ofMillis(250),
            ),
        )
    )
  }

  private fun evaluateLobbyStart(match: BwMatch): Map<UUID, String>? {
    val activeMembers =
        match.members.values.filter { !it.spectator && it.player.isOnline && !it.player.isDead }
    val capacities = match.config.teams.associate { it.name to it.maxPlayers }
    val selections = activeMembers.associate { it.player.uniqueId to it.selectedTeam }
    val partyGroups =
        activeMembers
            .mapNotNull { party.view(it.player.uniqueId) }
            .distinctBy { it.leader }
            .map { it.members }
    return canStartAssigning(capacities, selections, partyGroups, match.config.minPlayers)
  }

  private fun tick(match: BwMatch) {
    when (match.phase) {
      BwPhase.WAITING,
      BwPhase.COUNTDOWN -> {
        val lobbyLoc = match.config.lobby.location()
        match.members.values.toList().forEach { p ->
          val loc = p.player.location
          if (
              shouldReturnToLobby(
                  loc.world?.name.orEmpty(),
                  loc.y,
                  match.config.contains(loc),
                  lobbyLoc.world?.name.orEmpty(),
                  lobbyLoc.y,
                  loc.world?.minHeight ?: -64,
              )
          ) {
            p.player.fallDistance = 0f
            p.player.velocity = org.bukkit.util.Vector(0, 0, 0)
            p.player.teleport(lobbyLoc)
          }
        }
        val activePlayers =
            match.members.values.count { !it.spectator && it.player.isOnline && !it.player.isDead }
        if (activePlayers < match.config.minPlayers) {
          if (match.phase == BwPhase.COUNTDOWN) {
            broadcast(match, "§c人数不足のためカウントダウンを中止しました。")
          }
          match.phase = BwPhase.WAITING
          match.waitingForTeams = false
          match.countdown = match.config.countdown.toDouble()
          match.lastCountdownSecond = -1
        } else if (evaluateLobbyStart(match) == null) {
          if (match.phase == BwPhase.COUNTDOWN) {
            broadcast(match, "§c全員が同じチームのためカウントダウンを中止しました。別のチームを選択してください。")
          } else if (!match.waitingForTeams) {
            broadcast(match, "§e2チーム以上に分かれると試合を開始します。チーム選択アイテムまたは /bw team で変更できます。")
          }
          match.phase = BwPhase.WAITING
          match.waitingForTeams = true
          match.countdown = match.config.countdown.toDouble()
          match.lastCountdownSecond = -1
        } else {
          val wasWaiting = match.phase == BwPhase.WAITING
          match.phase = BwPhase.COUNTDOWN
          match.waitingForTeams = false
          if (activePlayers >= match.config.maxPlayers && match.countdown > 10.0) {
            match.countdown = 10.0
          }
          if (wasWaiting) {
            val initialSec = kotlin.math.ceil(match.countdown).toInt()
            if (initialSec !in setOf(30, 15, 10, 5, 4, 3, 2, 1)) {
              broadcast(match, "§eまもなく試合を開始します (§a${initialSec}§e秒)...")
            }
          }
          match.countdown -= .25
          val sec = kotlin.math.ceil(match.countdown).toInt()
          if (sec != match.lastCountdownSecond && sec in setOf(30, 15, 10, 5, 4, 3, 2, 1)) {
            match.lastCountdownSecond = sec
            val color = if (sec <= 3) "§c" else if (sec <= 5) "§6" else "§e"
            broadcast(match, "§e試合開始まで $color${sec}§e秒...")
            if (sec <= 5) {
              match.members.values.forEach {
                sendTitle(it.player, "$color$sec", "§eまもなく開始", 800L)
                it.player.playSound(it.player.location, Sound.UI_BUTTON_CLICK, 0.8f, 1.0f)
              }
            }
          }
          if (match.countdown <= 0) start(match)
        }
      }
      BwPhase.RUNNING -> {
        match.elapsed += .25
        val trapRange = maxOf(files.sba.getDouble("upgrades.trap-detection-range", 7.0), 12.0)
        val trapRangeSq = trapRange * trapRange
        for (p in match.members.values.toList()) {
          if (p.respawnAt > 0 && !p.spectator && !p.player.isDead) {
            val remaining = kotlin.math.ceil(p.respawnAt - match.elapsed).toInt()
            if (remaining > 0 && remaining != p.lastRespawnSecond) {
              p.lastRespawnSecond = remaining
              sendTitle(p.player, "§cリスポーン待機", "§e${remaining}秒後に復活します", 900L)
            }
          }
          if (p.respawnAt > 0 && match.elapsed >= p.respawnAt && !p.player.isDead) afterDeath(p)
          if (!p.spectator && p.respawnAt == 0.0) {
            val target =
                match.members.values
                    .filter { !it.spectator && it.respawnAt == 0.0 && it.team != p.team }
                    .minByOrNull { it.player.location.distanceSquared(p.player.location) }
            if (target != null && setting(match, "compass-enabled", true)) {
              p.player.compassTarget = target.player.location
              if (p.player.inventory.itemInMainHand.type == Material.COMPASS) {
                val dist = p.player.location.distance(target.player.location).toInt()
                p.player.sendActionBar(
                    LegacyComponentSerializer.legacySection()
                        .deserialize(
                            "§fターゲット: ${teamColor(match, target.team)}${target.player.name} §7(${dist}m)"
                        )
                )
              }
            }
            val teamInfo = team(match, p.team)
            val nearBase =
                p.player.location.distanceSquared(teamInfo.bed.location()) <= trapRangeSq ||
                    p.player.location.distanceSquared(teamInfo.spawn.location()) <= trapRangeSq
            if (match.upgrades[p.team]?.get("healpool") == 1 && nearBase) {
              val existing = p.player.getPotionEffect(PotionEffectType.REGENERATION)
              if (existing == null || existing.duration < 40) {
                p.player.addPotionEffect(
                    PotionEffect(PotionEffectType.REGENERATION, 100, 0, true, false)
                )
              }
            }
            val hasteLevel = match.upgrades[p.team]?.get("efficiency") ?: 0
            if (hasteLevel > 0) {
              val existing = p.player.getPotionEffect(PotionEffectType.HASTE)
              if (
                  existing == null || existing.duration < 40 || existing.amplifier < hasteLevel - 1
              ) {
                p.player.addPotionEffect(
                    PotionEffect(PotionEffectType.HASTE, 100, hasteLevel - 1, true, false)
                )
              }
            }
            updateInvisibilityArmor(p)
          }
        }
        generate(match)
        traps(match)
        match.specials?.tick()
        if (match.rules.canFinish()) finish(match, match.rules.winner())
        else if (match.elapsed >= match.config.gameTime) finish(match, null)
      }
      BwPhase.ENDING -> {
        match.ending -= .25
        if (match.ending <= 0) reset(match)
      }
      BwPhase.FAILED -> Unit
    }
    if ((match.elapsed * 4).toInt() % 4 == 0 || match.phase != BwPhase.RUNNING) show(match)
  }

  private fun updateInvisibilityArmor(p: BwMember) {
    val invisible = p.player.hasPotionEffect(PotionEffectType.INVISIBILITY)
    if (invisible) {
      p.invisSyncTick++
      if (!p.armorHidden || p.invisSyncTick % 4 == 0) {
        p.armorHidden = true
        sendArmorVisibility(p, true)
      }
      val loc = p.player.location
      if (
          (p.player as Entity).isOnGround &&
              (p.lastInvisX.isNaN() ||
                  (loc.x - p.lastInvisX) * (loc.x - p.lastInvisX) +
                      (loc.z - p.lastInvisZ) * (loc.z - p.lastInvisZ) >= 0.35)
      ) {
        p.lastInvisX = loc.x
        p.lastInvisZ = loc.z
        loc.world?.spawnParticle(
            Particle.CLOUD,
            loc.x,
            loc.y + 0.08,
            loc.z,
            1,
            0.08,
            0.02,
            0.08,
            0.0,
        )
      }
    } else if (p.armorHidden) {
      p.armorHidden = false
      p.invisSyncTick = 0
      p.lastInvisX = Double.NaN
      p.lastInvisZ = Double.NaN
      sendArmorVisibility(p, false)
    }
  }

  private fun sendArmorVisibility(p: BwMember, hide: Boolean) {
    val slots =
        listOf(
            EquipmentSlot.HEAD to p.player.inventory.helmet,
            EquipmentSlot.CHEST to p.player.inventory.chestplate,
            EquipmentSlot.LEGS to p.player.inventory.leggings,
            EquipmentSlot.FEET to p.player.inventory.boots,
        )
    p.match.members.values
        .filter { it !== p && it.team != p.team }
        .forEach { viewer ->
          slots.forEach { (slot, item) ->
            viewer.player.sendEquipmentChange(
                p.player,
                slot,
                if (hide) null else item,
            )
          }
        }
  }

  private fun start(match: BwMatch) {
    val activeMembers =
        match.members.values.filter { !it.spectator && it.player.isOnline && !it.player.isDead }
    val assigned = evaluateLobbyStart(match)
    if (assigned == null) {
      match.phase = BwPhase.WAITING
      match.waitingForTeams = activeMembers.size >= match.config.minPlayers
      match.countdown = match.config.countdown.toDouble()
      match.lastCountdownSecond = -1
      broadcast(
          match,
          if (match.waitingForTeams) "§c全員が同じチームのため開始を中止しました。別のチームを選択してください。"
          else "§c人数不足のため開始を中止しました。",
      )
      return
    }
    match.dirty = true
    Bukkit.getOnlinePlayers()
        .filter { it.openInventory.topInventory.location?.let(match.config::contains) == true }
        .forEach { it.closeInventory() }
    match.terrain.begin()
    match.id = UUID.randomUUID().toString()
    match.elapsed = 0.0
    match.rules = BwRules()
    match.roster.clear()
    match.placed.clear()
    match.upgrades.clear()
    match.traps.clear()
    match.waitingForTeams = false
    activeMembers.forEach { p ->
      val finalTeam = assigned[p.player.uniqueId] ?: return@forEach
      p.team = finalTeam
      p.respawnAt = 0.0
      p.lastRespawnSecond = -1
      p.attacker = null
      p.attackedAt = 0L
      p.deaths = 0
      p.trapImmuneUntil = 0.0
      match.rules.add(p.player.uniqueId.toString(), finalTeam)
      match.roster[p.player.uniqueId] = finalTeam
    }
    acquireTickets(match)
    match.chatSession?.close()
    match.chatSession = null
    val session = ensureChatSession(match)
    // Capture both halves before touching an unused bed; physics stays disabled.
    if (setting(match, "remove-unused-target-blocks", true))
        match.config.teams
            .filter { t -> t.name !in match.roster.values }
            .forEach { removeBed(match, it) }
    match.phase = BwPhase.RUNNING
    match.lastCountdownSecond = -1
    match.gear.clear()
    match.enderChests.clear()
    match.trapCooldownUntil.clear()
    match.announcedTiers.clear()
    match.baseEmeraldNext.clear()
    match.generatorTier.indices.forEach { i ->
      match.generatorTier[i] = 1
      match.generatorFull[i] = false
      match.generatorLevel[i] = match.config.generators[i].startLevel
      match.generatorNext[i] =
          if (files.config.getBoolean("spawn-resources-on-game-start")) 0.0
          else resourceInterval(match, i)
    }
    activeMembers.forEach { p ->
      check(p.player.teleport(team(match, p.team).spawn.location()))
      equip(p)
      session?.moveToTeam(p.player, p.team)
      sendTitle(p.player, "§a試合開始！", "§e相手のベッドを破壊してください", 2000L)
      p.player.playSound(p.player.location, Sound.ENTITY_ENDER_DRAGON_GROWL, 0.7f, 1.0f)
      stats.record(
          p.player.uniqueId,
          "${match.id}:start:${p.player.uniqueId}",
          mapOf(BedWarsStat.GAMES to 1),
          p.player.name,
      )
    }
    spawnStores(match)
    createDisplays(match)
    broadcast(match, "§a§l試合開始！§e相手のベッドを破壊してください。")
  }

  private fun death(p: BwMember, killerId: UUID?, voidDeath: Boolean = false) {
    val match = p.match
    if (match.phase != BwPhase.RUNNING || p.spectator || p.respawnAt > 0) return
    val killerTeam = killerId?.let { id ->
      members[id]?.takeIf { it.match === match }?.team?.takeIf { it.isNotEmpty() }
          ?: match.roster[id]
    }
    val validKillerId = killerId?.takeIf { killerTeam != null && killerTeam != p.team }
    val killer =
        validKillerId?.let { members[it] }?.takeIf { it.match === match && it.team != p.team }
    val final = match.rules.die(p.player.uniqueId.toString(), validKillerId?.toString()) ?: return
    p.deaths++
    if (!final) {
      match.gear[p.player.uniqueId]?.onDeath()
    }
    if (p.armorHidden) {
      p.armorHidden = false
      sendArmorVisibility(p, false)
    }
    val deathLocation = p.player.location.clone()
    val event = "${match.id}:death:${p.player.uniqueId}:${p.deaths}"
    p.respawnAt =
        match.elapsed +
            if (files.config.getBoolean("respawn-cooldown.enabled", true))
                files.config.getInt("respawn-cooldown.time", 5).coerceAtLeast(1).toDouble()
            else .25
    p.lastRespawnSecond = -1
    p.spectator = final
    stats.record(p.player.uniqueId, event, mapOf(BedWarsStat.DEATHS to 1), p.player.name)
    if (killer != null) {
      if (!voidDeath && combatReady(killer) && files.sba.getBoolean("give-killer-resources", true))
          giveResources(p, killer)
      killer.player.playSound(killer.player.location, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.2f)
      stats.record(
          killer.player.uniqueId,
          event + ":kill",
          mapOf(
              BedWarsStat.KILLS to 1,
              BedWarsStat.FINAL_KILLS to if (final) 1 else 0,
              BedWarsStat.SCORE to
                  files.config.getInt(
                      "statistics.scores.${if (final) "final-kill" else "kill"}",
                      if (final) 15 else 10,
                  ),
          ),
          killer.player.name,
      )
      reward(killer.player.uniqueId, event, if (final) "final-kill" else "kill")
    }
    removeEnderPearls(match, p.player)
    p.player.closeInventory()
    p.player.inventory.clear()
    p.player.setItemOnCursor(null)
    if (final) {
      match.chatSession?.moveToSpectator(p.player)
    }
    if (!p.player.isDead) {
      resetHealth(p.player)
      p.player.gameMode = GameMode.SPECTATOR
      check(p.player.teleport(match.config.spec.location()))
      if (final) {
        equipSpectator(p)
        sendTitle(p.player, "§c脱落しました！", "§7観戦モードになりました", 2500L)
      } else {
        val sec = kotlin.math.ceil(p.respawnAt - match.elapsed).toInt().coerceAtLeast(1)
        p.lastRespawnSecond = sec
        sendTitle(p.player, "§c死亡しました！", "§e${sec}秒後に復活します", 1200L)
      }
    }
    if (final && files.sba.getBoolean("final-kill-lightning", true))
        deathLocation.world!!.strikeLightningEffect(deathLocation)
    val victimLabel = "${teamColor(match, p.team)}${p.player.name}"
    val finalTag = if (final) " §b§lFINAL KILL!" else ""
    val killerName =
        killer?.player?.name
            ?: validKillerId?.let { runCatching { Bukkit.getOfflinePlayer(it).name }.getOrNull() }
    val message =
        if (killerTeam != null && validKillerId != null && killerName != null) {
          val killerLabel = "${teamColor(match, killerTeam)}$killerName"
          "$victimLabel §7は $killerLabel §7に倒されました。$finalTag"
        } else {
          "$victimLabel §7は倒れました。$finalTag"
        }
    broadcast(match, message)
    if (final) handleTeamEliminationCheck(match, p.team)
    if (match.rules.canFinish()) finish(match, match.rules.winner())
  }

  private fun handleTeamEliminationCheck(match: BwMatch, teamName: String) {
    if (match.phase != BwPhase.RUNNING || teamName.isEmpty()) return
    val hasActive = match.rules.fighters.values.any { it.team == teamName && it.active }
    if (hasActive) return
    match.traps.remove(teamName)
    if (match.rules.bed(teamName)) {
      runCatching { removeBed(match, team(match, teamName)) }
      match.rules.beds[teamName] = false
      broadcast(match, "${teamColor(match, teamName)}$teamName §eは全員退出したためベッドが破壊されました！")
    }
    val dumpLocation =
        match.config.generators
            .firstOrNull {
              it.type in setOf("iron", "gold") &&
                  resolveBwName(it.team.orEmpty(), match.config.teams.map { t -> t.name }) ==
                      teamName
            }
            ?.point
            ?.location() ?: team(match, teamName).spawn.location()
    match.roster
        .filterValues { it == teamName }
        .keys
        .forEach { memberId ->
          match.enderChests.remove(memberId)?.let { chest ->
            chest.contents
                .filterNotNull()
                .filter { !it.type.isAir }
                .forEach { item ->
                  drop(match, dumpLocation, item.clone())
                }
            chest.clear()
          }
        }
  }

  private fun afterDeath(p: BwMember) {
    if (p.match.phase != BwPhase.RUNNING || p.player.isDead) return
    if (p.spectator) {
      p.respawnAt = 0.0
      p.lastRespawnSecond = -1
      p.player.gameMode = GameMode.SPECTATOR
      p.player.teleport(p.match.config.spec.location())
      equipSpectator(p)
      return
    }
    if (p.respawnAt == 0.0 || p.match.elapsed < p.respawnAt) return
    p.match.rules.respawn(p.player.uniqueId.toString())
    p.respawnAt = 0.0
    p.lastRespawnSecond = -1
    p.attacker = null
    p.attackedAt = 0L
    check(p.player.teleport(team(p.match, p.team).spawn.location()))
    equip(p)
    sendTitle(p.player, "§aリスポーン！", "", 1000L)
    p.player.playSound(p.player.location, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.0f)
  }

  private fun giveResources(victim: BwMember, killer: BwMember) {
    val configured = files.sba.getStringList("running-generator-drops")
    val allowed =
        if (configured.isEmpty()) setOf("IRON_INGOT", "GOLD_INGOT", "DIAMOND", "EMERALD")
        else configured.toSet()
    val gained = linkedMapOf<Material, Int>()
    (victim.player.inventory.storageContents.filterNotNull() +
            listOf(victim.player.inventory.itemInOffHand))
        .filter { !it.type.isAir && it.type.name in allowed }
        .forEach { item ->
          gained[item.type] = (gained[item.type] ?: 0) + item.amount
          killer.player.inventory.addItem(item.clone()).values.forEach {
            drop(killer.match, killer.player.location, it)
          }
        }
    gained.forEach { (mat, amount) ->
      val label =
          when (mat) {
            Material.IRON_INGOT -> "§f鉄"
            Material.GOLD_INGOT -> "§6金"
            Material.DIAMOND -> "§bダイヤ"
            Material.EMERALD -> "§2エメラルド"
            else -> mat.name
          }
      killer.player.sendMessage("§a+$amount $label")
    }
  }

  private fun rewardConfigured() =
      listOf("kill", "win", "final-kill", "bed-destroy").any {
        bedWarsRewardAmount(it, files.config.wholeMoney("economy.reward.$it")) > 0
      }

  private fun reward(id: UUID, event: String, type: String) {
    val amount = bedWarsRewardAmount(type, files.config.wholeMoney("economy.reward.$type"))
    if (files.config.getBoolean("economy.enable")) economy?.payOnce("$event:$type:$id", id, amount)
  }

  private fun finish(match: BwMatch, winner: String?) {
    if (match.phase != BwPhase.RUNNING) return
    match.phase = BwPhase.ENDING
    match.ending = match.config.postGameWaiting.toDouble()
    for ((id, team) in match.roster) {
      val win =
          winner != null &&
              team == winner &&
              (id in match.members || match.rules.fighters[id.toString()]?.active == true)
      stats.record(
          id,
          "${match.id}:finish:$id",
          mapOf(
              (if (win) BedWarsStat.WINS else BedWarsStat.LOSSES) to 1,
              BedWarsStat.SCORE to
                  files.config.getInt(
                      "statistics.scores.${if (win) "win" else "lose"}",
                      if (win) 70 else 0,
                  ),
          ),
      )
      if (win) reward(id, "${match.id}:finish", "win")
    }
    match.members.values.forEach { p ->
      if (winner == null) {
        sendTitle(p.player, "§e引き分け", "", 3000L)
      } else if (match.roster[p.player.uniqueId] == winner) {
        sendTitle(p.player, "§6§lVICTORY!", "§eおめでとうございます！", 3000L)
        p.player.playSound(p.player.location, Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f)
      } else {
        sendTitle(p.player, "§c§lDEFEAT", "§7勝者: ${teamColor(match, winner)}$winner", 3000L)
      }
    }
    broadcast(
        match,
        "§m                                        ",
    )
    broadcast(
        match,
        winner?.let { "§6§l勝者: ${teamColor(match, it)}$it" } ?: "§e§l引き分け",
    )
    val topKillers =
        match.rules.fighters.values
            .sortedWith(
                compareByDescending<BwFighter> { it.kills }.thenByDescending { it.finalKills }
            )
            .take(3)
            .filter { it.kills > 0 }
    if (topKillers.isNotEmpty()) {
      broadcast(match, "§e§lトップキラー:")
      topKillers.forEachIndexed { idx, fighter ->
        val name =
            runCatching { Bukkit.getOfflinePlayer(UUID.fromString(fighter.id)).name }.getOrNull()
                ?: fighter.id.take(8)
        broadcast(
            match,
            "§f${idx + 1}. ${teamColor(match, fighter.team)}$name §7- §e${fighter.kills}キル §7(最終: ${fighter.finalKills})",
        )
      }
    }
    broadcast(
        match,
        "§m                                        ",
    )
  }

  private fun leave(p: BwMember, remember: Boolean = true) {
    val match = p.match
    p.recovering = true
    try {
      if (p.armorHidden) {
        p.armorHidden = false
        sendArmorVisibility(p, false)
      }
      removeEnderPearls(match, p.player)
      if (
          !store.restore(
              p.player,
              mainLobbyPoint(files.config, match.phase == BwPhase.ENDING)?.location(),
          )
      )
          return
      match.chatSession?.removePlayer(p.player)
      match.members.remove(p.player.uniqueId)
      members.remove(p.player.uniqueId)
      chatPlayers.remove(p.player.uniqueId)
      explosion?.forget(p.player.uniqueId)
      runCatching { display.restore(p.player) }
      if (remember && match.phase in setOf(BwPhase.WAITING, BwPhase.COUNTDOWN)) {
        val remaining = match.members.values.count { !it.spectator }
        broadcast(
            match,
            "§c${p.player.name} §eが退出しました (§a$remaining§e/§a${match.config.maxPlayers}§e)",
        )
      }
      if (remember && match.phase == BwPhase.RUNNING && !p.spectator && match.rules.bed(p.team))
          rejoin[p.player.uniqueId] = Triple(match.config.name, match.id, p.team)
      match.rules.eliminate(p.player.uniqueId.toString())
      if (match.phase == BwPhase.RUNNING) {
        handleTeamEliminationCheck(match, p.team)
        if (match.rules.canFinish()) finish(match, match.rules.winner())
      }
    } finally {
      p.recovering = false
    }
  }

  private fun removeEnderPearls(match: BwMatch, player: Player) {
    val playerId = player.uniqueId.toString()
    match.entities.toList().forEach { entityId ->
      val entity = Bukkit.getEntity(entityId)
      if (
          entity is EnderPearl &&
              ((entity.shooter as? Player)?.uniqueId == player.uniqueId ||
                  entity.persistentDataContainer.get(ownerKey, PersistentDataType.STRING) ==
                      playerId)
      ) {
        entity.remove()
        match.entities.remove(entityId)
      }
    }
    listOfNotNull(player.world, Bukkit.getWorld(match.config.world))
        .distinct()
        .flatMap { it.getEntitiesByClass(EnderPearl::class.java) }
        .filter {
          (it.shooter as? Player)?.uniqueId == player.uniqueId ||
              it.persistentDataContainer.get(ownerKey, PersistentDataType.STRING) == playerId
        }
        .forEach {
          it.remove()
          match.entities.remove(it.uniqueId)
        }
  }

  private fun reset(match: BwMatch) {
    match.members.values.toList().forEach { p ->
      runCatching { leave(p, false) }
          .onFailure {
            plugin.logger.severe("BedWars member recovery deferred (${it.javaClass.simpleName})")
          }
    }
    if (match.members.isNotEmpty()) return // Real death screens defer until respawn.
    match.chatSession?.close()
    match.chatSession = null
    match.shop?.close()
    match.shop = null
    match.specials?.clear()
    match.specials = null
    match.enderChests.values.forEach { it.clear() }
    match.enderChests.clear()
    match.gear.clear()
    cleanupEntities(match)
    match.terrain.restore()
    releaseTickets(match)
    match.placed.clear()
    match.upgrades.clear()
    match.traps.clear()
    match.trapCooldownUntil.clear()
    match.roster.clear()
    match.displays.clear()
    match.floatingDisplays.clear()
    match.announcedTiers.clear()
    match.baseEmeraldNext.clear()
    match.generatorLevel.indices.forEach {
      match.generatorLevel[it] = match.config.generators[it].startLevel
      match.generatorTier[it] = 1
      match.generatorFull[it] = false
    }
    match.phase = BwPhase.WAITING
    rejoin.entries.removeIf { it.value.second == match.id }
    match.id = UUID.randomUUID().toString()
    match.elapsed = 0.0
    match.countdown = match.config.countdown.toDouble()
    match.lastCountdownSecond = -1
    match.waitingForTeams = false
    match.rules = BwRules()
    match.dirty = false
  }

  private fun abort(match: BwMatch) {
    match.phase = BwPhase.ENDING
    match.ending = 0.0
    reset(match)
  }

  private fun team(match: BwMatch, name: String) = match.config.teams.single { it.name == name }

  private fun broadcast(match: BwMatch, message: String) {
    match.members.values.forEach { it.player.sendMessage(message) }
  }

  private fun key(block: org.bukkit.block.Block) = "${block.x},${block.y},${block.z}"

  private fun own(match: BwMatch, entity: Entity, owner: Player? = null) {
    entity.isPersistent = false
    entity.persistentDataContainer.set(entityKey, PersistentDataType.STRING, match.id)
    if (owner != null)
        entity.persistentDataContainer.set(
            ownerKey,
            PersistentDataType.STRING,
            owner.uniqueId.toString(),
        )
    match.entities.add(entity.uniqueId)
  }

  private val splitterKey = NamespacedKey(plugin, "bedwars_splitter")

  private fun drop(
      match: BwMatch,
      location: Location,
      item: ItemStack,
      splittable: Boolean = false,
  ) {
    val entity = location.world!!.dropItem(location, item)
    entity.velocity = org.bukkit.util.Vector(0, 0, 0)
    own(match, entity)
    val allowed =
        files.sba.getStringList("generator-splitter.allowed-materials").ifEmpty {
          listOf("IRON_INGOT", "GOLD_INGOT")
        }
    if (splittable && item.type.name in allowed)
        entity.persistentDataContainer.set(splitterKey, PersistentDataType.BYTE, 1.toByte())
  }

  private fun cleanupEntities(match: BwMatch) {
    // Tagged resources/NPCs must never survive a crashed match and leak into normal play.
    Bukkit.getWorld(match.config.world)
        ?.entities
        ?.filter {
          it.persistentDataContainer.has(entityKey, PersistentDataType.STRING) &&
              (it.uniqueId in match.entities || match.config.contains(it.location))
        }
        ?.forEach { it.remove() }
    match.entities.forEach { Bukkit.getEntity(it)?.remove() }
    match.entities.clear()
  }

  private fun acquireTickets(match: BwMatch) {
    val world = Bukkit.getWorld(match.config.world) ?: error("Arena world unavailable")
    if (!files.config.getBoolean("use-chunk-tickets-if-available", true)) return
    val x1 =
        minOf(
            kotlin.math.floor(match.config.pos1.x).toInt(),
            kotlin.math.floor(match.config.pos2.x).toInt(),
        ) shr 4
    val x2 =
        maxOf(
            kotlin.math.floor(match.config.pos1.x).toInt(),
            kotlin.math.floor(match.config.pos2.x).toInt(),
        ) shr 4
    val z1 =
        minOf(
            kotlin.math.floor(match.config.pos1.z).toInt(),
            kotlin.math.floor(match.config.pos2.z).toInt(),
        ) shr 4
    val z2 =
        maxOf(
            kotlin.math.floor(match.config.pos1.z).toInt(),
            kotlin.math.floor(match.config.pos2.z).toInt(),
        ) shr 4
    require((x2 - x1 + 1).toLong() * (z2 - z1 + 1) <= 1024) { "Arena too large for chunk tickets" }
    for (x in x1..x2) for (z in z1..z2) {
      world.addPluginChunkTicket(x, z, plugin)
      match.tickets.add(x to z)
    }
  }

  private fun releaseTickets(match: BwMatch) {
    Bukkit.getWorld(match.config.world)?.let { world ->
      match.tickets.forEach { world.removePluginChunkTicket(it.first, it.second, plugin) }
    }
    match.tickets.clear()
  }

  private fun removeBed(match: BwMatch, team: BwTeam) {
    val block = team.bed.location().block
    val data = block.blockData as? Bed ?: error("Configured target is not a bed")
    val other =
        block.getRelative(if (data.part == Bed.Part.FOOT) data.facing else data.facing.oppositeFace)
    match.terrain.beforeChange(block)
    match.terrain.beforeChange(other)
    block.setType(Material.AIR, false)
    other.setType(Material.AIR, false)
  }

  private fun resourceInterval(match: BwMatch, index: Int): Double {
    val generator = match.config.generators[index]
    return generatorIntervalTicks(
        files.config.getDouble(
            "resources.${generator.type}.interval",
            when (generator.type) {
              "iron" -> 2.5
              "gold" -> 8.0
              "diamond" -> 30.0
              else -> 60.0
            },
        ),
        match.generatorLevel[index],
    ) / 20.0
  }

  private fun configuredSchedule(): Map<String, Int> {
    val configured =
        files.sba
            .getConfigurationSection("upgrades.time")
            ?.getKeys(false)
            ?.associateWith { files.sba.getInt("upgrades.time.$it") }
            .orEmpty()
    return effectiveGeneratorSchedule(configured)
  }

  private fun generatorCap(generator: BwGenerator, tier: Int): Int {
    if (generator.maxSpawnedResources >= 0) return generator.maxSpawnedResources
    val roman = listOf("I", "II", "III", "IV")[tier.coerceIn(1, 4) - 1]
    val key =
        generator.type.replaceFirstChar { it.uppercaseChar() } +
            if (generator.type in setOf("diamond", "emerald")) "-$roman" else ""
    return files.sba.getInt("upgrades.limit.$key", defaultGeneratorCap(generator.type))
  }

  private fun nearbyResourceCount(match: BwMatch, generator: BwGenerator): Int {
    val location = generator.point.location()
    val material = BedWarsShop.resource(generator.type)
    return location.world!!
        .getNearbyEntities(location, 2.0, 2.0, 2.0)
        .filterIsInstance<Item>()
        .filter {
          it.itemStack.type == material &&
              it.persistentDataContainer.get(entityKey, PersistentDataType.STRING) == match.id
        }
        .sumOf { it.itemStack.amount }
  }

  private fun generate(match: BwMatch) {
    val schedule = configuredSchedule()
    val teamNames = match.config.teams.map { it.name }
    val hologramEnabled = files.sba.getBoolean("floating-generator.enabled", true)
    val baseHeight = files.sba.getDouble("floating-generator.height", 2.5)
    for ((index, generator) in match.config.generators.withIndex()) {
      val tier =
          if (files.sba.getBoolean("upgrades.timer-upgrades-enabled", true))
              timedGeneratorLevel(generator.type, match.elapsed.toInt(), schedule)
          else 1
      val forgeTeam =
          generator.team?.let { resolveBwName(it, teamNames) }
              ?: match.config.teams
                  .minByOrNull { t ->
                    t.spawn.location().distanceSquared(generator.point.location())
                  }
                  ?.name
      val forgeLevel =
          if (generator.type in setOf("iron", "gold")) match.upgrades[forgeTeam]?.get("forge") ?: 0
          else 0
      val previousTier = match.generatorTier[index]
      val nextSpeed =
          generatorSpeedMultiplier(generator.type, tier, forgeLevel, generator.startLevel)
      if (tier != previousTier) {
        match.generatorTier[index] = tier
        match.generatorLevel[index] = nextSpeed
        match.generatorNext[index] =
            minOf(match.generatorNext[index], match.elapsed + resourceInterval(match, index))
        if (
            files.sba.getBoolean("upgrades.show-upgrade-message", true) &&
                match.announcedTiers.add(generator.type to tier)
        ) {
          val roman = listOf("I", "II", "III", "IV")[tier.coerceIn(1, 4) - 1]
          val label =
              when (generator.type) {
                "diamond" -> "§bダイヤモンドジェネレーター"
                "emerald" -> "§2エメラルドジェネレーター"
                else -> generator.type
              }
          broadcast(match, "$label §eが §cTier $roman §eにアップグレードされました！")
          match.members.values.forEach {
            it.player.playSound(it.player.location, Sound.BLOCK_NOTE_BLOCK_CHIME, 0.8f, 1.2f)
          }
        }
      } else if (nextSpeed != match.generatorLevel[index]) {
        match.generatorLevel[index] = nextSpeed
        match.generatorNext[index] =
            minOf(match.generatorNext[index], match.elapsed + resourceInterval(match, index))
      }

      val location = generator.point.location()
      val material = BedWarsShop.resource(generator.type)
      val nearby = nearbyResourceCount(match, generator)
      val cap = generatorCap(generator, tier)
      val full = cap >= 0 && nearby >= cap
      if (full) {
        match.generatorFull[index] = true
      } else {
        if (match.generatorFull[index]) {
          match.generatorFull[index] = false
          match.generatorNext[index] = match.elapsed + resourceInterval(match, index)
        }
        var drops = 0
        var curNearby = nearby
        while (match.elapsed >= match.generatorNext[index] && drops < 4) {
          val spawn = if (cap >= 0) minOf(1, (cap - curNearby).coerceAtLeast(0)) else 1
          if (spawn > 0) {
            drop(match, location, ItemStack(material, spawn), true)
            curNearby += spawn
          }
          match.generatorNext[index] += resourceInterval(match, index)
          drops++
          if (cap >= 0 && curNearby >= cap) {
            match.generatorFull[index] = true
            break
          }
        }
        if (match.elapsed >= match.generatorNext[index]) {
          match.generatorNext[index] = match.elapsed + resourceInterval(match, index)
        }
      }

      if (hologramEnabled && generator.hologramEnabled) {
        ensureDisplay(match, index, generator, baseHeight)
        match.floatingDisplays[index]?.let { floating ->
          if (floating.isValid) {
            val angle = ((match.elapsed * 1.8) % (Math.PI * 2.0)).toFloat()
            val bob = (kotlin.math.sin(match.elapsed * 2.5) * 0.12).toFloat()
            floating.interpolationDuration = 5
            floating.interpolationDelay = 0
            floating.transformation =
                Transformation(
                    Vector3f(0f, bob, 0f),
                    AxisAngle4f(angle, 0f, 1f, 0f),
                    Vector3f(0.65f, 0.65f, 0.65f),
                    AxisAngle4f(),
                )
          }
        }
        match.displays[index]?.let { text ->
          if (text.isValid) {
            val roman = listOf("I", "II", "III", "IV")[tier.coerceIn(1, 4) - 1]
            val title =
                when (generator.type) {
                  "diamond" -> "§b§lダイヤモンド"
                  "emerald" -> "§2§lエメラルド"
                  "gold" -> "§6金"
                  else -> "§f鉄"
                }
            val status =
                if (full) "§c§l満杯"
                else
                    "§e残り §c${kotlin.math.ceil((match.generatorNext[index] - match.elapsed).coerceAtLeast(0.0)).toInt()} §e秒"
            text.text(
                LegacyComponentSerializer.legacySection()
                    .deserialize("§eTier §c$roman\n$title\n$status")
            )
          }
        }
      }
    }

    // Hypixel Forge Level 3/4 spawns Emeralds at each team's base generator.
    match.config.teams.forEach { t ->
      val forgeLevel = match.upgrades[t.name]?.get("forge") ?: 0
      if (forgeLevel < 3) return@forEach
      if (match.rules.fighters.values.none { it.team == t.name && it.active }) return@forEach
      val interval = if (forgeLevel >= 4) 40.0 else 60.0
      val cap = if (forgeLevel >= 4) 4 else 2
      val next =
          match.baseEmeraldNext
              .getOrPut(t.name) { match.elapsed + interval }
              .let { minOf(it, match.elapsed + interval) }
      match.baseEmeraldNext[t.name] = next
      if (match.elapsed >= next) {
        val baseGen =
            match.config.generators
                .firstOrNull {
                  it.type in setOf("iron", "gold") &&
                      resolveBwName(it.team.orEmpty(), teamNames) == t.name
                }
                ?.point
                ?.location()
                ?: match.config.generators
                    .filter { it.type in setOf("iron", "gold") }
                    .minByOrNull { it.point.location().distanceSquared(t.spawn.location()) }
                    ?.point
                    ?.location()
        if (baseGen != null) {
          val nearby =
              baseGen.world!!
                  .getNearbyEntities(baseGen, 2.0, 2.0, 2.0)
                  .filterIsInstance<Item>()
                  .filter {
                    it.itemStack.type == Material.EMERALD &&
                        it.persistentDataContainer.get(entityKey, PersistentDataType.STRING) ==
                            match.id
                  }
                  .sumOf { it.itemStack.amount }
          if (nearby < cap) drop(match, baseGen, ItemStack(Material.EMERALD, 1), true)
        }
        match.baseEmeraldNext[t.name] = match.elapsed + interval
      }
    }
  }

  private fun ensureDisplay(
      match: BwMatch,
      index: Int,
      generator: BwGenerator,
      height: Double,
  ) {
    val existingText = match.displays[index]
    val existingFloating = match.floatingDisplays[index]
    if (existingText?.isValid == true && existingFloating?.isValid == true) return
    val defaultMapping =
        when (generator.type) {
          "diamond" -> "DIAMOND_BLOCK"
          "emerald" -> "EMERALD_BLOCK"
          else -> null
        }
    val mapping =
        files.sba.getString(
            "floating-generator.mapping.${BedWarsShop.resource(generator.type).name}"
        ) ?: defaultMapping ?: return
    val material = Material.matchMaterial(mapping) ?: return
    val point = generator.point.location().add(0.0, height, 0.0)
    if (existingFloating == null || !existingFloating.isValid) {
      val floating = point.world!!.spawn(point, ItemDisplay::class.java)
      floating.setItemStack(ItemStack(material))
      floating.billboard = Display.Billboard.FIXED
      floating.interpolationDuration = 5
      floating.interpolationDelay = 0
      floating.transformation =
          Transformation(
              Vector3f(0f, 0f, 0f),
              AxisAngle4f(),
              Vector3f(0.65f, 0.65f, 0.65f),
              AxisAngle4f(),
          )
      own(match, floating)
      match.floatingDisplays[index] = floating
    }
    if (existingText == null || !existingText.isValid) {
      val text = point.world!!.spawn(point.clone().add(0.0, 0.85, 0.0), TextDisplay::class.java)
      text.billboard = Display.Billboard.CENTER
      text.text(LegacyComponentSerializer.legacySection().deserialize(generator.type))
      own(match, text)
      match.displays[index] = text
    }
  }

  private fun createDisplays(match: BwMatch) {
    if (!files.sba.getBoolean("floating-generator.enabled", true)) return
    val height = files.sba.getDouble("floating-generator.height", 2.5)
    for ((index, generator) in match.config.generators.withIndex()) {
      if (!generator.hologramEnabled) continue
      ensureDisplay(match, index, generator, height)
    }
  }

  private fun spawnStores(match: BwMatch) {
    val specials =
        BedWarsSpecials(
            plugin,
            { id ->
              val teamName =
                  members[id]?.takeIf { it.match === match }?.team?.takeIf { it.isNotEmpty() }
                      ?: match.roster[id]
              teamName?.let { team(match, it).color }
            },
            { player ->
              members[player.uniqueId]
                  ?.let { member ->
                    match.members.values
                        .filter { !it.spectator && it.team != member.team && it.respawnAt == 0.0 }
                        .map { it.player }
                  }
                  .orEmpty()
            },
            { player, loc, material -> placeSpecial(player, loc, material) },
            { player ->
              members[player.uniqueId]?.let { it.match === match && combatReady(it) } == true
            },
            files.config.getConfigurationSection("specials"),
            { entity, owner -> own(match, entity, Bukkit.getPlayer(owner)) },
            { _, loc -> match.config.contains(loc) && !protectedArea(match, loc) },
            { error -> guarded(match) { throw error } },
            { id ->
              val teamName =
                  members[id]?.takeIf { it.match === match }?.team?.takeIf { it.isNotEmpty() }
                      ?: match.roster[id]
              teamName?.let { teamColor(match, it) } ?: "§f"
            },
            { dyeColor ->
              val teamName = match.config.teams.firstOrNull { it.color == dyeColor }?.name
              if (teamName == null) emptyList()
              else
                  match.members.values
                      .filter { combatReady(it) && it.team != teamName }
                      .map { it.player }
            },
            { match.phase == BwPhase.RUNNING },
            { _, location, material ->
              if (
                  match.phase != BwPhase.RUNNING ||
                      !match.config.contains(location) ||
                      protectedArea(match, location) ||
                      (material == Material.AIR && key(location.block) !in match.placed)
              )
                  false
              else {
                match.terrain.beforeChange(location.block)
                location.block.setType(material, false)
                if (material == Material.AIR) match.placed.remove(key(location.block))
                else match.placed.add(key(location.block))
                true
              }
            },
            { dyeColor, message ->
              val teamName = match.config.teams.firstOrNull { it.color == dyeColor }?.name
              if (teamName != null) {
                match.members.values
                    .filter { it.team == teamName }
                    .forEach { it.player.sendMessage(message) }
              }
            },
        )
    match.specials = specials
    plugin.server.pluginManager.registerEvents(specials, plugin)
    match.shop =
        BedWarsShop(plugin, specials, File(folder, "SBA/quickbuy")).also {
          plugin.server.pluginManager.registerEvents(it, plugin)
        }
    for (store in match.config.stores) {
      val storeLoc = store.point.location()
      val villager = storeLoc.world!!.spawn(storeLoc, Villager::class.java)
      villager.setRotation(storeLoc.yaw, storeLoc.pitch)
      villager.setAdult()
      villager.setAI(false)
      villager.setAware(false)
      villager.removeWhenFarAway = false
      villager.isInvulnerable = true
      villager.isSilent = true
      villager.isCollidable = false
      val npc =
          files.sba.getBoolean("npc.enabled", true) &&
              files.sba.getBoolean("replace-stores-with-npc", true)
      val label = if (store.shop == "upgradeShop.yml") "upgrade-shop" else "normal-shop"
      val storeName =
          (if (npc)
                  files.sba.getStringList("shop.$label.entity-name").joinToString(" ").ifBlank {
                    if (store.shop == "upgradeShop.yml") "TEAM UPGRADES" else "ITEM SHOP"
                  }
              else store.name)
              .replace('&', '§')
      villager.customName(LegacyComponentSerializer.legacySection().deserialize(storeName))
      villager.isCustomNameVisible = true
      villager.persistentDataContainer.set(
          NamespacedKey(plugin, "bedwars_shop"),
          PersistentDataType.STRING,
          store.shop,
      )
      own(match, villager)
    }
  }

  private fun catalog(name: String) =
      catalogs.getOrPut(name) {
        check(name.matches(Regex("[A-Za-z0-9_-]+\\.yml")))
        val source = File(folder, name)
        check(source.isFile) { "Shop file is unavailable" }
        BedWarsShopCatalog.load(source) { plugin.logger.warning(it) }
      }

  private fun nearStore(p: BwMember, upgrades: Boolean, name: String): Boolean {
    val playerLoc = p.player.location
    return p.match.config.stores.any { store ->
      val matchesType =
          store.shop == name ||
              (if (upgrades) store.shop == "upgradeShop.yml" else store.shop != "upgradeShop.yml")
      if (!matchesType) return@any false
      val loc = store.point.location()
      loc.world == playerLoc.world && loc.distanceSquared(playerLoc) <= 36.0
    }
  }

  private fun openShop(
      player: Player,
      upgrades: Boolean,
      name: String = if (upgrades) "upgradeShop.yml" else "shop.yml",
  ) {
    val p = members[player.uniqueId] ?: error("試合に参加してください")
    check(combatReady(p)) { "今は購入できません" }
    check(nearStore(p, upgrades, name)) { "ショップの近くでのみ利用できます" }
    val shopCatalog = catalog(name)
    val unbreakable = files.sba.getBoolean("disable-item-damage", true)
    p.match.shop!!.open(
        player,
        shopCatalog,
        team(p.match, p.team).color,
        { members[player.uniqueId] === p && combatReady(p) && nearStore(p, upgrades, name) },
        { _, entry -> buyUpgrade(p, entry) },
        { _, _ -> applyUpgrades(p) },
        upgrades,
        quote = { _, entry -> quote(p, entry, upgrades) },
        replaceSword = files.sba.getBoolean("replace-sword-on-upgrade", true),
        extraHeld = { who ->
          val gear = p.match.gear[who.uniqueId]
          if (gear == null) emptyList()
          else
              buildList {
                gear.armorTier?.let {
                  add("${it}_BOOTS")
                  add("${it}_LEGGINGS")
                }
                if (gear.hasShears) add("SHEARS")
                if (gear.pickaxeTier > 0) {
                  BedWarsShop.toolLadder(shopCatalog, "_PICKAXE")
                      .getOrNull(gear.pickaxeTier - 1)
                      ?.stack
                      ?.get("type")
                      ?.toString()
                      ?.let(::add)
                }
                if (gear.axeTier > 0) {
                  BedWarsShop.toolLadder(shopCatalog, "_AXE")
                      .getOrNull(gear.axeTier - 1)
                      ?.stack
                      ?.get("type")
                      ?.toString()
                      ?.let(::add)
                }
              }
        },
        unbreakable = unbreakable,
        purchasedEntry = { who, _, item ->
          val gear = p.match.gear.getOrPut(who.uniqueId) { BwPlayerGear() }
          val typeName = item.type.name
          when {
            typeName.endsWith("_BOOTS") -> {
              gear.armorTier = typeName.removeSuffix("_BOOTS")
              if (p.armorHidden) sendArmorVisibility(p, true)
            }
            typeName == "SHEARS" -> {
              gear.hasShears = true
            }
            typeName.endsWith("_PICKAXE") -> {
              val ladder = BedWarsShop.toolLadder(shopCatalog, "_PICKAXE")
              val idx = ladder.indexOfFirst {
                it.stack["type"].toString().equals(typeName, true)
              }
              if (idx >= 0) gear.pickaxeTier = maxOf(gear.pickaxeTier, idx + 1)
              else gear.pickaxeTier = maxOf(gear.pickaxeTier, 1)
            }
            typeName.endsWith("_AXE") -> {
              val ladder = BedWarsShop.toolLadder(shopCatalog, "_AXE")
              val idx = ladder.indexOfFirst {
                it.stack["type"].toString().equals(typeName, true)
              }
              if (idx >= 0) gear.axeTier = maxOf(gear.axeTier, idx + 1)
              else gear.axeTier = maxOf(gear.axeTier, 1)
            }
          }
          applyUpgrades(p)
        },
    )
  }

  private fun equipSpectator(p: BwMember) {
    p.player.inventory.clear()
    for (name in listOf("teleporter", "tracker")) {
      if (!files.sba.getBoolean("spectator.$name.enabled", true)) continue
      val material =
          Material.matchMaterial(
              files.sba.getString(
                  "spectator.$name.material",
                  if (name == "teleporter") "REPEATER" else "COMPASS",
              )!!
          ) ?: error("Invalid spectator material")
      val item = ItemStack(material)
      item.editMeta { meta ->
        meta.displayName(
            LegacyComponentSerializer.legacySection()
                .deserialize(
                    files.sba.getString("spectator.$name.name", "Players")!!.replace('&', '§')
                )
                .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE)
        )
        meta.persistentDataContainer.set(
            NamespacedKey(plugin, "bedwars_viewer"),
            PersistentDataType.STRING,
            name,
        )
      }
      p.player.inventory.setItem(
          files.sba
              .getInt("spectator.$name.slot", if (name == "teleporter") 0 else 4)
              .coerceIn(0, 8),
          item,
      )
    }
  }

  private fun combatReady(p: BwMember) =
      p.match.phase == BwPhase.RUNNING &&
          !p.spectator &&
          p.respawnAt == 0.0 &&
          !p.recovering &&
          !p.player.isDead

  private fun quote(p: BwMember, entry: BedWarsShopEntry, upgrades: Boolean): BedWarsPrice? {
    if (!upgrades) return entry.price
    val kind = entry.property
    if (kind in setOf("trap", "blindtrap", "minertrap")) {
      return trapPrice(p.match.traps[p.team]?.size ?: 0, entry.price?.resource ?: "diamond")
    }
    val current = p.match.upgrades[p.team]?.get(kind) ?: 0
    if (kind == "healpool" && current > 0) return null
    if (kind == "forge") {
      val property = entry.properties.firstOrNull().orEmpty()
      val increment = (property["add-levels"] as? Number)?.toDouble() ?: 0.5
      val max = (property["max-level"] as? Number)?.toDouble() ?: 3.0
      if (!forgeAvailable(current, increment, max)) return null
    }
    return upgradePrice(kind, current, entry.price, files.sba)
  }

  private fun buyUpgrade(p: BwMember, entry: BedWarsShopEntry): Boolean {
    if (!combatReady(p)) return false
    val kind = entry.property
    val levels = p.match.upgrades.getOrPut(p.team) { linkedMapOf() }
    val current = levels[kind] ?: 0
    val notification: String
    when (kind) {
      "protection",
      "sharpness",
      "efficiency" -> {
        val label = kind.replaceFirstChar { it.uppercaseChar() }
        if (
            current >=
                files.sba.getInt(
                    "upgrades.limit.$label",
                    if (kind == "sharpness") 1 else if (kind == "efficiency") 2 else 4,
                )
        )
            return false
        levels[kind] = current + 1
        p.match.members.values
            .filter { it.team == p.team && combatReady(it) }
            .forEach { applyUpgrades(it) }
        val jaLabel =
            when (kind) {
              "sharpness" -> "シャープネス"
              "protection" -> "防護"
              else -> "採掘速度上昇"
            }
        notification = "$jaLabel Lv.${current + 1}"
      }
      "forge" -> {
        val property = entry.properties.firstOrNull().orEmpty()
        val increment = (property["add-levels"] as? Number)?.toDouble() ?: 0.5
        val max = (property["max-level"] as? Number)?.toDouble() ?: 3.0
        if (!forgeAvailable(current, increment, max)) return false
        levels[kind] = current + 1
        notification = "フォージ Lv.${current + 1}"
      }
      "healpool" -> {
        if (current > 0) return false
        levels[kind] = 1
        notification = "ヒールプール"
      }
      "blindtrap",
      "minertrap",
      "trap" -> {
        val queue = p.match.traps.getOrPut(p.team) { mutableListOf() }
        if (queue.size >= 3) return false
        if (kind == "trap") trapEffects(entry) // Validate before queuing/debit commit.
        queue.add(entry)
        notification =
            when (kind) {
              "blindtrap" -> "盲目トラップ"
              "minertrap" -> "採掘疲労トラップ"
              else -> "トラップ"
            }
      }
      else -> return false
    }
    p.match.members.values
        .filter { it.team == p.team }
        .forEach { member ->
          member.player.sendMessage("§a${p.player.name} §eが §6$notification §eを購入しました！")
          member.player.playSound(member.player.location, Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.5f)
        }
    return true
  }

  private fun applyUpgrades(p: BwMember) {
    val levels = p.match.upgrades[p.team].orEmpty()
    for (item in p.player.inventory.contents.filterNotNull()) {
      val type = item.type.name
      val mapping =
          when {
            type.endsWith("SWORD") -> "sharpness" to org.bukkit.enchantments.Enchantment.SHARPNESS
            type.endsWith("PICKAXE") || type.endsWith("AXE") ->
                "efficiency" to org.bukkit.enchantments.Enchantment.EFFICIENCY
            type.endsWith("HELMET") ||
                type.endsWith("CHESTPLATE") ||
                type.endsWith("LEGGINGS") ||
                type.endsWith("BOOTS") ->
                "protection" to org.bukkit.enchantments.Enchantment.PROTECTION
            else -> null
          }
      if (mapping != null) {
        val targetLevel = levels[mapping.first] ?: 0
        if (targetLevel > 0 && targetLevel > item.getEnchantmentLevel(mapping.second)) {
          item.addUnsafeEnchantment(mapping.second, targetLevel)
        }
      }
    }
  }

  private fun trapEffects(entry: BedWarsShopEntry): List<PotionEffect> {
    val raw = entry.properties.firstOrNull()?.get("effects") as? List<*> ?: emptyList<Any>()
    return raw.map { effect ->
      val data = effect as? Map<*, *> ?: error("Invalid trap effect")
      val type =
          Registry.EFFECT.get(
              NamespacedKey.minecraft(data["type"].toString().lowercase(java.util.Locale.ROOT))
          ) ?: error("Invalid trap potion")
      PotionEffect(
          type,
          (data["duration"] as? Number)?.toInt() ?: error("Trap duration missing"),
          ((data["level"] as? Number)?.toInt() ?: 1) - 1,
      )
    }
  }

  private fun traps(match: BwMatch) {
    val range = files.sba.getDouble("upgrades.trap-detection-range", 7.0)
    for ((teamName, queue) in match.traps) {
      if (match.elapsed < (match.trapCooldownUntil[teamName] ?: 0.0)) continue
      if (match.rules.fighters.values.none { it.team == teamName && it.active }) continue
      val trap = queue.firstOrNull() ?: continue
      val intruder =
          match.members.values.firstOrNull {
            combatReady(it) &&
                it.team != teamName &&
                match.elapsed >= it.trapImmuneUntil &&
                it.player.location.distanceSquared(team(match, teamName).bed.location()) <=
                    range * range
          } ?: continue
      if (intruder.player.hasPotionEffect(PotionEffectType.INVISIBILITY)) {
        intruder.player.removePotionEffect(PotionEffectType.INVISIBILITY)
        updateInvisibilityArmor(intruder)
        intruder.player.sendMessage("§cトラップにかかり透明化が解除されました！")
      }
      val effects =
          when (trap.property) {
            "blindtrap" -> listOf(PotionEffect(PotionEffectType.BLINDNESS, 160, 0))
            "minertrap" -> listOf(PotionEffect(PotionEffectType.MINING_FATIGUE, 200, 0))
            else -> trapEffects(trap)
          }
      val targetTeam = trap.properties.firstOrNull()?.get("target") == "team"
      if (targetTeam)
          match.members.values
              .filter { it.team == teamName && combatReady(it) }
              .forEach { it.player.addPotionEffects(effects) }
      else intruder.player.addPotionEffects(effects)
      queue.removeAt(0)
      match.trapCooldownUntil[teamName] = match.elapsed + 20.0
      match.members.values
          .filter { it.team == teamName }
          .forEach {
            it.player.sendMessage("§c§l罠が作動しました！敵が基地に侵入しています！")
            sendTitle(it.player, "§c§lTRAP TRIGGERED!", "§e敵が基地に侵入しました", 2000L)
            it.player.playSound(it.player.location, Sound.ENTITY_ENDER_DRAGON_GROWL, 1f, 1f)
          }
    }
  }

  private fun protectedArea(match: BwMatch, location: Location): Boolean {
    val generatorRadius = files.sba.getDouble("automatic-protection.spawner-diameter", 5.0) / 2
    val teamRadius = files.sba.getDouble("automatic-protection.team-spawn-diameter", 3.0) / 2
    val storeRadius = files.sba.getDouble("automatic-protection.store-diameter", 3.0) / 2
    return match.config.generators.any {
      it.point.location().distanceSquared(location) <= generatorRadius * generatorRadius
    } ||
        match.config.teams.any {
          it.spawn.location().distanceSquared(location) <= teamRadius * teamRadius
        } ||
        match.config.stores.any {
          it.point.location().distanceSquared(location) <= storeRadius * storeRadius
        }
  }

  private fun placeSpecial(player: Player, location: Location, material: Material): Boolean {
    val p = members[player.uniqueId] ?: return false
    if (
        !combatReady(p) ||
            !p.match.config.contains(location) ||
            protectedArea(p.match, location) ||
            (material != Material.AIR && !location.block.type.isAir)
    )
        return false
    if (material == Material.AIR && key(location.block) !in p.match.placed) return false
    p.match.terrain.beforeChange(location.block)
    location.block.setType(material, false)
    p.match.placed.add(key(location.block))
    return true
  }

  private fun formatTime(seconds: Int): String {
    val s = seconds.coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
  }

  private fun show(match: BwMatch) {
    val active = match.phase == BwPhase.RUNNING
    if (
        !files.sba.getBoolean(
            if (active) "game-scoreboard.enabled" else "lobby-scoreboard.enabled",
            true,
        )
    )
        return
    display.tabHealth = files.sba.getBoolean("show-health-in-tablist", true)
    display.nameHealth = files.sba.getBoolean("show-health-under-player-name", true)
    val baseLines = mutableListOf<String>()
    when (match.phase) {
      BwPhase.RUNNING -> {
        val nextEvent = nextGeneratorEvent(match.elapsed.toInt(), configuredSchedule())
        if (nextEvent != null) {
          val label = nextEvent.first.replace("Diamond-", "§bダイヤ ").replace("Emerald-", "§2エメ ")
          baseLines.add("$label: §a${formatTime(nextEvent.second)}")
        } else {
          baseLines.add("§7経過時間: §f${formatTime(match.elapsed.toInt())}")
        }
        baseLines.add("§8 ")
      }
      BwPhase.ENDING -> {
        baseLines.add("§fマップ: §a${match.config.name}")
        baseLines.add("§6§l試合終了！")
        baseLines.add("§f復帰まで: §a${kotlin.math.ceil(match.ending.coerceAtLeast(0.0)).toInt()}秒")
      }
      BwPhase.FAILED -> {
        baseLines.add("§fマップ: §a${match.config.name}")
        baseLines.add("§c試合を中断しました")
      }
      BwPhase.WAITING,
      BwPhase.COUNTDOWN -> {
        baseLines.add("§fマップ: §a${match.config.name}")
        baseLines.add(
            "§f人数: §a${match.members.values.count { !it.spectator }}/${match.config.maxPlayers}"
        )
        baseLines.add(
            when {
              match.phase == BwPhase.COUNTDOWN ->
                  "§f開始まで: §a${kotlin.math.ceil(match.countdown).toInt()}秒"
              match.waitingForTeams -> "§c2チーム以上が必要"
              else -> "§e待機中..."
            }
        )
      }
    }
    val visuals =
        match.config.teams.map { t ->
          val code = teamColor(match, t.name)
          val initial = t.name.firstOrNull()?.uppercaseChar() ?: 'T'
          TeamVisual(t.name, teamNamedColor(match, t.name), "$code[$initial] ")
        }
    val memberTeams =
        match.members.values
            .filter { !it.spectator && it.team.isNotEmpty() }
            .associate { it.player.name to it.team }
    match.members.values.forEach { viewer ->
      val lines = baseLines.toMutableList()
      if (active) {
        match.config.teams.take(8).forEach { t ->
          val color = teamColor(match, t.name)
          val initial = t.name.firstOrNull()?.uppercaseChar() ?: 'T'
          val alive = match.rules.fighters.values.count { it.team == t.name && it.active }
          val status =
              when {
                match.rules.bed(t.name) -> "§a✓"
                alive > 0 -> "§a$alive"
                else -> "§c✗"
              }
          val self = if (!viewer.spectator && viewer.team == t.name) " §7(自分)" else ""
          lines.add("$color$initial §f${t.name}: $status$self")
        }
        val fighter = match.rules.fighters[viewer.player.uniqueId.toString()]
        if (fighter != null) {
          lines.add("§7  ")
          lines.add("§fキル: §a${fighter.kills} §7/ §f最終: §b${fighter.finalKills}")
        }
      }
      display.show(viewer.player, "§e§lBED WARS", lines)
      display.syncTeams(viewer.player, visuals, memberTeams)
    }
  }

  @EventHandler(ignoreCancelled = true)
  fun chat(event: io.papermc.paper.event.player.AsyncChatEvent) {
    if (event.player.uniqueId !in chatPlayers) return
    if (chatBridge.isAvailable()) return
    event.isCancelled = true
    val message =
        net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText()
            .serialize(event.message())
    Bukkit.getScheduler()
        .runTask(
            plugin,
            Runnable {
              val p = members[event.player.uniqueId] ?: return@Runnable
              val lobby = p.match.phase in setOf(BwPhase.WAITING, BwPhase.COUNTDOWN)
              val solo = p.match.config.mode == "solo"
              val all =
                  solo ||
                      message.startsWith(
                          files.sba.getString("chat-format.game-chat.all-chat-prefix", "@a")!!
                      )
              val path =
                  if (lobby) "chat-format.lobby-chat.format"
                  else if (p.spectator) "chat-format.game-chat.format-spectator"
                  else if (all) "chat-format.game-chat.all-chat-format"
                  else "chat-format.game-chat.format"
              val chatEnabled =
                  files.sba.getBoolean(
                      if (lobby) "chat-format.lobby-chat.enabled"
                      else "chat-format.game-chat.enabled",
                      true,
                  )
              val template =
                  (if (chatEnabled) files.sba.getString(path, "%color%%player% §8> §f%message%")!!
                      else "%color%%player% §8> §f%message%")
                      .replace('&', '§')
              val text =
                  template
                      .replace("%player%", p.player.name)
                      .replace("%team%", p.team)
                      .replace(
                          "%color%",
                          if (p.spectator || p.team.isEmpty()) "§7" else teamColor(p.match, p.team),
                      )
                      .replace(
                          "%message%",
                          if (!solo && all)
                              message.removePrefix(
                                  files.sba.getString(
                                      "chat-format.game-chat.all-chat-prefix",
                                      "@a",
                                  )!!
                              )
                          else message,
                      )
              p.match.members.values
                  .filter {
                    lobby ||
                        all ||
                        if (p.spectator) it.spectator else !it.spectator && it.team == p.team
                  }
                  .forEach { it.player.sendMessage(text) }
            },
        )
  }

  private fun teamColor(match: BwMatch, name: String): String =
      when (team(match, name).color) {
        "RED" -> "§c"
        "LIGHT_BLUE" -> "§9"
        "BLUE" -> "§1"
        "YELLOW" -> "§e"
        "LIME" -> "§a"
        "GREEN" -> "§2"
        "CYAN" -> "§b"
        "WHITE" -> "§f"
        "PINK" -> "§d"
        "LIGHT_GRAY" -> "§7"
        "GRAY" -> "§8"
        "ORANGE" -> "§6"
        "MAGENTA" -> "§d"
        "BROWN" -> "§6"
        "PURPLE" -> "§5"
        "BLACK" -> "§0"
        else -> "§f"
      }

  private fun teamNamedColor(match: BwMatch, name: String): NamedTextColor =
      when (team(match, name).color) {
        "RED" -> NamedTextColor.RED
        "LIGHT_BLUE" -> NamedTextColor.BLUE
        "BLUE" -> NamedTextColor.DARK_BLUE
        "YELLOW" -> NamedTextColor.YELLOW
        "LIME" -> NamedTextColor.GREEN
        "GREEN" -> NamedTextColor.DARK_GREEN
        "CYAN" -> NamedTextColor.AQUA
        "WHITE" -> NamedTextColor.WHITE
        "PINK" -> NamedTextColor.LIGHT_PURPLE
        "LIGHT_GRAY" -> NamedTextColor.GRAY
        "GRAY" -> NamedTextColor.DARK_GRAY
        "ORANGE" -> NamedTextColor.GOLD
        "MAGENTA" -> NamedTextColor.LIGHT_PURPLE
        "BROWN" -> NamedTextColor.GOLD
        "PURPLE" -> NamedTextColor.DARK_PURPLE
        "BLACK" -> NamedTextColor.BLACK
        else -> NamedTextColor.WHITE
      }

  @EventHandler
  fun pluginEnabled(event: PluginEnableEvent) {
    if (enabled && externalEnabled()) {
      plugin.logger.warning("External BedWars enabled; internal module stopped")
      disable()
    }
  }

  @EventHandler
  fun quit(event: PlayerQuitEvent) {
    val p = members[event.player.uniqueId] ?: return
    guarded(p.match) { leave(p) }
    // A disconnected death screen cannot block everyone else's terrain recovery.
    if (members.remove(event.player.uniqueId) != null) {
      p.match.chatSession?.removePlayer(event.player)
      chatPlayers.remove(event.player.uniqueId)
      explosion?.forget(event.player.uniqueId)
      p.match.members.remove(event.player.uniqueId)
      p.match.rules.eliminate(event.player.uniqueId.toString())
      if (p.match.phase == BwPhase.RUNNING) {
        handleTeamEliminationCheck(p.match, p.team)
        if (!p.spectator && p.match.rules.bed(p.team))
            rejoin[event.player.uniqueId] = Triple(p.match.config.name, p.match.id, p.team)
        if (p.match.rules.canFinish()) finish(p.match, p.match.rules.winner())
      }
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun damage(event: EntityDamageEvent) {
    val victim = event.entity as? Player
    val p = victim?.let { members[it.uniqueId] }
    val damager = (event as? EntityDamageByEntityEvent)?.damager
    val attackId =
        when (damager) {
          is Player -> damager.uniqueId
          is Fireball ->
              damager.persistentDataContainer.get(ownerKey, PersistentDataType.STRING)?.let {
                runCatching { UUID.fromString(it) }.getOrNull()
              } ?: (damager.shooter as? Player)?.uniqueId
          is Projectile ->
              (damager.shooter as? Player)?.uniqueId
                  ?: damager.persistentDataContainer.get(ownerKey, PersistentDataType.STRING)?.let {
                    runCatching { UUID.fromString(it) }.getOrNull()
                  }
          else ->
              damager?.persistentDataContainer?.get(ownerKey, PersistentDataType.STRING)?.let {
                runCatching { UUID.fromString(it) }.getOrNull()
              }
        }
    val attacker = attackId?.let { members[it] }
    if (p == null) {
      if (
          event.entity is Fireball &&
              event.entity.persistentDataContainer.has(entityKey, PersistentDataType.STRING) &&
              damager is Player &&
              attacker != null &&
              combatReady(attacker) &&
              event.entity.persistentDataContainer.get(entityKey, PersistentDataType.STRING) ==
                  attacker.match.id
      ) {
        event.entity.persistentDataContainer.set(
            ownerKey,
            PersistentDataType.STRING,
            attacker.player.uniqueId.toString(),
        )
        (event.entity as Fireball).shooter = attacker.player
        return
      }
      if (
          (event.entity is IronGolem || event.entity is Silverfish) &&
              event.entity.persistentDataContainer.has(entityKey, PersistentDataType.STRING)
      ) {
        val mobMatchId =
            event.entity.persistentDataContainer.get(entityKey, PersistentDataType.STRING)
        val ownerId =
            event.entity.persistentDataContainer.get(ownerKey, PersistentDataType.STRING)?.let {
              runCatching { UUID.fromString(it) }.getOrNull()
            }
        val ownerTeam =
            if (attacker != null && mobMatchId == attacker.match.id) {
              ownerId?.let { id ->
                members[id]
                    ?.takeIf { it.match === attacker.match }
                    ?.team
                    ?.takeIf {
                      it.isNotEmpty()
                    } ?: attacker.match.roster[id]
              }
            } else null
        if (
            attacker == null ||
                mobMatchId != attacker.match.id ||
                ownerTeam == null ||
                attacker.team == ownerTeam ||
                !combatReady(attacker)
        )
            event.isCancelled = true
      } else if (
          attacker != null ||
              event.entity.persistentDataContainer.has(entityKey, PersistentDataType.STRING)
      )
          event.isCancelled = true
      return
    }
    val directPlayerAttack = damager is Player
    val damagerMatchId = damager?.persistentDataContainer?.get(entityKey, PersistentDataType.STRING)
    val attackerTeam =
        attacker?.takeIf { it.match === p.match }?.team?.takeIf { it.isNotEmpty() }
            ?: if (damagerMatchId == p.match.id) attackId?.let { p.match.roster[it] } else null
    if (
        !combatReady(p) ||
            p.protectedUntil > System.currentTimeMillis() ||
            damager != null &&
                (attackerTeam == null ||
                    (directPlayerAttack &&
                        (attacker == null ||
                            attacker.match !== p.match ||
                            !combatReady(attacker))) ||
                    attacker !== p && attackerTeam == p.team && !setting(p.match, "friendlyfire"))
    ) {
      event.isCancelled = true
      return
    }
    if (
        attacker === p &&
            (damager is Fireball &&
                !files.config.getBoolean("specials.throwable-fireball.damage-thrower", true) ||
                damager is TNTPrimed &&
                    !files.config.getBoolean("specials.auto-igniteable-tnt.damage-placer", true))
    ) {
      event.isCancelled = true
      return
    }
    if (
        attackId != null &&
            attackId != p.player.uniqueId &&
            attackerTeam != null &&
            attackerTeam != p.team
    ) {
      if (attacker != null) attacker.protectedUntil = 0L
      p.attacker = attackId
      p.attackedAt = System.currentTimeMillis()
      if (p.player.hasPotionEffect(PotionEffectType.INVISIBILITY)) {
        p.player.removePotionEffect(PotionEffectType.INVISIBILITY)
        updateInvisibilityArmor(p)
        p.player.sendMessage("§c攻撃を受けたため透明化が解除されました！")
      }
      if (attacker != null && damager is Arrow && event.finalDamage < victim.health) {
        val remainingHp =
            kotlin.math.ceil((victim.health - event.finalDamage).coerceAtLeast(0.0)).toInt()
        attacker.player.sendMessage(
            "${teamColor(p.match, p.team)}${victim.name} §eの残り体力: §c$remainingHp HP"
        )
        attacker.player.playSound(
            attacker.player.location,
            Sound.ENTITY_EXPERIENCE_ORB_PICKUP,
            0.8f,
            1.2f,
        )
      }
    }
    if (event.finalDamage >= victim.health || event.cause == EntityDamageEvent.DamageCause.VOID) {
      event.isCancelled = true
      val isVoid = event.cause == EntityDamageEvent.DamageCause.VOID
      val credited =
          attackId?.takeIf { id ->
            val teamOfId =
                members[id]?.takeIf { it.match === p.match }?.team?.takeIf { it.isNotEmpty() }
                    ?: p.match.roster[id]
            id != p.player.uniqueId && teamOfId != null && teamOfId != p.team
          } ?: p.attacker?.takeIf { System.currentTimeMillis() - p.attackedAt <= 10_000 }
      guarded(p.match) { death(p, credited, voidDeath = isVoid) }
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  fun realDeath(event: PlayerDeathEvent) {
    val p = members[event.entity.uniqueId] ?: return
    event.drops.clear()
    event.droppedExp = 0
    event.keepInventory = true
    event.keepLevel = true
    event.deathMessage(null)
    guarded(p.match) { death(p, event.entity.killer?.uniqueId) }
  }

  @EventHandler(ignoreCancelled = true)
  fun food(event: FoodLevelChangeEvent) {
    if (event.entity.uniqueId in members && files.config.getBoolean("disable-hunger", true))
        event.isCancelled = true
  }

  @EventHandler(ignoreCancelled = true)
  fun durability(event: PlayerItemDamageEvent) {
    if (event.player.uniqueId in members && files.sba.getBoolean("disable-item-damage", true))
        event.isCancelled = true
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun move(event: PlayerMoveEvent) {
    val p = members[event.player.uniqueId] ?: return
    if (p.recovering || event is PlayerTeleportEvent) return
    if (p.match.phase == BwPhase.RUNNING && !p.match.config.contains(event.to)) {
      if (p.spectator || p.respawnAt > 0) {
        val specLoc = p.match.config.spec.location()
        if (
            shouldReturnToLobby(
                event.to.world?.name.orEmpty(),
                event.to.y,
                p.match.config.contains(specLoc),
                specLoc.world?.name.orEmpty(),
                specLoc.y,
                event.to.world?.minHeight ?: -64,
            )
        ) {
          event.to = specLoc
        }
      } else
          guarded(p.match) {
            death(
                p,
                p.attacker?.takeIf { System.currentTimeMillis() - p.attackedAt <= 10_000 },
                voidDeath = true,
            )
          }
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun teleport(event: PlayerTeleportEvent) {
    val p = members[event.player.uniqueId]
    if (p == null) {
      if (
          event.cause == PlayerTeleportEvent.TeleportCause.ENDER_PEARL && arenaAt(event.to) != null
      ) {
        event.isCancelled = true
      }
      return
    }
    if (p.recovering || event.cause == PlayerTeleportEvent.TeleportCause.PLUGIN) return
    if (!combatReady(p) || !p.match.config.contains(event.to)) event.isCancelled = true
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun command(event: PlayerCommandPreprocessEvent) {
    val p = members[event.player.uniqueId] ?: return
    val name = event.message.substringBefore(' ').removePrefix("/").substringAfter(':').lowercase()
    if (
        name !in setOf("bw", "bedwars", "bwparty", "party", "shout") &&
            !chatBridge.isChatCommand(name)
    )
        event.isCancelled = true
    else if (name == "shout") {
      event.isCancelled = true
      val message = event.message.substringAfter(' ', "")
      runCatching { shout(event.player, message) }
          .onFailure { event.player.sendMessage(it.message ?: "発言できません") }
    }
  }

  @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
  fun place(event: BlockPlaceEvent) {
    val p = members[event.player.uniqueId]
    val match = p?.match ?: arenaAt(event.block.location) ?: return
    if (
        p == null ||
            !combatReady(p) ||
            !match.config.contains(event.block.location) ||
            protectedArea(match, event.block.location)
    ) {
      event.isCancelled = true
      return
    }
    guarded(match) { match.terrain.beforeReplaced(event.blockReplacedState) }
    if (match.phase != BwPhase.RUNNING) event.isCancelled = true
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  fun placed(event: BlockPlaceEvent) {
    val p = members[event.player.uniqueId] ?: return
    if (!combatReady(p)) return
    val block = event.block
    if (block.type.isAir) return
    p.match.placed.add(key(block))
    if (block.type == Material.SPONGE) {
      val world = block.world
      val matchId = p.match.id
      var soaked = false
      for (dx in -3..3) for (dy in -3..3) for (dz in -3..3) {
        val target = world.getBlockAt(block.x + dx, block.y + dy, block.z + dz)
        if (target.type == Material.WATER && p.match.config.contains(target.location)) {
          p.match.terrain.beforeChange(target)
          target.setType(Material.AIR, false)
          p.match.placed.remove(key(target))
          soaked = true
        }
      }
      if (soaked) {
        world.playSound(block.location, Sound.ENTITY_PLAYER_SPLASH, 0.8f, 1.2f)
        world.spawnParticle(
            Particle.CLOUD,
            block.location.add(0.5, 0.5, 0.5),
            12,
            1.2,
            0.8,
            1.2,
            0.05,
        )
      }
      Bukkit.getScheduler()
          .runTaskLater(
              plugin,
              Runnable {
                if (
                    p.match.id == matchId &&
                        p.match.phase == BwPhase.RUNNING &&
                        block.type == Material.SPONGE
                ) {
                  block.setType(Material.AIR, false)
                  p.match.placed.remove(key(block))
                }
              },
              10L,
          )
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun breakBlock(event: BlockBreakEvent) {
    val p = members[event.player.uniqueId]
    val match = p?.match ?: arenaAt(event.block.location) ?: return
    if (p == null || !combatReady(p) || !match.config.contains(event.block.location)) {
      event.isCancelled = true
      return
    }
    val bed =
        if (event.block.blockData is Bed) {
          match.config.teams.firstOrNull { t ->
            if (!match.rules.bed(t.name)) return@firstOrNull false
            val original = t.bed.location().block
            original == event.block ||
                (original.blockData as? Bed)?.let { data ->
                  original.getRelative(
                      if (data.part == Bed.Part.FOOT) data.facing else data.facing.oppositeFace
                  ) == event.block
                } == true
          }
        } else null
    if (bed != null) {
      event.isCancelled = true
      guarded(match) {
        if (match.rules.destroyBed(bed.name, p.team)) {
          removeBed(match, bed)
          val eventId = "${match.id}:bed:${bed.name}"
          stats.record(
              p.player.uniqueId,
              eventId,
              mapOf(
                  BedWarsStat.BEDS to 1,
                  BedWarsStat.SCORE to files.config.getInt("statistics.scores.bed-destroy", 30),
              ),
              p.player.name,
          )
          reward(p.player.uniqueId, eventId, "bed-destroy")
          val breakerColor = teamColor(match, p.team)
          val bedColor = teamColor(match, bed.name)
          broadcast(
              match,
              "$bedColor${bed.name} §eのベッドが $breakerColor${p.player.name} §eによって破壊されました！",
          )
          match.members.values.forEach { member ->
            if (member.team == bed.name) {
              sendTitle(member.player, "§c§lベッド破壊！", "§fもうリスポーンできません！", 2500L)
              member.player.playSound(member.player.location, Sound.ENTITY_WITHER_DEATH, 1f, 1f)
            } else {
              member.player.playSound(
                  member.player.location,
                  Sound.ENTITY_ENDER_DRAGON_GROWL,
                  0.8f,
                  1.0f,
              )
            }
          }
        } else if (bed.name == p.team) {
          p.player.sendMessage("§c自分のチームのベッドは破壊できません！")
        }
      }
      return
    }
    if (
        key(event.block) !in match.placed &&
            event.block.type in setOf(Material.CHEST, Material.TRAPPED_CHEST, Material.ENDER_CHEST)
    ) {
      event.isCancelled = true
      return
    }
    val listed = event.block.type.name in files.config.getStringList("breakable.blocks")
    val allowedMap =
        files.config.getBoolean("breakable.enabled") &&
            if (files.config.getBoolean("breakable.asblacklist")) !listed else listed
    if (
        key(event.block) !in match.placed && !allowedMap ||
            protectedArea(match, event.block.location)
    ) {
      event.isCancelled = true
      return
    }
    guarded(match) {
      match.terrain.beforeChange(event.block)
      match.placed.remove(key(event.block))
    }
    if (match.phase != BwPhase.RUNNING) event.isCancelled = true
  }

  private fun arenaAt(location: Location) =
      matches.values.firstOrNull {
        it.config.contains(location) &&
            (it.phase != BwPhase.WAITING ||
                files.config.getBoolean("preventArenaFromGriefing", true))
      }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun explode(event: EntityExplodeEvent) {
    val entityMatchId =
        event.entity.persistentDataContainer.get(entityKey, PersistentDataType.STRING)
    val match = arenaAt(event.location)
    if (match == null) {
      if (entityMatchId != null) {
        event.isCancelled = true
        event.blockList().clear()
      } else {
        event.blockList().removeIf { arenaAt(it.location) != null }
      }
      return
    }
    if (match.phase != BwPhase.RUNNING || entityMatchId != match.id) {
      event.isCancelled = true
      return
    }
    val exceptions = files.config.getStringList("destroy-placed-blocks-by-explosion-except").toSet()
    val isFireball = event.entity is Fireball
    val origin = event.location
    val world = origin.world
    event.blockList().removeIf {
      val name = it.type.name
      val blastProof =
          name == "OBSIDIAN" ||
              name == "WATER" ||
              name == "GLASS" ||
              name.endsWith("_STAINED_GLASS") ||
              (isFireball && name == "END_STONE")
      val shielded =
          world != null &&
              isShieldedByGlass(origin.x, origin.y, origin.z, it.x, it.y, it.z) { bx, by, bz ->
                val matName = world.getBlockAt(bx, by, bz).type.name
                matName == "GLASS" || matName.endsWith("_STAINED_GLASS")
              }
      !match.config.contains(it.location) ||
          !files.config.getBoolean("destroy-placed-blocks-by-explosion", true) ||
          key(it) !in match.placed ||
          name in exceptions ||
          blastProof ||
          shielded ||
          protectedArea(match, it.location)
    }
    event.yield = 0f
    guarded(match) {
      event.blockList().forEach {
        match.terrain.beforeChange(it)
        match.placed.remove(key(it))
      }
    }
    if (match.phase != BwPhase.RUNNING) event.isCancelled = true
  }

  @EventHandler(ignoreCancelled = true)
  fun blockExplosion(event: BlockExplodeEvent) {
    if (arenaAt(event.block.location) != null) {
      event.isCancelled = true
    } else {
      event.blockList().removeIf { arenaAt(it.location) != null }
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun pickup(event: EntityPickupItemEvent) {
    val p = members[event.entity.uniqueId]
    val tagged = event.item.persistentDataContainer.get(entityKey, PersistentDataType.STRING)
    if (p == null) {
      if (tagged != null) event.isCancelled = true
      return
    }
    if (!combatReady(p) || tagged != p.match.id) {
      event.isCancelled = true
      return
    }
    if (
        event.entity is Player &&
            event.item.itemStack.type.name.let { it.endsWith("_SWORD") && it != "WOODEN_SWORD" }
    ) {
      cleanupWoodenSword(p)
    }
    if (files.config.getBoolean("reset-full-spawner-countdown-after-picking", true)) {
      p.match.config.generators.forEachIndexed { i, g ->
        if (
            p.match.generatorFull[i] &&
                g.point.location().distanceSquared(event.item.location) <= 4.0 &&
                event.item.itemStack.type == BedWarsShop.resource(g.type)
        ) {
          val cap = generatorCap(g, p.match.generatorTier[i])
          val remaining =
              nearbyResourceCount(p.match, g) - (event.item.itemStack.amount - event.remaining)
          if (cap >= 0 && remaining < cap) {
            p.match.generatorFull[i] = false
            p.match.generatorNext[i] = p.match.elapsed + resourceInterval(p.match, i)
          }
        }
      }
    }
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  fun splitPickup(event: EntityPickupItemEvent) {
    val player = event.entity as? Player ?: return
    val p = members[player.uniqueId] ?: return
    if (
        !combatReady(p) ||
            !event.item.persistentDataContainer.has(splitterKey, PersistentDataType.BYTE)
    )
        return
    event.item.persistentDataContainer.remove(splitterKey)
    val picked = event.item.itemStack.clone().also { it.amount -= event.remaining }
    if (picked.amount <= 0) return
    val near =
        p.match.members.values.filter {
          it !== p &&
              combatReady(it) &&
              it.team == p.team &&
              withinSplitterCube(
                  it.player.location.x - player.location.x,
                  it.player.location.y - player.location.y,
                  it.player.location.z - player.location.z,
              )
        }
    Bukkit.getScheduler()
        .runTask(
            plugin,
            Runnable {
              if (members[player.uniqueId] !== p || !combatReady(p)) return@Runnable
              near
                  .filter { members[it.player.uniqueId] === it && combatReady(it) }
                  .forEach { member ->
                    member.player.inventory.addItem(picked.clone()).values.forEach {
                      drop(p.match, member.player.location, it)
                    }
                  }
            },
        )
  }

  @EventHandler(ignoreCancelled = true)
  fun dropItem(event: PlayerDropItemEvent) {
    val p = members[event.player.uniqueId] ?: return
    val droppedType = event.itemDrop.itemStack.type
    val allowed =
        if (files.sba.contains("allowed-item-drops")) {
          droppedType.name in files.sba.getStringList("allowed-item-drops")
        } else {
          !isRestrictedContainerItem(droppedType)
        }
    if (!combatReady(p) || (files.sba.getBoolean("block-item-drops", true) && !allowed))
        event.isCancelled = true
    else {
      own(p.match, event.itemDrop)
      if (droppedType.name.endsWith("_SWORD")) ensureWoodenSword(p)
    }
  }

  private fun cleanupWoodenSword(p: BwMember) {
    Bukkit.getScheduler()
        .runTask(
            plugin,
            Runnable {
              if (members[p.player.uniqueId] !== p || !combatReady(p)) return@Runnable
              val hasUpgrade =
                  (p.player.inventory.storageContents.filterNotNull() +
                          listOf(p.player.inventory.itemInOffHand))
                      .any {
                        val n = it.type.name
                        n.endsWith("_SWORD") && n != "WOODEN_SWORD"
                      }
              if (hasUpgrade) {
                p.player.inventory.storageContents.forEachIndexed { index, item ->
                  if (item?.type == Material.WOODEN_SWORD) p.player.inventory.setItem(index, null)
                }
                if (p.player.inventory.itemInOffHand.type == Material.WOODEN_SWORD) {
                  p.player.inventory.setItemInOffHand(null)
                }
                applyUpgrades(p)
              }
            },
        )
  }

  private fun ensureWoodenSword(p: BwMember) {
    Bukkit.getScheduler()
        .runTask(
            plugin,
            Runnable {
              if (members[p.player.uniqueId] !== p || !combatReady(p)) return@Runnable
              val hasSword =
                  p.player.inventory.storageContents.any {
                    it?.type?.name?.endsWith("_SWORD") == true
                  } || p.player.inventory.itemInOffHand.type.name.endsWith("_SWORD")
              if (!hasSword) {
                val sword =
                    ItemStack(Material.WOODEN_SWORD).also {
                      makeUnbreakable(it, files.sba.getBoolean("disable-item-damage", true))
                    }
                if (p.player.inventory.getItem(0) == null) p.player.inventory.setItem(0, sword)
                else p.player.inventory.addItem(sword)
                applyUpgrades(p)
              }
            },
        )
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  fun interact(event: PlayerInteractEvent) {
    val p = members[event.player.uniqueId]
    val block = event.clickedBlock
    if (p == null) {
      if (
          block != null &&
              event.action == Action.RIGHT_CLICK_BLOCK &&
              event.hand == EquipmentSlot.HAND &&
              event.useInteractedBlock() != Event.Result.DENY &&
              block.state is org.bukkit.block.Sign
      ) {
        val signsFile = File(folder, "sign.yml")
        if (signsFile.isFile) {
          runCatching {
                val yaml = YamlConfiguration().also { it.load(signsFile) }
                yaml
                    .getMapList("sign")
                    .firstOrNull { (it["location"] as? Location)?.block == block }
                    ?.get("name")
                    ?.toString()
              }
              .onFailure {
                plugin.logger.warning("BedWars sign.yml load failed (${it.javaClass.simpleName})")
              }
              .getOrNull()
              ?.let { name ->
                event.isCancelled = true
                runCatching { commandJoin(event.player, name) }
                    .onFailure { event.player.sendMessage("BedWars: ${it.message}") }
              }
        }
      }
      if (
          block != null &&
              arenaAt(block.location) != null &&
              event.useInteractedBlock() != Event.Result.DENY
      )
          event.isCancelled = true
      return
    }
    if (p.recovering) return
    if (!combatReady(p)) {
      event.isCancelled = true
      val isRightClick =
          event.action in setOf(Action.RIGHT_CLICK_AIR, Action.RIGHT_CLICK_BLOCK) &&
              (event.hand == null || event.hand == EquipmentSlot.HAND)
      if (!isRightClick) return
      val lobbyAction =
          event.item
              ?.itemMeta
              ?.persistentDataContainer
              ?.get(lobbyItemKey, PersistentDataType.STRING)
      if (
          lobbyAction != null &&
              !p.spectator &&
              p.match.phase in setOf(BwPhase.WAITING, BwPhase.COUNTDOWN)
      ) {
        when (lobbyAction) {
          "team" -> openTeamSelector(p)
          "leave" -> commandLeave(event.player)
        }
        return
      }
      if (
          p.spectator &&
              event.item
                  ?.itemMeta
                  ?.persistentDataContainer
                  ?.has(NamespacedKey(plugin, "bedwars_viewer"), PersistentDataType.STRING) == true
      ) {
        display.openSpectators(
            event.player,
            p.match.members.values.filter { combatReady(it) }.map { it.player },
        ) { spectator, target ->
          val active = members[target.uniqueId]
          if (
              members[spectator.uniqueId] === p &&
                  p.spectator &&
                  active != null &&
                  active.match === p.match &&
                  combatReady(active)
          )
              spectator.teleport(target.location)
        }
      }
      return
    }
    if (
        event.action != Action.RIGHT_CLICK_BLOCK ||
            event.useInteractedBlock() == Event.Result.DENY ||
            (event.hand != null && event.hand != EquipmentSlot.HAND)
    )
        return
    if (block?.type == Material.ENDER_CHEST) {
      event.isCancelled = true
      if (!p.match.config.contains(block.location)) return
      val chest =
          p.match.enderChests.getOrPut(p.player.uniqueId) {
            val holder = EnderChestHolder(p.match.id, p.player.uniqueId)
            Bukkit.createInventory(holder, 27, Component.text("エンダーチェスト")).also {
              holder.contents = it
            }
          }
      event.player.openInventory(chest)
      event.player.playSound(block.location, Sound.BLOCK_ENDER_CHEST_OPEN, 0.7f, 1.0f)
    } else if (block?.state is Container) {
      if (!p.match.config.contains(block.location)) {
        event.isCancelled = true
      } else {
        if (
            key(block) !in p.match.placed &&
                block.type in setOf(Material.CHEST, Material.TRAPPED_CHEST)
        ) {
          val ownerTeam =
              p.match.config.teams
                  .minByOrNull { t ->
                    minOf(
                        t.spawn.location().distanceSquared(block.location),
                        t.bed.location().distanceSquared(block.location),
                    )
                  }
                  ?.takeIf { t ->
                    minOf(
                        t.spawn.location().distanceSquared(block.location),
                        t.bed.location().distanceSquared(block.location),
                    ) <= 400.0
                  }
          if (
              ownerTeam != null &&
                  ownerTeam.name != p.team &&
                  p.match.rules.fighters.values.any { it.team == ownerTeam.name && it.active }
          ) {
            event.isCancelled = true
            event.player.sendMessage("§cこのチームのチェストは全滅するまで開けません！")
            return
          }
        }
        guarded(p.match) { p.match.terrain.beforeChange(block) }
      }
    } else if (block != null && p.match.config.contains(block.location))
        guarded(p.match) { p.match.terrain.beforeChange(block) }
  }

  @EventHandler(ignoreCancelled = true)
  fun entityInteract(event: PlayerInteractEntityEvent) {
    val p = members[event.player.uniqueId]
    if (p == null) {
      if (event.rightClicked.persistentDataContainer.has(entityKey, PersistentDataType.STRING))
          event.isCancelled = true
      return
    }
    val store =
        event.rightClicked.persistentDataContainer.get(
            NamespacedKey(plugin, "bedwars_shop"),
            PersistentDataType.STRING,
        )
    if (store != null) {
      event.isCancelled = true
      if (
          event.hand != EquipmentSlot.HAND ||
              !combatReady(p) ||
              event.rightClicked.persistentDataContainer.get(
                  entityKey,
                  PersistentDataType.STRING,
              ) != p.match.id
      )
          return
      guarded(p.match) {
        check(
            event.rightClicked.persistentDataContainer.get(entityKey, PersistentDataType.STRING) ==
                p.match.id
        )
        openShop(event.player, store == "upgradeShop.yml", store)
      }
    } else event.isCancelled = true
  }

  @EventHandler(ignoreCancelled = true)
  fun openInventory(event: InventoryOpenEvent) {
    val location = event.inventory.location
    if (location == null) {
      val p = members[event.player.uniqueId] ?: return
      val inventory = event.inventory
      if (
          inventory.type != InventoryType.CRAFTING &&
              !BedWarsShop.isMenu(inventory) &&
              !display.isMenu(inventory) &&
              !isOwnEnderChest(p, inventory)
      )
          event.isCancelled = true
      return
    }
    val match = arenaAt(location)
    val p = members[event.player.uniqueId]
    if (p != null && (match == null || match !== p.match)) {
      event.isCancelled = true
      return
    }
    if (match == null) return
    if (p == null || p.match !== match || !combatReady(p) || event.inventory.holder is Entity)
        event.isCancelled = true
    else if (location.block.state is Container)
        guarded(match) { match.terrain.beforeChange(location.block) }
  }

  @EventHandler(ignoreCancelled = true)
  fun armorStand(event: PlayerArmorStandManipulateEvent) {
    if (event.player.uniqueId in members || arenaAt(event.rightClicked.location) != null)
        event.isCancelled = true
  }

  @EventHandler(ignoreCancelled = true)
  fun hanging(event: org.bukkit.event.hanging.HangingBreakEvent) {
    if (arenaAt(event.entity.location) != null) event.isCancelled = true
  }

  @EventHandler(ignoreCancelled = true)
  fun fade(event: BlockFadeEvent) {
    if (arenaAt(event.block.location) != null) event.isCancelled = true
  }

  @EventHandler(ignoreCancelled = true)
  fun spread(event: BlockSpreadEvent) {
    if (arenaAt(event.block.location) != null) event.isCancelled = true
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun click(event: InventoryClickEvent) {
    val p = members[event.whoClicked.uniqueId]
    if (p == null) {
      if (event.view.topInventory.location?.let { arenaAt(it) } != null) event.isCancelled = true
      return
    }
    if (!combatReady(p)) {
      event.isCancelled = true
      return
    }
    if (
        event.slotType == InventoryType.SlotType.ARMOR &&
            files.sba.getBoolean("disable-armor-inventory-movement", true)
    )
        event.isCancelled = true
    if (
        event.view.topInventory.type in setOf(InventoryType.CRAFTING, InventoryType.WORKBENCH) &&
            event.slotType == InventoryType.SlotType.RESULT &&
            !setting(p.match, "allow-crafting")
    )
        event.isCancelled = true
    val top = event.view.topInventory
    val chest =
        top.type in
            setOf(
                InventoryType.CHEST,
                InventoryType.BARREL,
                InventoryType.ENDER_CHEST,
                InventoryType.SHULKER_BOX,
            )
    if (chest && files.sba.getBoolean("block-players-putting-certain-items-onto-chest", true)) {
      val movingIntoChest =
          when {
            event.isShiftClick && event.clickedInventory !== top ->
                isRestrictedContainerItem(event.currentItem?.type)
            event.clickedInventory === top && event.click == ClickType.SWAP_OFFHAND ->
                isRestrictedContainerItem(event.whoClicked.inventory.itemInOffHand.type)
            event.clickedInventory === top && event.hotbarButton >= 0 ->
                isRestrictedContainerItem(
                    event.whoClicked.inventory.getItem(event.hotbarButton)?.type
                )
            event.clickedInventory === top -> isRestrictedContainerItem(event.cursor.type)
            event.action == InventoryAction.COLLECT_TO_CURSOR ->
                isRestrictedContainerItem(event.cursor.type)
            else -> false
          }
      if (movingIntoChest) {
        event.isCancelled = true
        return
      }
      val placedSwordIntoChest =
          (event.clickedInventory === top &&
              (event.cursor.type.name.endsWith("_SWORD") ||
                  (event.hotbarButton >= 0 &&
                      event.whoClicked.inventory
                          .getItem(event.hotbarButton)
                          ?.type
                          ?.name
                          ?.endsWith("_SWORD") == true) ||
                  (event.click == ClickType.SWAP_OFFHAND &&
                      event.whoClicked.inventory.itemInOffHand.type.name.endsWith("_SWORD")))) ||
              (event.isShiftClick &&
                  event.clickedInventory !== top &&
                  event.currentItem?.type?.name?.endsWith("_SWORD") == true)
      if (placedSwordIntoChest) ensureWoodenSword(p)
      val tookUpgradedSword =
          event.clickedInventory === top &&
              event.currentItem?.type?.name?.let {
                it.endsWith("_SWORD") && it != "WOODEN_SWORD"
              } == true
      if (tookUpgradedSword) cleanupWoodenSword(p)
    }
  }

  private fun isOwnEnderChest(p: BwMember, inventory: Inventory): Boolean {
    val holder = inventory.holder as? EnderChestHolder ?: return false
    return holder.matchId == p.match.id && holder.owner == p.player.uniqueId
  }

  private fun isRestrictedContainerItem(material: Material?): Boolean {
    val name = material?.name ?: return false
    return name == "WOODEN_SWORD" ||
        name == "SHEARS" ||
        name == "COMPASS" ||
        name.endsWith("HELMET") ||
        name.endsWith("CHESTPLATE") ||
        name.endsWith("LEGGINGS") ||
        name.endsWith("BOOTS") ||
        name.endsWith("PICKAXE") ||
        name.endsWith("AXE")
  }

  @EventHandler(ignoreCancelled = true)
  fun drag(event: InventoryDragEvent) {
    val p = members[event.whoClicked.uniqueId]
    if (p == null) {
      if (event.view.topInventory.location?.let { arenaAt(it) } != null) event.isCancelled = true
      return
    }
    if (!combatReady(p)) {
      event.isCancelled = true
      return
    }
    val top = event.view.topInventory
    val intoTop = event.rawSlots.any { it < top.size }
    if (!intoTop) return
    val isChest =
        top.type in
            setOf(
                InventoryType.CHEST,
                InventoryType.BARREL,
                InventoryType.ENDER_CHEST,
                InventoryType.SHULKER_BOX,
            )
    if (isChest && !BedWarsShop.isMenu(top) && !display.isMenu(top)) {
      if (
          files.sba.getBoolean("block-players-putting-certain-items-onto-chest", true) &&
              isRestrictedContainerItem(event.oldCursor.type)
      ) {
        event.isCancelled = true
      } else if (event.oldCursor.type.name.endsWith("_SWORD")) {
        ensureWoodenSword(p)
      }
    } else {
      event.isCancelled = true
    }
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  fun blockDropItem(event: BlockDropItemEvent) {
    val p = members[event.player.uniqueId] ?: return
    if (p.match.phase == BwPhase.RUNNING) {
      event.items.forEach { own(p.match, it) }
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun consume(event: PlayerItemConsumeEvent) {
    val p = members[event.player.uniqueId] ?: return
    if (!combatReady(p)) {
      event.isCancelled = true
      return
    }
    if (event.item.type == Material.MILK_BUCKET) {
      event.isCancelled = true
      val hand = event.hand
      val handItem =
          if (hand == EquipmentSlot.HAND) p.player.inventory.itemInMainHand
          else p.player.inventory.itemInOffHand
      if (handItem.amount <= 1) {
        if (hand == EquipmentSlot.HAND) p.player.inventory.setItemInMainHand(null)
        else p.player.inventory.setItemInOffHand(null)
      } else {
        handItem.amount -= 1
      }
      p.trapImmuneUntil = p.match.elapsed + 30.0
      p.player.playSound(p.player.location, Sound.ENTITY_GENERIC_DRINK, 1f, 1f)
      p.player.sendMessage("§bマジックミルクを使用しました！30秒間トラップを無効化します。")
      return
    }
    if (event.item.type != Material.POTION) return
    Bukkit.getScheduler()
        .runTask(
            plugin,
            Runnable {
              if (members[p.player.uniqueId] !== p) return@Runnable
              p.player.inventory.storageContents.forEachIndexed { index, item ->
                if (item?.type == Material.GLASS_BOTTLE) p.player.inventory.setItem(index, null)
              }
              if (p.player.inventory.itemInOffHand.type == Material.GLASS_BOTTLE) {
                p.player.inventory.setItemInOffHand(null)
              }
            },
        )
  }

  @EventHandler(ignoreCancelled = true)
  fun bedEnter(event: PlayerBedEnterEvent) {
    if (event.player.uniqueId in members) event.isCancelled = true
  }

  @EventHandler(ignoreCancelled = true)
  fun launch(event: ProjectileLaunchEvent) {
    val player = (event.entity.shooter as? Player) ?: return
    val p = members[player.uniqueId] ?: return
    if (!combatReady(p)) {
      event.isCancelled = true
      return
    }
    own(p.match, event.entity, player)
  }

  @EventHandler
  fun egg(event: PlayerEggThrowEvent) {
    if (event.player.uniqueId in members) event.isHatching = false
  }

  @EventHandler
  fun mobDeath(event: EntityDeathEvent) {
    if (event.entity.persistentDataContainer.has(entityKey, PersistentDataType.STRING)) {
      event.drops.clear()
      event.droppedExp = 0
    }
  }

  @EventHandler(ignoreCancelled = true)
  fun arrowPickup(event: PlayerPickupArrowEvent) {
    val tagged =
        event.arrow.persistentDataContainer.get(entityKey, PersistentDataType.STRING) ?: return
    val p = members[event.player.uniqueId]
    if (p == null || !combatReady(p) || p.match.id != tagged) event.isCancelled = true
  }

  @EventHandler(ignoreCancelled = true)
  fun splash(event: PotionSplashEvent) {
    val tagged =
        event.potion.persistentDataContainer.get(entityKey, PersistentDataType.STRING) ?: return
    event.affectedEntities.forEach { target ->
      if (members[target.uniqueId]?.match?.id != tagged) event.setIntensity(target, 0.0)
    }
  }

  @EventHandler(ignoreCancelled = true)
  fun swap(event: PlayerSwapHandItemsEvent) {
    if (members[event.player.uniqueId]?.let { !combatReady(it) } == true) event.isCancelled = true
  }

  @EventHandler(ignoreCancelled = true)
  fun itemMerge(event: ItemMergeEvent) {
    if (
        event.entity.persistentDataContainer.has(entityKey, PersistentDataType.STRING) &&
            files.config.getBoolean("spawner-disable-merge", false)
    )
        event.isCancelled = true
  }

  @EventHandler(ignoreCancelled = true)
  fun hopper(event: InventoryPickupItemEvent) {
    if (event.item.persistentDataContainer.has(entityKey, PersistentDataType.STRING))
        event.isCancelled = true
  }

  @EventHandler(ignoreCancelled = true)
  fun inventoryMove(event: InventoryMoveItemEvent) {
    if (
        event.source.location?.let { arenaAt(it) } != null ||
            event.destination.location?.let { arenaAt(it) } != null
    )
        event.isCancelled = true
  }

  @EventHandler(ignoreCancelled = true)
  fun bucketEmpty(event: PlayerBucketEmptyEvent) {
    val p = members[event.player.uniqueId]
    if (p == null) {
      if (arenaAt(event.block.location) != null) event.isCancelled = true
      return
    }
    if (
        !combatReady(p) ||
            !p.match.config.contains(event.block.location) ||
            protectedArea(p.match, event.block.location)
    )
        event.isCancelled = true
    else {
      guarded(p.match) {
        p.match.terrain.beforeChange(event.block)
        p.match.placed.add(key(event.block))
      }
      if (event.bucket == Material.WATER_BUCKET) {
        val hand = event.hand
        Bukkit.getScheduler()
            .runTask(
                plugin,
                Runnable {
                  if (members[p.player.uniqueId] !== p) return@Runnable
                  val item =
                      if (hand == EquipmentSlot.HAND) p.player.inventory.itemInMainHand
                      else p.player.inventory.itemInOffHand
                  if (item.type == Material.BUCKET) {
                    if (hand == EquipmentSlot.HAND) p.player.inventory.setItemInMainHand(null)
                    else p.player.inventory.setItemInOffHand(null)
                  }
                },
            )
      }
    }
  }

  @EventHandler(ignoreCancelled = true)
  fun bucketFill(event: PlayerBucketFillEvent) {
    val p = members[event.player.uniqueId]
    if (p == null) {
      if (arenaAt(event.block.location) != null) event.isCancelled = true
      return
    }
    if (!combatReady(p) || key(event.block) !in p.match.placed) event.isCancelled = true
    else guarded(p.match) { p.match.terrain.beforeChange(event.block) }
  }

  @EventHandler(ignoreCancelled = true)
  fun flow(event: BlockFromToEvent) {
    val match = arenaAt(event.toBlock.location) ?: arenaAt(event.block.location) ?: return
    if (
        !match.config.contains(event.toBlock.location) ||
            protectedArea(match, event.toBlock.location) ||
            event.toBlock.blockData is Bed
    ) {
      event.isCancelled = true
      return
    }
    guarded(match) {
      match.terrain.beforeChange(event.toBlock)
      match.placed.add(key(event.toBlock))
    }
  }

  @EventHandler(ignoreCancelled = true)
  fun piston(event: BlockPistonExtendEvent) {
    if (arenaAt(event.block.location) != null || event.blocks.any { arenaAt(it.location) != null })
        event.isCancelled = true
  }

  @EventHandler(ignoreCancelled = true)
  fun pistonBack(event: BlockPistonRetractEvent) {
    if (arenaAt(event.block.location) != null || event.blocks.any { arenaAt(it.location) != null })
        event.isCancelled = true
  }

  @EventHandler(ignoreCancelled = true)
  fun burn(event: BlockBurnEvent) {
    if (arenaAt(event.block.location) != null) event.isCancelled = true
  }

  @EventHandler(ignoreCancelled = true)
  fun ignite(event: BlockIgniteEvent) {
    if (arenaAt(event.block.location) != null) event.isCancelled = true
  }

  @EventHandler(ignoreCancelled = true)
  fun grow(event: BlockGrowEvent) {
    if (arenaAt(event.block.location) != null) event.isCancelled = true
  }

  @EventHandler(ignoreCancelled = true)
  fun form(event: BlockFormEvent) {
    if (arenaAt(event.block.location) != null) event.isCancelled = true
  }

  @EventHandler(ignoreCancelled = true)
  fun entityBlock(event: EntityChangeBlockEvent) {
    if (arenaAt(event.block.location) != null) event.isCancelled = true
  }
}
