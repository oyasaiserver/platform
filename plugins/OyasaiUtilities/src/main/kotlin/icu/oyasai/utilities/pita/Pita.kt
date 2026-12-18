package icu.oyasai.utilities.pita

import icu.oyasai.utilities.YamlConfig
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import org.bukkit.Bukkit
import org.bukkit.Input
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerGameModeChangeEvent
import org.bukkit.event.player.PlayerInputEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerTeleportEvent
import org.bukkit.event.player.PlayerToggleFlightEvent
import org.bukkit.util.Vector

object Pita : Listener, CommandExecutor {

  private val enabledPlayers = mutableSetOf<UUID>()
  private var defaultEnabled = false
  private val config by lazy { YamlConfig("Pita/config.yml", true) }
  private val dataFile by lazy { YamlConfig("Pita/data.yml") }

  private val wasMoving = ConcurrentHashMap<UUID, Boolean>()

  fun onEnable() {
    // load config
    config.saveDefault()
    defaultEnabled = config.getBoolean("default-enabled", false)

    // load data
    loadData()
  }

  fun onDisable() {
    wasMoving.clear()
    saveData()
  }

  private fun isEnabled(player: Player): Boolean {
    return defaultEnabled || enabledPlayers.contains(player.uniqueId)
  }

  private fun isAnyMovementKeyPressed(input: Input): Boolean {
    return input.isForward ||
        input.isBackward ||
        input.isLeft ||
        input.isRight ||
        input.isJump ||
        input.isSneak
  }

  private fun loadData() {
    dataFile.reload()
    val list = dataFile.getStringList("enabled-players")
    list.forEach { uuidString ->
      try {
        enabledPlayers.add(UUID.fromString(uuidString))
      } catch (_: Exception) {}
    }
  }

  private fun saveData() {
    dataFile.set("enabled-players", enabledPlayers.map { it.toString() })
    dataFile.save()
  }

  override fun onCommand(
      sender: CommandSender,
      command: Command,
      label: String,
      args: Array<out String>,
  ): Boolean {
    if (sender !is Player) {
      sender.sendMessage("This command can only be used by players.")
      return true
    }

    val uuid = sender.uniqueId
    if (enabledPlayers.contains(uuid)) {
      enabledPlayers.remove(uuid)
      wasMoving.remove(uuid)
      sender.sendMessage("§aPita Mode: §cOFF")
      Bukkit.getLogger().info("${sender.name} has disabled Pita Mode.")
    } else {
      enabledPlayers.add(uuid)
      sender.sendMessage("§aPita Mode: §bON (Pita!)")
      Bukkit.getLogger().info("${sender.name} has enabled Pita Mode.")
    }
    saveData()
    return true
  }

  @EventHandler
  fun onPlayerInput(event: PlayerInputEvent) {
    val player = event.player

    if (!isEnabled(player)) return

    if (!player.isFlying) {
      wasMoving.remove(player.uniqueId)
      return
    }

    val isMoving = isAnyMovementKeyPressed(event.input)
    val prevMoving = wasMoving.put(player.uniqueId, isMoving) ?: false

    if (prevMoving && !isMoving) {
      player.velocity = Vector(0.0, 0.0, 0.0)
    }
  }

  @EventHandler
  fun onToggleFlight(event: PlayerToggleFlightEvent) {
    if (!event.isFlying) {
      wasMoving.remove(event.player.uniqueId)
    }
  }

  @EventHandler
  fun onGameModeChange(event: PlayerGameModeChangeEvent) {
    wasMoving.remove(event.player.uniqueId)
  }

  @EventHandler
  fun onPlayerQuit(event: PlayerQuitEvent) {
    wasMoving.remove(event.player.uniqueId)
  }

  @EventHandler
  fun onPlayerTeleport(event: PlayerTeleportEvent) {
    wasMoving.remove(event.player.uniqueId)
  }
}
