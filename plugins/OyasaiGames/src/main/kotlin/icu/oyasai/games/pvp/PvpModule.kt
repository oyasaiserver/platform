package icu.oyasai.games.pvp

import icu.oyasai.games.OyasaiGamesPlugin
import java.io.File
import java.util.UUID
import java.util.logging.Level
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.command.Command
import org.bukkit.command.CommandSender
import org.bukkit.command.TabExecutor
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.HandlerList
import org.bukkit.event.Listener
import org.bukkit.event.block.*
import org.bukkit.event.entity.*
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.event.player.*
import org.bukkit.scheduler.BukkitTask

class PvpModule(internal val plugin: OyasaiGamesPlugin) : Listener, TabExecutor {
  internal val folder = File(plugin.dataFolder, "pvp")
  internal val store = PlayerStore(File(folder, "players"))
  internal val arenas = linkedMapOf<String, ArenaMatch>()
  internal val players = linkedMapOf<UUID, Participant>()
  private var task: BukkitTask? = null
  internal var economy: PvpEconomy? = null
    private set

  private var enabled = false

  internal val statsFile = File(folder, "stats.yml")
  internal val stats = YamlConfiguration()
  internal val global = YamlConfiguration()

  private val recoveryListener =
      object : Listener {
        @EventHandler
        fun joined(e: PlayerJoinEvent) {
          recover(e.player)
        }

        @EventHandler
        fun respawned(e: PlayerRespawnEvent) {
          if (players.containsKey(e.player.uniqueId)) return
          Bukkit.getScheduler().runTask(plugin, Runnable { recover(e.player) })
        }
      }

  fun enable() {
    HandlerList.unregisterAll(recoveryListener)
    plugin.server.pluginManager.registerEvents(recoveryListener, plugin)
    Bukkit.getOnlinePlayers().forEach { recover(it) }
    if (!plugin.config.getBoolean("games.pvp.enabled", true)) return
    if (
        plugin.server.pluginManager.plugins.any { it.name.equals("pvparena", true) && it.isEnabled }
    ) {
      plugin.logger.warning("PvPArena is enabled; OyasaiGames PvP will not start")
      return
    }
    importLegacy(folder, File(plugin.dataFolder.parentFile, "pvparena"), plugin.logger)
    folder.mkdirs()
    if (plugin.server.pluginManager.isPluginEnabled("OyasaiEconomy")) {
      val provider =
          Bukkit.getServicesManager()
              .getRegistration(io.oyasai.economy.api.OyasaiEconomyApi::class.java)
              ?.provider
      if (provider != null) economy = PvpEconomy(folder, provider, plugin).also { it.retry() }
    }
    if (statsFile.exists()) stats.load(statsFile)
    reload()
    plugin.server.pluginManager.registerEvents(this, plugin)
    plugin.getCommand("pa")!!.let {
      it.setExecutor(this)
      it.tabCompleter = this
    }
    enabled = true
    Bukkit.getOnlinePlayers().forEach { recover(it) }
    task =
        Bukkit.getScheduler()
            .runTaskTimer(
                plugin,
                Runnable {
                  arenas.values.toList().forEach { arena -> isolated(arena) { tick(arena) } }
                },
                20L,
                20L,
            )
  }

  fun disable() {
    task?.cancel()
    task = null
    arenas.values.toList().forEach { arena -> isolated(arena) { abort(arena) } }
    Bukkit.getOnlinePlayers().forEach { recover(it) }
    HandlerList.unregisterAll(this)
    // The recovery listener stays registered while the plugin is enabled, even if PvP is disabled.
    enabled = false
  }

  internal fun reload() {
    check(players.isEmpty()) { "試合・観戦を終了してから reload してください" }
    if (File(folder, "config.yml").exists()) global.load(File(folder, "config.yml"))
    val unsupportedGlobal =
        global.getKeys(true).filter { !global.isConfigurationSection(it) && it != "whitelist" }
    if (unsupportedGlobal.isNotEmpty())
        plugin.logger.warning("PvP global unsupported keys: ${unsupportedGlobal.joinToString()}")
    arenas.clear()
    File(folder, "arenas")
        .listFiles()
        ?.filter { it.extension == "yml" }
        ?.sortedBy { it.name }
        ?.forEach { file ->
          try {
            val config = ArenaConfig.load(file, plugin.logger)
            val match = ArenaMatch(config, folder)
            match.terrain.restore()
            if (match.matchFile.exists()) {
              restoreSchematic(folder, config)
              check(match.matchFile.delete())
            }
            logUnsupported(config)
            arenas[config.name] = match
          } catch (e: Exception) {
            plugin.logger.log(Level.WARNING, "PvP arena ${file.name} could not be loaded", e)
          }
        }
    plugin.logger.info("PvP loaded ${arenas.size} arenas")
  }

