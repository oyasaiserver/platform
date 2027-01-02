package icu.oyasai.games.tntrun

import icu.oyasai.games.OyasaiGamesPlugin
import icu.oyasai.games.pvp.PlayerStore
import icu.oyasai.games.pvp.PvpEconomy
import io.oyasai.economy.api.OyasaiEconomyApi
import java.io.File
import java.util.UUID
import java.util.logging.Level
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.command.Command
import org.bukkit.command.CommandSender
import org.bukkit.command.TabExecutor
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.HandlerList
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockBurnEvent
import org.bukkit.event.block.BlockExplodeEvent
import org.bukkit.event.block.BlockFadeEvent
import org.bukkit.event.block.BlockFormEvent
import org.bukkit.event.block.BlockFromToEvent
import org.bukkit.event.block.BlockGrowEvent
import org.bukkit.event.block.BlockPhysicsEvent
import org.bukkit.event.block.BlockPistonExtendEvent
import org.bukkit.event.block.BlockPistonRetractEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.block.BlockSpreadEvent
import org.bukkit.event.entity.EntityChangeBlockEvent
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.entity.EntityExplodeEvent
import org.bukkit.event.entity.EntityPickupItemEvent
import org.bukkit.event.entity.FoodLevelChangeEvent
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.event.player.PlayerBucketEmptyEvent
import org.bukkit.event.player.PlayerBucketFillEvent
import org.bukkit.event.player.PlayerCommandPreprocessEvent
import org.bukkit.event.player.PlayerDropItemEvent
import org.bukkit.event.player.PlayerInteractEntityEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerRespawnEvent
import org.bukkit.event.player.PlayerSwapHandItemsEvent
import org.bukkit.event.player.PlayerTeleportEvent
import org.bukkit.event.player.PlayerToggleFlightEvent
import org.bukkit.event.server.PluginEnableEvent
import org.bukkit.scheduler.BukkitTask

class TntrunModule(internal val plugin: OyasaiGamesPlugin) : Listener, TabExecutor {
  internal val folder = File(plugin.dataFolder, "tntrun")
  internal val store = PlayerStore(File(folder, "players"))
  internal val arenas = linkedMapOf<String, RunMatch>()
  internal val players = linkedMapOf<UUID, RunMember>()
  internal val parties = RunParties()
  private val restoringPlayers = hashSetOf<UUID>()
  internal lateinit var data: RunData
    private set

  internal var global = YamlConfiguration()
    private set

  internal var signs = YamlConfiguration()
    private set

  internal var titles = YamlConfiguration()
    private set

  internal var bars = YamlConfiguration()
    private set

  internal var shop = YamlConfiguration()
    private set

  internal var bank: PvpEconomy? = null
    private set

  internal var provider: OyasaiEconomyApi? = null
    private set

  internal var task: BukkitTask? = null
    private set

  internal var enabled = false
    private set

  internal var tick = 0L
    private set

  internal var internalTeleport = false
    private set

  private val recovery =
      object : Listener {
        @EventHandler
        fun joined(e: PlayerJoinEvent) {
          recover(e.player)
        }

        @EventHandler
        fun respawn(e: PlayerRespawnEvent) {
          Bukkit.getScheduler().runTask(plugin, Runnable { recover(e.player) })
        }
      }

  internal fun legacyEnabled() =
      plugin.server.pluginManager.plugins.any {
        it.isEnabled && it.name.equals("TNTRun_reloaded", true)
      }

