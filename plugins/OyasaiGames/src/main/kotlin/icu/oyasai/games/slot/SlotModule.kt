package icu.oyasai.games.slot

import icu.oyasai.games.OyasaiGamesPlugin
import io.oyasai.economy.api.OyasaiEconomyApi
import java.io.File
import org.bukkit.Bukkit
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.command.TabCompleter
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.HandlerList
import org.bukkit.event.Listener
import org.bukkit.event.block.*
import org.bukkit.event.entity.EntityExplodeEvent
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.event.player.*
import org.bukkit.event.server.PluginEnableEvent
import org.bukkit.inventory.EquipmentSlot

class SlotModule(private val plugin: OyasaiGamesPlugin) : Listener, CommandExecutor, TabCompleter {
  private val folder = File(plugin.dataFolder, "slot")
  private var economy: OyasaiEconomyApi? = null
  private var active = false
  private val catalog = SlotCatalog(plugin, folder)
  private val display = SlotDisplay(plugin, catalog) { economy }
  private val spins = SlotSpins(plugin, folder, catalog, display) { economy }
  private val machines
    get() = catalog.machines

  private fun load() = catalog.load(spins.isEmpty())

  private fun open(player: Player, machine: SlotMachine) =
      display.open(player, machine, spins::currentInventory)

  fun enable() {
    val command = plugin.getCommand("oslot") ?: error("oslot missing")
    command.setExecutor(this)
    command.tabCompleter = this
    if (!plugin.config.getBoolean("games.slot.enabled", true)) return
    if (plugin.server.pluginManager.isPluginEnabled("SlotMachine")) {
      plugin.logger.warning("slot: 外製SlotMachineが有効なため起動しません。")
      return
    }
    if (!plugin.server.pluginManager.isPluginEnabled("OyasaiEconomy")) {
      plugin.logger.warning("slot: OyasaiEconomyがないため起動しません。")
      return
    }
    economy = plugin.server.servicesManager.getRegistration(OyasaiEconomyApi::class.java)?.provider
    if (economy == null) {
      plugin.logger.warning("slot: OyasaiEconomy経済がないため起動しません。")
      return
    }
    val imported = importLegacySlot(folder, File(plugin.dataFolder.parentFile, "SlotMachine"))
    if (imported)
        plugin.logger.info(
            "slot: 初回取り込み machines=${File(folder, "machines").listFiles()?.count { it.extension == "yml" } ?: 0}, players=${File(folder, "players").listFiles()?.count { it.extension == "yml" } ?: 0}"
        )
    if (!folder.exists()) {
      File(folder, "machines").mkdirs()
      saveSlotFile(
          File(folder, "config.yml"),
          "luckLevelToPercentConversion: 12.5\nbadLuckLevelToPercentConversion: -12.5\n",
      )
    }
    load()
    spins.recoverPayments()
    active = true
    plugin.server.pluginManager.registerEvents(this, plugin)
    plugin.logger.info("slot: ${machines.size}台を有効化しました。")
  }

  @EventHandler(ignoreCancelled = true)
  fun interact(event: PlayerInteractEvent) {
    if (!active || event.hand != EquipmentSlot.HAND || event.action != Action.RIGHT_CLICK_BLOCK)
        return
    val machine = event.clickedBlock?.let { catalog.at(it) } ?: return
    event.isCancelled = true
    open(event.player, catalog.target(machine))
  }

  @EventHandler(ignoreCancelled = true)
  fun entity(event: PlayerInteractEntityEvent) {
    if (!active || event.hand != EquipmentSlot.HAND) return
    val machine =
        machines.values.firstOrNull {
          it.yaml.getString("entityUID") == event.rightClicked.uniqueId.toString()
        } ?: return
    event.isCancelled = true
    open(event.player, catalog.target(machine))
  }

  @EventHandler(ignoreCancelled = true)
  fun breakBlock(event: BlockBreakEvent) {
    if (catalog.at(event.block)?.yaml?.getBoolean("locked") == true) event.isCancelled = true
  }

  @EventHandler(ignoreCancelled = true)
  fun explode(event: EntityExplodeEvent) {
    event.blockList().removeIf { catalog.at(it)?.yaml?.getBoolean("locked") == true }
  }

  @EventHandler(ignoreCancelled = true)
  fun explodeBlock(event: BlockExplodeEvent) {
    event.blockList().removeIf { catalog.at(it)?.yaml?.getBoolean("locked") == true }
  }

  @EventHandler(ignoreCancelled = true)
  fun piston(event: BlockPistonExtendEvent) {
    if (event.blocks.any { catalog.at(it)?.yaml?.getBoolean("locked") == true })
        event.isCancelled = true
  }

  @EventHandler(ignoreCancelled = true)
  fun pistonBack(event: BlockPistonRetractEvent) {
    if (event.blocks.any { catalog.at(it)?.yaml?.getBoolean("locked") == true })
        event.isCancelled = true
  }