  private fun logUnsupported(config: ArenaConfig) {
    val unsupported =
        config.yaml.getKeys(true).filter { key ->
          !config.yaml.isConfigurationSection(key) && !supportedKey(key)
        }
    if (unsupported.isNotEmpty())
        plugin.logger.warning("PvP ${config.name}: unsupported keys: ${unsupported.joinToString()}")
    val unknownMods =
        config.mods -
            setOf(
                "StandardLounge",
                "StandardSpectate",
                "QuickLounge",
                "BattlefieldJoin",
                "BetterGears",
                "BetterClasses",
                "Economy",
                "EconomyRefund",
                "ChestFiller",
                "AfterMatch",
                "Announcements",
                "Projectiles",
                "BlockRestore",
                "WorldEdit",
                "NCModule",
            )
    if (unknownMods.isNotEmpty())
        plugin.logger.warning(
            "PvP ${config.name}: unsupported modules: ${unknownMods.joinToString()}"
        )
  }

  internal fun isolated(arena: ArenaMatch, action: () -> Unit) {
    try {
      action()
    } catch (e: Exception) {
      plugin.logger.log(
          Level.SEVERE,
          "PvP ${arena.config.name}: operation failed; recovery journals retained",
          e,
      )
      arena.phase = "failed"
      arena.members.values.toList().forEach { runCatching { leave(it.player) } }
    }
  }

  internal fun recover(player: Player) {
    if (players.containsKey(player.uniqueId) || !store.pending(player)) return
    try {
      if (store.restore(player)) player.sendMessage("PvP の持ち物と状態を復元しました。")
    } catch (e: Exception) {
      plugin.logger.log(Level.SEVERE, "PvP inventory recovery failed; journal retained", e)
      player.sendMessage("PvP の復元が未完了です。管理者に連絡してください。")
      // Prevent play with a partial state that would be replaced on the next recovery.
      if (player.isOnline) player.kick(Component.text("PvP の復元が未完了です。管理者に連絡してください。"))
    }
  }

  override fun onCommand(
      sender: CommandSender,
      command: Command,
      label: String,
      args: Array<out String>,
  ): Boolean {
    if (!enabled) {
      sender.sendMessage("PvP は無効です。")
      return true
    }
    try {
      execute(sender, args.toList())
    } catch (e: Exception) {
      sender.sendMessage("PvP: ${e.message ?: "処理に失敗しました"}")
    }
    return true
  }

  override fun onTabComplete(
      sender: CommandSender,
      command: Command,
      alias: String,
      args: Array<out String>,
  ): List<String> {
    val p = (sender as? Player)?.let { players[it.uniqueId] }
    val named = args.firstOrNull()?.let { resolveName(it, arenas.keys)?.let { k -> arenas[k] } }
    val choices: Collection<String> =
        when {
          args.size <= 1 ->
              arenas.keys + listOf("leave", "ready", "class", "bet", "stats", "list", "reload")
          args[0].equals("class", true) && args.size == 2 -> p?.arena?.config?.classes ?: emptySet()
          args[0].equals("bet", true) && args.size == 2 ->
              arenas.values
                  .filter {
                    it.phase == "running" && it.config.bool("modules.economy.bet.enabled")
                  }
                  .flatMap { betTargets(it).keys }
                  .distinct()
          named != null && args.size == 2 ->
              listOf("spectate", "join", "bet", "class", "enable", "disable") +
                  if (named.config.goal.teams) named.config.teams else emptySet()
          named != null && args[1].equals("class", true) && args.size == 3 -> named.config.classes
          named != null && args[1].equals("bet", true) && args.size == 3 -> betTargets(named).keys
          else -> emptyList()
        }
    return choices.filter { it.startsWith(args.lastOrNull() ?: "", true) }
  }