  fun enable() {
    bank = null
    provider = null
    HandlerList.unregisterAll(recovery)
    plugin.server.pluginManager.registerEvents(recovery, plugin)
    // Do not interfere with an active external game, including during hot reload.
    if (legacyEnabled()) {
      plugin.logger.warning("TNTRun_reloaded is enabled; tntrun module will not start")
      return
    }
    // Recovery remains available with the module switched off.
    if (
        !folder.exists() &&
            plugin.config.getBoolean("games.tntrun.enabled", true) &&
            !legacyEnabled()
    )
        importTntrun(folder, File(plugin.dataFolder.parentFile, "TNTRun_reloaded"), plugin.logger)
    if (folder.exists()) {
      data = RunData(folder)
      if (plugin.server.pluginManager.isPluginEnabled("OyasaiEconomy")) {
        provider =
            Bukkit.getServicesManager().getRegistration(OyasaiEconomyApi::class.java)?.provider
        bank = provider?.let { PvpEconomy(folder, it, plugin) }
      }
      File(folder, "purchases")
          .listFiles()
          ?.filter { it.extension == "yml" }
          ?.forEach { file ->
            runCatching {
                  recoverPurchase(file, data, bank ?: error("OyasaiEconomyApi unavailable"))
                }
                .onFailure {
                  plugin.logger.warning(
                      "TNTRun purchase recovery requires administrator reconciliation"
                  )
                }
          }
      bank?.retry()
      results().forEach { file ->
        runCatching { deliverResult(file, folder, data, bank) }
            .onFailure { plugin.logger.warning("TNTRun result recovery is pending") }
      }
    }
    File(folder, "terrain")
        .listFiles()
        ?.filter { it.extension == "yml" }
        ?.forEach { file ->
          runCatching {
                restoreTerrainFile(
                    file,
                    { world, cell, blockData ->
                      val w =
                          Bukkit.getWorld(world) ?: error("Terrain recovery world is unavailable")
                      w.getBlockAt(cell.x, cell.y, cell.z)
                          .setBlockData(Bukkit.createBlockData(blockData), false)
                    },
                    { Bukkit.getWorld(it)!!.save() },
                )
              }
              .onFailure { plugin.logger.warning("TNTRun terrain recovery remains pending") }
        }
    Bukkit.getOnlinePlayers().forEach { recover(it) }
    if (!plugin.config.getBoolean("games.tntrun.enabled", true)) return
    if (legacyEnabled()) {
      plugin.logger.warning("TNTRun_reloaded is enabled; tntrun module will not start")
      return
    }
    folder.mkdirs()
    if (!::data.isInitialized) data = RunData(folder)
    global = readYaml(File(folder, "config.yml"))
    signs = readYaml(File(folder, "signs.yml"))
    titles = readYaml(File(folder, "configtitles.yml"))
    bars = readYaml(File(folder, "configbars.yml"))
    shop = readYaml(File(folder, "shop.yml"))
    require(global.getString("gamemode", "SURVIVAL") in listOf("SURVIVAL", "ADVENTURE"))
    require(!global.getBoolean("freedoublejumps.enabled"))
    require(global.getString("database", "file") == "file")
    require(global.getInt("onstart.delay") == 0)
    logUnread("config.yml", global, ::globalKey)
    logUnread("kits.yml", readYaml(File(folder, "kits.yml"))) { false }
    logUnread("shop.yml", shop) {
      it.matches(Regex("[^.]+\\.(name|cost|material|amount|permission|lore|items\\.1\\.amount)"))
    }
    logUnread("messages.yml", readYaml(File(folder, "messages.yml"))) { false }
    logUnread("configbars.yml", bars) { it in setOf("waiting", "starting", "playing") }
    logUnread("configtitles.yml", titles) {
      it in
          setOf("join", "subjoin", "starting", "substarting", "start", "substart", "win", "subwin")
    }
    logUnread("signs.yml", signs) { it.matches(Regex("arenas\\.[^.]+\\.[^.]+\\.(world|x|y|z)")) }
    logUnread("lobby.yml", readYaml(File(folder, "lobby.yml"))) {
      it in setOf("lobby.world", "lobby.vector", "lobby.yaw", "lobby.pitch") ||
          it.matches(Regex("lobby\\.vector\\.(x|y|z|==)"))
    }
    logUnread("players.yml", readYaml(File(folder, "players.yml"))) {
      it.matches(Regex("[^.]+\\.doublejumps"))
    }
    logUnread("stats.yml", readYaml(File(folder, "stats.yml"))) {
      it.matches(Regex("stats\\.[^.]+\\.(played|wins)"))
    }
    File(folder, "arenas")
        .listFiles()
        ?.filter { it.extension == "yml" }
        ?.sortedBy { it.name }
        ?.forEach { file ->
          try {
            val yaml = readYaml(file)
            logUnread("arena", yaml, ::supportedArenaKey)
            val c = RunArena(file.nameWithoutExtension, yaml)
            check(arenas.keys.none { it.equals(c.name, true) }) { "Ambiguous arena names" }
            check(
                arenas.values.none {
                  it.config.world == c.world && it.config.bounds.overlaps(c.bounds)
                }
            ) {
              "Overlapping arena bounds"
            }
            val a = RunMatch(c, folder)
            a.terrain.restore()
            c.location()
            if (c.enabled) arenas[c.name] = a
          } catch (e: Exception) {
            plugin.logger.warning(
                "TNTRun arena rejected (${e.javaClass.simpleName}); check its configuration or terrain recovery"
            )
          }
        }
    plugin.getCommand("tntrun")!!.let {
      it.setExecutor(this)
      it.tabCompleter = this
    }
    plugin.server.pluginManager.registerEvents(this, plugin)
    enabled = true
    task =
        Bukkit.getScheduler()
            .runTaskTimer(
                plugin,
                Runnable {
                  tick++
                  arenas.values.toList().forEach { a -> isolated(a) { tick(a) } }
                },
                1L,
                1L,
            )
    plugin.logger.info("TNTRun loaded ${arenas.size} arenas and ${signEntries().size} join signs")
  }

