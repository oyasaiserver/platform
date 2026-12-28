package io.oyasai.directstate.phase

import com.destroystokyo.paper.event.server.ServerTickEndEvent
import com.destroystokyo.paper.event.server.ServerTickStartEvent
import io.papermc.paper.event.player.PlayerFailMoveEvent
import org.bukkit.GameMode
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockCanBuildEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerGameModeChangeEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerToggleFlightEvent

/** PhaseBuildのTick更新および飛行・移動・ブロック変更イベントを管理するリスナ */
internal class PhaseListener(
    private val manager: PhaseManager,
) : Listener {

  @EventHandler
  fun onTickStart(event: ServerTickStartEvent) {
    manager.onTickStart()
  }

  @EventHandler
  fun onTickEnd(event: ServerTickEndEvent) {
    manager.onTickEnd()
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun onToggleFlight(event: PlayerToggleFlightEvent) {
    val player = event.player
    if (!manager.isPhaseActive(player)) {
      return
    }
    if (!event.isFlying) {
      // If player is currently overlapping a solid block, prevent suffocation/falling by keeping
      // flight
      if (manager.isInsideSolidBlock(player)) {
        event.isCancelled = true
        return
      }
      // Otherwise, allow landing and pause phasing immediately
      manager.onFlightStateChanged(player, flying = false)
    } else {
      manager.onFlightStateChanged(player, flying = true)
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  fun onPlayerFailMove(event: PlayerFailMoveEvent) {
    val player = event.player
    if (!manager.isPhaseActive(player) || !player.isFlying) {
      return
    }
    val reason = event.failReason
    if (
        reason == PlayerFailMoveEvent.FailReason.CLIPPED_INTO_BLOCK ||
            reason == PlayerFailMoveEvent.FailReason.MOVED_WRONGLY
    ) {
      event.isAllowed = true
      event.logWarning = false
    }
  }

  @EventHandler
  fun onJoin(event: PlayerJoinEvent) {
    manager.syncPlayer(event.player)
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  fun onGameModeChange(event: PlayerGameModeChangeEvent) {
    if (event.newGameMode != GameMode.CREATIVE) {
      if (manager.isPhaseActive(event.player)) {
        manager.disable(event.player, notify = true, persist = false)
      }
    } else {
      manager.syncPlayer(event.player, targetGameMode = event.newGameMode)
    }
  }

  @EventHandler
  fun onQuit(event: PlayerQuitEvent) {
    manager.disable(event.player, notify = false, persist = false)
  }

  @EventHandler
  fun onChangedWorld(event: PlayerChangedWorldEvent) {
    manager.clearPlayerOnWorldChange(event.player)
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  fun onBlockBreak(event: BlockBreakEvent) {
    manager.onBlockModified(event.block.location)
  }

  @EventHandler(priority = EventPriority.HIGH)
  fun onBlockCanBuild(event: BlockCanBuildEvent) {
    if (event.isBuildable) {
      return
    }
    val player = event.player ?: return
    if (manager.canBuildThroughSelf(player, event.block, event.blockData)) {
      event.isBuildable = true
    }
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  fun onBlockPlace(event: BlockPlaceEvent) {
    manager.onBlockPlaced(event.player, event.blockPlaced.location)
  }
}