  @EventHandler
  fun coexist(event: PluginEnableEvent) {
    if (event.plugin.name == "SlotMachine" && active) {
      plugin.logger.warning("slot: SlotMachineが有効になったため停止します。")
      disable()
    }
  }

  @EventHandler
  fun click(event: InventoryClickEvent) {
    val view = event.view.topInventory.holder as? SlotView ?: return
    event.isCancelled = true
    val player = event.whoClicked as? Player ?: return
    if (!active || player.uniqueId != view.owner) return
    val machine = machines[view.machine] ?: return
    val inventory = event.view.topInventory
    val clicked = event.rawSlot
    // Bukkit forbids opening/closing inventories inside InventoryClickEvent.
    Bukkit.getScheduler()
        .runTask(
            plugin,
            Runnable {
              if (!active || !player.isOnline || player.openInventory.topInventory !== inventory)
                  return@Runnable
              if (view.preview) {
                when (clicked) {
                  45 -> display.preview(player, machine, view.page - 1)
                  53 -> display.preview(player, machine, view.page + 1)
                  49 -> open(player, machine)
                }
              } else
                  when (clicked) {
                    leverSlot(machine.visual) -> spins.play(player, machine, inventory)
                    previewSlot(machine.visual) ->
                        if (
                            machine.yaml.getBoolean("allowContentPreview") &&
                                !spins.containsKey(player.uniqueId to machine.id)
                        )
                            display.preview(player, machine, 0)
                  }
            },
        )
  }

  @EventHandler
  fun drag(event: InventoryDragEvent) {
    if (event.view.topInventory.holder is SlotView) event.isCancelled = true
  }

  @EventHandler
  fun quit(event: PlayerQuitEvent) {
    spins.quit(event)
  }

  @EventHandler
  fun death(event: PlayerDeathEvent) {
    spins.death(event)
  }

  fun reload() {
    if (spins.isNotEmpty()) {
      plugin.logger.warning("slot: 抽選中のためモジュールの再設定を延期しました。")
      return
    }
    disable()
    enable()
  }

  fun disable() {
    active = false
    spins.abortAll()
    for (player in Bukkit.getOnlinePlayers()) if (
        player.openInventory.topInventory.holder is SlotView
    )
        player.closeInventory()
    HandlerList.unregisterAll(this)
    if (catalog.config.getBoolean("backupMachinesOnPluginUnload")) {
      runCatching {
            val backup = File(folder, "machinesLastBackup")
            backup.mkdirs()
            for (file in
                File(folder, "machines").listFiles().orEmpty().filter {
                  it.extension == "yml"
                }) java.nio.file.Files.copy(
                file.toPath(),
                File(backup, file.name).toPath(),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING,
            )
          }
          .onFailure { plugin.logger.warning("slot: 台バックアップを保存できませんでした。") }
    }
  }

  override fun onCommand(
      sender: CommandSender,
      command: Command,
      label: String,
      args: Array<out String>,
  ): Boolean {
    if (!sender.hasPermission("oyasaigames.slot.admin")) {
      sender.sendMessage("権限がありません。")
      return true
    }
    if (!active) {
      sender.sendMessage("slotモジュールは無効です。")
      return true
    }
    try {
      when (args.firstOrNull()?.lowercase()) {
        "list" ->
            for (machine in machines.values) sender.sendMessage("${machine.id}: ${machine.name}")
        "info" -> {
          val id =
              matchingSlot(args.drop(1).joinToString(" "), machines.mapValues { it.value.name })
                  ?: error("台UUIDまたは一意な台名を指定してください。")
          val placed = machines.getValue(id)
          val machine = catalog.target(placed)
          sender.sendMessage(
              "${placed.id}: ${machine.name} / ${placed.yaml.getString("machineType")} / ${machine.visual} / price=${machine.price} / chance=${machine.yaml.getDouble("chanceToWin")} / timesUsed=${machine.yaml.getLong("timesUsed")} / cooldown=${machine.yaml.getLong("cooldown")} / 景品=${machine.prizes.size}"
          )
        }
        "reload" -> {
          load()
          sender.sendMessage("slotを再読み込みしました。")
        }
        else -> sender.sendMessage("/oslot list | info <台UUID/台名> | reload")
      }
    } catch (failure: Exception) {
      sender.sendMessage("slot: ${failure.message?.substringBefore('\n')}")
    }
    return true
  }

  override fun onTabComplete(
      sender: CommandSender,
      command: Command,
      alias: String,
      args: Array<out String>,
  ): List<String> {
    if (!sender.hasPermission("oyasaigames.slot.admin")) return emptyList()
    val options =
        if (args.size == 1) listOf("list", "info", "reload")
        else if (args.size == 2 && args[0] == "info") machines.keys.map { it.toString() }
        else emptyList()
    return options.filter { it.startsWith(args.lastOrNull() ?: "", true) }
  }
}