  fun disable() {
    enabled = false
    task?.cancel()
    task = null
    arenas.values.toList().forEach { a ->
      a.rules.end()
      a.members.values.toList().forEach { safelyLeave(it) }
      runCatching { a.terrain.restore() }
          .onFailure { plugin.logger.warning("TNTRun terrain recovery remains pending") }
      a.bar?.removeAll()
    }
    arenas.clear()
    parties.clear()
    HandlerList.unregisterAll(this)
  }

  private fun logUnread(name: String, y: YamlConfiguration, supported: (String) -> Boolean) {
    val unknown = unreadKeys(y, supported)
    if (unknown.isNotEmpty())
        plugin.logger.warning("TNTRun $name unsupported keys: ${unknown.joinToString()}")
  }

  internal fun isolated(a: RunMatch, action: () -> Unit) {
    if (a.rules.phase == Phase.FAILED) return
    try {
      action()
    } catch (e: Exception) {
      a.rules.fail()
      plugin.logger.log(
          Level.SEVERE,
          "TNTRun arena stopped after failure; recovery journals retained",
          e,
      )
      a.members.values.toList().forEach { safelyLeave(it) }
      a.bar?.removeAll()
      runCatching { a.terrain.restore() }
    }
  }

  private fun results() =
      File(folder, "results").listFiles()?.filter {
        it.extension == "yml" && !readYaml(it).getBoolean("delivered")
      } ?: emptyList()

  internal fun recover(player: Player) {
    if (players.containsKey(player.uniqueId) || !store.pending(player)) return
    if (legacyEnabled()) {
      if (player.isOnline)
          player.kick(Component.text("TNTRun の復元データがあります。外製 TNTRun を停止してから管理者が復元してください。"))
      return
    }
    guardedRecovery(restoringPlayers, player.uniqueId) {
      try {
        if (::data.isInitialized)
            results()
                .filter { readYaml(it).getString("winner") == player.uniqueId.toString() }
                .forEach { deliverResult(it, folder, data, bank) }
        if (store.restore(player)) player.sendMessage("TNTRun の持ち物と状態を復元しました。")
      } catch (e: Exception) {
        plugin.logger.warning("TNTRun player recovery failed; snapshot retained")
        if (player.isOnline) player.kick(Component.text("TNTRun の復元が未完了です。管理者に連絡してください。"))
      }
    }
  }

  override fun onCommand(
      sender: CommandSender,
      command: Command,
      label: String,
      args: Array<out String>,
  ): Boolean {
    if (!enabled) {
      sender.sendMessage("TNTRun は無効です。")
      return true
    }
    try {
      val action = args.firstOrNull()?.lowercase() ?: "list"
      if (action == "list") {
        sender.sendMessage(
            arenas.values
                .joinToString("\n") {
                  "${it.config.name}: ${it.rules.phase} ${it.rules.active.size}/${it.config.maximum}"
                }
                .ifEmpty { "アリーナがありません。" }
        )
        return true
      }
      val player = sender as? Player ?: error("プレイヤー専用です")
      when (action) {
        "join" ->
            joinGroup(
                player,
                arenas[arenaName(args.getOrNull(1).orEmpty(), arenas.keys)]
                    ?: error("アリーナ名を指定してください"),
            )
        "leave" -> players[player.uniqueId]?.let { safelyLeave(it) } ?: recover(player)
        "stats" -> {
          data.enlist(player.uniqueId, player.name)
          player.sendMessage("TNTRun: ${data.stats(player.uniqueId)}")
        }
        "party" -> partyCommand(player, args.drop(1))
        "vote" -> vote(players[player.uniqueId] ?: error("参加していません"))
        "shop" -> openShop(players[player.uniqueId] ?: error("参加していません"))
        else -> player.sendMessage("/tntrun join <arena> | leave | stats | list | vote | shop")
      }
    } catch (e: Exception) {
      sender.sendMessage("TNTRun: ${e.message ?: "処理に失敗しました"}")
    }
    return true
  }

