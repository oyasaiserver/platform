package icu.oyasai.games.bedwars

import icu.oyasai.games.OyasaiGamesPlugin
import icu.oyasai.games.pvp.*
import icu.oyasai.games.wholeMoney
import java.io.File
import java.util.UUID
import java.util.logging.Level
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import org.bukkit.*
import org.bukkit.block.Container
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

  private val lobbyItemKey = NamespacedKey(plugin, "bedwars_lobby_item")
  private lateinit var stats: BedWarsStats
  private lateinit var display: BedWarsDisplay
  private lateinit var party: BedWarsParty

  // Look up files, stats, display and party on each call because enable() replaces them.
  private val worldObjects = BedWarsWorld(plugin) { files }
  private val chatEvents = BedWarsChat(plugin, members) { files }
  private val generators = BedWarsGenerators({ files }, worldObjects)
  private val presentation =
      BedWarsPresentation({ files }, { display }, generators::configuredSchedule)
  private val arenaEvents =
      BedWarsArenaEvents(
          plugin = plugin,
          matches = matches,
          members = members,
          currentFiles = { files },
          currentStats = { stats },
          entityKey = worldObjects.entityKey,
          guarded = ::guarded,
          reward = ::reward,
      )
  private val stores =
      BedWarsStores(plugin, folder, members, { files }, worldObjects, arenaEvents, ::guarded)
  private val equipment =
      BedWarsEquipment(plugin, members, { files }, lobbyItemKey, stores::catalog)
  private val commands =
      BedWarsCommands(
          currentEnabled = { enabled },
          matches = matches,
          members = members,
          currentFiles = { files },
          currentStats = { stats },
          currentDisplay = { display },
          currentParty = { party },
          commandJoin = ::commandJoin,
          commandLeave = ::commandLeave,
          commandRejoin = ::commandRejoin,
          equipLobby = equipment::equipLobby,
          stores = stores,
          chat = chatEvents,
      )
  private val combatEvents =
      BedWarsCombatEvents(
          plugin = plugin,
          members = members,
          currentFiles = { files },
          worldObjects = worldObjects,
          guarded = ::guarded,
          arenaAt = arenaEvents::arenaAt,
          onDeath = ::death,
      )
  private val inventoryEvents =
      BedWarsInventoryEvents(
          plugin = plugin,
          members = members,
          currentFiles = { files },
          currentDisplay = { display },
          worldObjects = worldObjects,
          guarded = ::guarded,
          arenaAt = arenaEvents::arenaAt,
          equipment = equipment,
          generators = generators,
      )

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
                              equipment.equipSpectator(p)
                              p.match.chatSession?.moveToSpectator(p.player)
                            }
                          } else if (p.respawnAt > 0) {
                            afterDeath(p)
                          } else {
                            p.player.teleport(team(p.match, p.team).spawn.location())
                            equipment.equip(p)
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
    stores.clearCatalogs()
    economy = null
    if (!plugin.config.getBoolean("games.bedwars.enabled", false)) {
      if (folder.isDirectory && !externalEnabled()) {
        files = BedWarsFiles(folder, plugin.logger)
        files.loadArenas().forEach { config ->
          runCatching {
                val match = BwMatch(config, folder)
                match.terrain.restore()
                worldObjects.cleanupEntities(match)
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
        worldObjects.cleanupEntities(match)
        match.dirty = false
        for (store in arena.stores) stores.catalog(store.shop)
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
                                worldObjects.entityKey,
                                PersistentDataType.STRING,
                            ) != victim.match.id ||
                            victim.protectedUntil > System.currentTimeMillis()
                    )
                        return@let false
                    val ownerId =
                        entity.persistentDataContainer
                            .get(worldObjects.ownerKey, PersistentDataType.STRING)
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
                        files.setting(victim.match, "friendlyfire")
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
  ): Boolean = commands.onCommand(sender, command, label, args)

  override fun onTabComplete(
      sender: CommandSender,
      command: Command,
      alias: String,
      args: Array<out String>,
  ): List<String> = commands.onTabComplete(sender, command, alias, args)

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
    check(!spectate || files.setting(match, "allow-spectator-join", true)) { "試合中です" }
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
    chatEvents.add(player.uniqueId)
    try {
      player.inventory.clear()
      player.setItemOnCursor(null)
      clearEffects(player)
      player.gameMode =
          if (spectate || returningTeam != null) GameMode.SPECTATOR else GameMode.ADVENTURE
      resetHealth(player)
      check(player.teleport(target)) { "テレポートできませんでした" }
      val session = chatEvents.ensureChatSession(match)
      if (spectate) {
        equipment.equipSpectator(p)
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
        equipment.equipLobby(p)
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
            if (target != null && files.setting(match, "compass-enabled", true)) {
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
        generators.generate(match)
        stores.traps(match)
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
    if ((match.elapsed * 4).toInt() % 4 == 0 || match.phase != BwPhase.RUNNING)
        presentation.show(match)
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
    worldObjects.acquireTickets(match)
    match.chatSession?.close()
    match.chatSession = null
    val session = chatEvents.ensureChatSession(match)
    // Capture both halves before touching an unused bed; physics stays disabled.
    if (files.setting(match, "remove-unused-target-blocks", true))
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
          else generators.resourceInterval(match, i)
    }
    activeMembers.forEach { p ->
      check(p.player.teleport(team(match, p.team).spawn.location()))
      equipment.equip(p)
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
    stores.spawnStores(match)
    generators.createDisplays(match)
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
    worldObjects.removeEnderPearls(match, p.player)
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
        equipment.equipSpectator(p)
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
                  worldObjects.drop(match, dumpLocation, item.clone())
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
      equipment.equipSpectator(p)
      return
    }
    if (p.respawnAt == 0.0 || p.match.elapsed < p.respawnAt) return
    p.match.rules.respawn(p.player.uniqueId.toString())
    p.respawnAt = 0.0
    p.lastRespawnSecond = -1
    p.attacker = null
    p.attackedAt = 0L
    check(p.player.teleport(team(p.match, p.team).spawn.location()))
    equipment.equip(p)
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
            worldObjects.drop(killer.match, killer.player.location, it)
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
      val fighter = match.rules.fighters[id.toString()]
      Bukkit.getPluginManager()
          .callEvent(
              icu.oyasai.games.api.event.OyasaiGamesTelemetryEvent(
                  domain = "game",
                  action = "match_end",
                  actorUuid = id,
                  actorName = Bukkit.getPlayer(id)?.name,
                  entityKey = match.id,
                  numVal = (fighter?.kills ?: 0).toDouble(),
                  payload =
                      mapOf(
                          "game" to "bedwars",
                          "arena" to match.config.name,
                          "victory" to win,
                          "team" to team,
                          "kills" to (fighter?.kills ?: 0),
                          "finalKills" to (fighter?.finalKills ?: 0),
                          "deaths" to (fighter?.deaths ?: 0),
                          "elapsedSec" to match.elapsed,
                      ),
                  activityBit = 128,
              )
          )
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
      worldObjects.removeEnderPearls(match, p.player)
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
      chatEvents.remove(p.player.uniqueId)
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
    worldObjects.cleanupEntities(match)
    match.terrain.restore()
    worldObjects.releaseTickets(match)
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

  @EventHandler(ignoreCancelled = true)
  fun chat(event: io.papermc.paper.event.player.AsyncChatEvent) = chatEvents.chat(event)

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
      chatEvents.remove(event.player.uniqueId)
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
  fun damage(event: EntityDamageEvent) = combatEvents.damage(event)

  @EventHandler(priority = EventPriority.HIGHEST)
  fun realDeath(event: PlayerDeathEvent) = combatEvents.realDeath(event)

  @EventHandler(ignoreCancelled = true)
  fun food(event: FoodLevelChangeEvent) = combatEvents.food(event)

  @EventHandler(ignoreCancelled = true)
  fun durability(event: PlayerItemDamageEvent) = combatEvents.durability(event)

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun move(event: PlayerMoveEvent) = combatEvents.move(event)

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun teleport(event: PlayerTeleportEvent) = combatEvents.teleport(event)

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun command(event: PlayerCommandPreprocessEvent) = chatEvents.command(event)

  @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
  fun place(event: BlockPlaceEvent) = arenaEvents.place(event)

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  fun placed(event: BlockPlaceEvent) = arenaEvents.placed(event)

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun breakBlock(event: BlockBreakEvent) = arenaEvents.breakBlock(event)

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun explode(event: EntityExplodeEvent) = arenaEvents.explode(event)

  @EventHandler(ignoreCancelled = true)
  fun blockExplosion(event: BlockExplodeEvent) = arenaEvents.blockExplosion(event)

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun pickup(event: EntityPickupItemEvent) = inventoryEvents.pickup(event)

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  fun splitPickup(event: EntityPickupItemEvent) = inventoryEvents.splitPickup(event)

  @EventHandler(ignoreCancelled = true)
  fun dropItem(event: PlayerDropItemEvent) = inventoryEvents.dropItem(event)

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
              arenaEvents.arenaAt(block.location) != null &&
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
          "team" -> commands.openTeamSelector(p)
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
      val chest = enderChest(p)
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
  fun entityInteract(event: PlayerInteractEntityEvent) = stores.entityInteract(event)

  @EventHandler(ignoreCancelled = true)
  fun openInventory(event: InventoryOpenEvent) = inventoryEvents.openInventory(event)

  @EventHandler(ignoreCancelled = true)
  fun armorStand(event: PlayerArmorStandManipulateEvent) = arenaEvents.armorStand(event)

  @EventHandler(ignoreCancelled = true)
  fun hanging(event: org.bukkit.event.hanging.HangingBreakEvent) = arenaEvents.hanging(event)

  @EventHandler(ignoreCancelled = true) fun fade(event: BlockFadeEvent) = arenaEvents.fade(event)

  @EventHandler(ignoreCancelled = true)
  fun spread(event: BlockSpreadEvent) = arenaEvents.spread(event)

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun click(event: InventoryClickEvent) = inventoryEvents.click(event)

  @EventHandler(ignoreCancelled = true)
  fun drag(event: InventoryDragEvent) = inventoryEvents.drag(event)

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  fun blockDropItem(event: BlockDropItemEvent) = combatEvents.blockDropItem(event)

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun consume(event: PlayerItemConsumeEvent) = combatEvents.consume(event)

  @EventHandler(ignoreCancelled = true)
  fun bedEnter(event: PlayerBedEnterEvent) = combatEvents.bedEnter(event)

  @EventHandler(ignoreCancelled = true)
  fun launch(event: ProjectileLaunchEvent) = combatEvents.launch(event)

  @EventHandler fun egg(event: PlayerEggThrowEvent) = combatEvents.egg(event)

  @EventHandler fun mobDeath(event: EntityDeathEvent) = combatEvents.mobDeath(event)

  @EventHandler(ignoreCancelled = true)
  fun arrowPickup(event: PlayerPickupArrowEvent) = combatEvents.arrowPickup(event)

  @EventHandler(ignoreCancelled = true)
  fun splash(event: PotionSplashEvent) = combatEvents.splash(event)

  @EventHandler(ignoreCancelled = true)
  fun swap(event: PlayerSwapHandItemsEvent) = inventoryEvents.swap(event)

  @EventHandler(ignoreCancelled = true)
  fun itemMerge(event: ItemMergeEvent) = inventoryEvents.itemMerge(event)

  @EventHandler(ignoreCancelled = true)
  fun hopper(event: InventoryPickupItemEvent) = inventoryEvents.hopper(event)

  @EventHandler(ignoreCancelled = true)
  fun inventoryMove(event: InventoryMoveItemEvent) = inventoryEvents.inventoryMove(event)

  @EventHandler(ignoreCancelled = true)
  fun bucketEmpty(event: PlayerBucketEmptyEvent) = arenaEvents.bucketEmpty(event)

  @EventHandler(ignoreCancelled = true)
  fun bucketFill(event: PlayerBucketFillEvent) = arenaEvents.bucketFill(event)

  @EventHandler(ignoreCancelled = true) fun flow(event: BlockFromToEvent) = arenaEvents.flow(event)

  @EventHandler(ignoreCancelled = true)
  fun piston(event: BlockPistonExtendEvent) = arenaEvents.piston(event)

  @EventHandler(ignoreCancelled = true)
  fun pistonBack(event: BlockPistonRetractEvent) = arenaEvents.pistonBack(event)

  @EventHandler(ignoreCancelled = true) fun burn(event: BlockBurnEvent) = arenaEvents.burn(event)

  @EventHandler(ignoreCancelled = true)
  fun ignite(event: BlockIgniteEvent) = arenaEvents.ignite(event)

  @EventHandler(ignoreCancelled = true) fun grow(event: BlockGrowEvent) = arenaEvents.grow(event)

  @EventHandler(ignoreCancelled = true) fun form(event: BlockFormEvent) = arenaEvents.form(event)

  @EventHandler(ignoreCancelled = true)
  fun entityBlock(event: EntityChangeBlockEvent) = arenaEvents.entityBlock(event)
}
