package io.oyasai.worldgen.world

import io.oyasai.worldgen.config.OwgConfig
import io.oyasai.worldgen.config.OwgWorldConfig
import org.bukkit.GameMode
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.plugin.java.JavaPlugin

internal fun Player.hasWorldBypass(type: String, worldName: String): Boolean {
  val node = "mv.bypass.$type.$worldName"
  // Bukkit grants unregistered permissions to operators by default. A bypass must be assigned.
  return isPermissionSet(node) && hasPermission(node)
}

internal fun enforceWorldEntry(player: Player, height: OwgWorldConfig?, normal: NormalWorld?) {
  if (height == null && normal == null) return
  // Only worlds with an explicit game mode change it; others keep the player's own mode.
  val mode = if (height != null) height.gameMode else normal?.gameMode
  if (
      mode != null &&
          player.gameMode != mode &&
          !player.hasWorldBypass("gamemode", player.world.name)
  ) {
    player.gameMode = mode
  }
  when (player.gameMode) {
    GameMode.SPECTATOR -> {
      player.allowFlight = true
      player.isFlying = true
    }
    GameMode.CREATIVE -> player.allowFlight = true
    else -> {
      // MV leaves flight granted by another plugin in place when allow-flight is true.
      val allow = height?.allowFlight ?: (normal?.allowFlight == true && player.allowFlight)
      if (!allow && player.isFlying) player.isFlying = false
      player.allowFlight = allow
    }
  }
}

internal class WorldEntryListener(
    private val plugin: JavaPlugin,
    private val config: () -> OwgConfig,
    private val normalWorlds: NormalWorlds?,
) : Listener {
  private fun schedule(player: Player) {
    plugin.server.scheduler.runTask(
        plugin,
        Runnable {
          if (player.isOnline) {
            enforceWorldEntry(
                player,
                config().worlds[player.world.name],
                normalWorlds?.entry(player.world),
            )
          }
        },
    )
  }

  @EventHandler(priority = EventPriority.MONITOR)
  fun onJoin(event: PlayerJoinEvent) = schedule(event.player)

  @EventHandler(priority = EventPriority.MONITOR)
  fun onChangedWorld(event: PlayerChangedWorldEvent) = schedule(event.player)
}