  override fun onTabComplete(
      sender: CommandSender,
      command: Command,
      alias: String,
      args: Array<out String>,
  ): List<String> =
      (if (args.size == 2 && args[0].equals("join", true)) arenas.keys
          else if (args.size <= 1) listOf("join", "leave", "stats", "list", "vote", "shop", "party")
          else emptyList())
          .filter { it.startsWith(args.lastOrNull().orEmpty(), true) }

  internal fun teleport(player: Player, location: Location) {
    internalTeleport = true
    try {
      check(player.teleport(location)) { "テレポートできませんでした" }
    } finally {
      internalTeleport = false
    }
  }

  internal fun matchAt(l: Location) =
      arenas.values.firstOrNull {
        it.config.world == l.world?.name && it.config.bounds.contains(l.toVector().cell())
      }

  @EventHandler
  fun foreignEnabled(e: PluginEnableEvent) {
    if (e.plugin.name.equals("TNTRun_reloaded", true)) {
      plugin.logger.warning("TNTRun_reloaded enabled; stopping tntrun")
      disable()
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST) fun click(e: PlayerInteractEvent) = handleClick(e)

  @EventHandler(priority = EventPriority.HIGHEST)
  fun inventory(e: InventoryClickEvent) = handleInventory(e)

  @EventHandler(priority = EventPriority.HIGHEST)
  fun interactEntity(e: PlayerInteractEntityEvent) = handleInteractEntity(e)

  @EventHandler(priority = EventPriority.HIGHEST)
  fun damageEntity(e: EntityDamageByEntityEvent) = handleDamageEntity(e)

  @EventHandler(priority = EventPriority.HIGHEST)
  fun bucket(e: PlayerBucketEmptyEvent) = handleBucket(e)

  @EventHandler(priority = EventPriority.HIGHEST)
  fun bucketFill(e: PlayerBucketFillEvent) = handleBucketFill(e)

  @EventHandler fun grow(e: BlockGrowEvent) = handleGrow(e)

  @EventHandler fun spread(e: BlockSpreadEvent) = handleSpread(e)

  @EventHandler fun physics(e: BlockPhysicsEvent) = handlePhysics(e)

  @EventHandler(priority = EventPriority.HIGHEST)
  fun hunger(e: FoodLevelChangeEvent) = handleHunger(e)

  @EventHandler fun drag(e: InventoryDragEvent) = handleDrag(e)

  @EventHandler fun drop(e: PlayerDropItemEvent) = handleDrop(e)

  @EventHandler fun pickup(e: EntityPickupItemEvent) = handlePickup(e)

  @EventHandler fun swap(e: PlayerSwapHandItemsEvent) = handleSwap(e)

  @EventHandler fun quit(e: PlayerQuitEvent) = handleQuit(e)

  @EventHandler fun death(e: PlayerDeathEvent) = handleDeath(e)

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun damage(e: EntityDamageEvent) = handleDamage(e)

  @EventHandler(priority = EventPriority.HIGHEST)
  fun flight(e: PlayerToggleFlightEvent) = handleFlight(e)

  @EventHandler(priority = EventPriority.HIGHEST)
  fun teleportEvent(e: PlayerTeleportEvent) = handleTeleportEvent(e)

  @EventHandler(priority = EventPriority.HIGHEST)
  fun command(e: PlayerCommandPreprocessEvent) = handleCommand(e)

  @EventHandler(priority = EventPriority.HIGHEST)
  fun breakBlock(e: BlockBreakEvent) = handleBreakBlock(e)

  @EventHandler(priority = EventPriority.HIGHEST)
  fun placeBlock(e: BlockPlaceEvent) = handlePlaceBlock(e)

  @EventHandler(priority = EventPriority.HIGHEST)
  fun entityBlock(e: EntityChangeBlockEvent) = handleEntityBlock(e)

  @EventHandler fun explode(e: EntityExplodeEvent) = handleExplode(e)

  @EventHandler fun blockExplode(e: BlockExplodeEvent) = handleBlockExplode(e)

  @EventHandler fun flow(e: BlockFromToEvent) = handleFlow(e)

  @EventHandler fun burn(e: BlockBurnEvent) = handleBurn(e)

  @EventHandler fun fade(e: BlockFadeEvent) = handleFade(e)

  @EventHandler fun form(e: BlockFormEvent) = handleForm(e)

  @EventHandler fun piston(e: BlockPistonExtendEvent) = handlePiston(e)

  @EventHandler fun pistonBack(e: BlockPistonRetractEvent) = handlePistonBack(e)
}