  @EventHandler
  fun onQuit(e: PlayerQuitEvent) {
    handleQuit(e)
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun onDamage(e: EntityDamageEvent) {
    handleDamage(e)
  }

  @EventHandler(ignoreCancelled = true)
  fun onProjectile(e: ProjectileHitEvent) {
    handleProjectile(e)
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  fun onActualDeath(e: PlayerDeathEvent) {
    handleActualDeath(e)
  }

  @EventHandler
  fun onRespawn(e: PlayerRespawnEvent) {
    handleRespawn(e)
  }

  @EventHandler(ignoreCancelled = true)
  fun onMove(e: PlayerMoveEvent) {
    handleMove(e)
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  fun onInteract(e: PlayerInteractEvent) {
    handleInteract(e)
  }

  internal fun protected(location: org.bukkit.Location, protection: String): Boolean =
      arenas.values.any { arena ->
        arena.config.bool("protection.enabled", true) &&
            arena.config.regions.any { it.contains(location) && protection in it.protections }
      }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun onBreak(e: BlockBreakEvent) {
    handleBreak(e)
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun onPlace(e: BlockPlaceEvent) {
    handlePlace(e)
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun onExplosion(e: EntityExplodeEvent) {
    handleExplosion(e)
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun onBlockExplosion(e: BlockExplodeEvent) {
    handleBlockExplosion(e)
  }

  @EventHandler(ignoreCancelled = true)
  fun onDrop(e: PlayerDropItemEvent) {
    handleDrop(e)
  }

  @EventHandler(ignoreCancelled = true)
  fun onPickup(e: EntityPickupItemEvent) {
    handlePickup(e)
  }

  @EventHandler(ignoreCancelled = true)
  fun onPickupArrow(e: PlayerPickupArrowEvent) {
    handlePickupArrow(e)
  }

  @EventHandler(ignoreCancelled = true)
  fun onClick(e: InventoryClickEvent) {
    handleClick(e)
  }

  @EventHandler(ignoreCancelled = true)
  fun onDrag(e: InventoryDragEvent) {
    handleDrag(e)
  }

  @EventHandler(ignoreCancelled = true)
  fun onCommand(e: PlayerCommandPreprocessEvent) {
    handleCommand(e)
  }

  @EventHandler(ignoreCancelled = true)
  fun onFood(e: FoodLevelChangeEvent) {
    handleFood(e)
  }

  @EventHandler(ignoreCancelled = true)
  fun onIgnite(e: BlockIgniteEvent) {
    handleIgnite(e)
  }

  @EventHandler(ignoreCancelled = true)
  fun onBurn(e: BlockBurnEvent) {
    handleBurn(e)
  }

  @EventHandler(ignoreCancelled = true)
  fun onSpread(e: BlockSpreadEvent) {
    handleSpread(e)
  }

  @EventHandler(ignoreCancelled = true)
  fun onGrow(e: BlockGrowEvent) {
    handleGrow(e)
  }

  @EventHandler(ignoreCancelled = true)
  fun onEntitySpawn(e: EntitySpawnEvent) {
    handleEntitySpawn(e)
  }

  @EventHandler(ignoreCancelled = true)
  fun onCraft(e: org.bukkit.event.inventory.CraftItemEvent) {
    handleCraft(e)
  }

  @EventHandler(ignoreCancelled = true)
  fun onHanging(e: org.bukkit.event.hanging.HangingBreakEvent) {
    handleHanging(e)
  }

  @EventHandler(ignoreCancelled = true)
  fun onHangingPlace(e: org.bukkit.event.hanging.HangingPlaceEvent) {
    handleHangingPlace(e)
  }

  @EventHandler(ignoreCancelled = true)
  fun onFlow(e: BlockFromToEvent) {
    handleFlow(e)
  }

  @EventHandler(ignoreCancelled = true)
  fun onDecay(e: LeavesDecayEvent) {
    handleDecay(e)
  }

  @EventHandler(ignoreCancelled = true)
  fun onFade(e: BlockFadeEvent) {
    handleFade(e)
  }

  @EventHandler(ignoreCancelled = true)
  fun onSpawn(e: CreatureSpawnEvent) {
    handleSpawn(e)
  }

  @EventHandler(ignoreCancelled = true)
  fun onPiston(e: BlockPistonExtendEvent) {
    handlePiston(e)
  }

  @EventHandler(ignoreCancelled = true)
  fun onPistonRetract(e: BlockPistonRetractEvent) {
    handlePistonRetract(e)
  }

  @EventHandler(ignoreCancelled = true)
  fun onTeleport(e: PlayerTeleportEvent) {
    handleTeleport(e)
  }
}
