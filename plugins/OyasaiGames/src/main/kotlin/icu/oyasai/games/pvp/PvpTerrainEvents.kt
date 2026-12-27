package icu.oyasai.games.pvp

import java.util.logging.Level
import org.bukkit.entity.Player
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockBurnEvent
import org.bukkit.event.block.BlockExplodeEvent
import org.bukkit.event.block.BlockFadeEvent
import org.bukkit.event.block.BlockFromToEvent
import org.bukkit.event.block.BlockGrowEvent
import org.bukkit.event.block.BlockIgniteEvent
import org.bukkit.event.block.BlockPistonExtendEvent
import org.bukkit.event.block.BlockPistonRetractEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.block.BlockSpreadEvent
import org.bukkit.event.block.LeavesDecayEvent
import org.bukkit.event.entity.CreatureSpawnEvent
import org.bukkit.event.entity.EntityExplodeEvent
import org.bukkit.event.entity.EntityPickupItemEvent
import org.bukkit.event.entity.EntitySpawnEvent
import org.bukkit.event.entity.FoodLevelChangeEvent
import org.bukkit.event.hanging.HangingBreakEvent
import org.bukkit.event.hanging.HangingPlaceEvent
import org.bukkit.event.inventory.CraftItemEvent
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.event.player.PlayerCommandPreprocessEvent
import org.bukkit.event.player.PlayerDropItemEvent
import org.bukkit.event.player.PlayerPickupArrowEvent
import org.bukkit.event.player.PlayerTeleportEvent

internal fun PvpModule.handleBreak(e: BlockBreakEvent) {
  val p = players[e.player.uniqueId]
  if (
      p != null && !p.fighting ||
          protected(e.block.location, "BREAK") ||
          p?.arena
              ?.config
              ?.yaml
              ?.getStringList("block.blacklist.break")
              ?.contains(e.block.type.name) == true
  ) {
    e.isCancelled = true
    return
  }
  try {
    arenas.values.filter { it.phase == "running" }.forEach { it.terrain.beforeChange(e.block) }
  } catch (ex: Exception) {
    e.isCancelled = true
    plugin.logger.log(Level.SEVERE, "Terrain journal failed", ex)
  }
}

internal fun PvpModule.handlePlace(e: BlockPlaceEvent) {
  val p = players[e.player.uniqueId]
  if (p != null && !p.fighting || protected(e.block.location, "PLACE")) {
    e.isCancelled = true
    return
  }
  try {
    arenas.values
        .filter { it.phase == "running" }
        .forEach { it.terrain.beforeReplaced(e.blockReplacedState) }
  } catch (ex: Exception) {
    e.isCancelled = true
    plugin.logger.log(Level.SEVERE, "Terrain journal failed", ex)
  }
}

internal fun PvpModule.handleExplosion(e: EntityExplodeEvent) {
  e.blockList().removeIf { protected(it.location, "TNTBREAK") }
  try {
    e.blockList().forEach { block ->
      arenas.values.filter { it.phase == "running" }.forEach { it.terrain.beforeChange(block) }
    }
  } catch (ex: Exception) {
    e.isCancelled = true
    plugin.logger.log(Level.SEVERE, "Terrain journal failed", ex)
  }
}

internal fun PvpModule.handleBlockExplosion(e: BlockExplodeEvent) {
  e.blockList().removeIf { protected(it.location, "TNTBREAK") }
  try {
    e.blockList().forEach { block ->
      arenas.values.filter { it.phase == "running" }.forEach { it.terrain.beforeChange(block) }
    }
  } catch (ex: Exception) {
    e.isCancelled = true
    plugin.logger.log(Level.SEVERE, "Terrain journal failed", ex)
  }
}

internal fun PvpModule.handleDrop(e: PlayerDropItemEvent) {
  val p = players[e.player.uniqueId]
  if (p != null && !p.fighting || protected(e.player.location, "DROP")) e.isCancelled = true
}

internal fun PvpModule.handlePickup(e: EntityPickupItemEvent) {
  val p = players[e.entity.uniqueId]
  if (p != null && !p.fighting || protected(e.entity.location, "PICKUP")) e.isCancelled = true
}

internal fun PvpModule.handlePickupArrow(e: PlayerPickupArrowEvent) {
  val p = players[e.player.uniqueId]
  if (p != null && !p.fighting || protected(e.player.location, "PICKUP")) e.isCancelled = true
}

internal fun PvpModule.handleClick(e: InventoryClickEvent) {
  val p = players[e.whoClicked.uniqueId] ?: return
  if (
      !p.fighting ||
          e.view.topInventory.location?.let { location ->
            protected(location, "INVENTORY") ||
                p.arena.config.regions.none { it.contains(location) }
          } == true ||
          e.slotType == org.bukkit.event.inventory.InventoryType.SlotType.ARMOR &&
              p.arena.config.bool("uses.woolHead")
  )
      e.isCancelled = true
}

internal fun PvpModule.handleDrag(e: InventoryDragEvent) {
  val p = players[e.whoClicked.uniqueId] ?: return
  if (
      !p.fighting ||
          e.view.topInventory.location?.let { location ->
            protected(location, "INVENTORY") ||
                p.arena.config.regions.none { it.contains(location) }
          } == true
  )
      e.isCancelled = true
}

internal fun PvpModule.handleCommand(e: PlayerCommandPreprocessEvent) {
  val p = players[e.player.uniqueId] ?: return
  val name = e.message.substringBefore(' ').removePrefix("/").substringAfter(':').lowercase()
  if (
      name !in setOf("pa", "pvparena", "ogpa") &&
          p.arena.config.yaml.getStringList("cmds.whitelist").none { it.equals(name, true) } &&
          global.getStringList("whitelist").none { it.equals(name, true) }
  )
      e.isCancelled = true
}

internal fun PvpModule.handleFood(e: FoodLevelChangeEvent) {
  val p = players[e.entity.uniqueId] ?: return
  if (!p.fighting || !p.arena.config.bool("player.hunger", true)) e.isCancelled = true
}

internal fun PvpModule.handleIgnite(e: BlockIgniteEvent) {
  if (protected(e.block.location, "FIRE")) e.isCancelled = true
}

internal fun PvpModule.handleBurn(e: BlockBurnEvent) {
  if (protected(e.block.location, "FIRE")) e.isCancelled = true
  else
      runCatching {
            arenas.values
                .filter { it.phase == "running" }
                .forEach { it.terrain.beforeChange(e.block) }
          }
          .onFailure { e.isCancelled = true }
}

internal fun PvpModule.handleSpread(e: BlockSpreadEvent) {
  if (protected(e.block.location, "NATURE")) e.isCancelled = true
}

internal fun PvpModule.handleGrow(e: BlockGrowEvent) {
  if (protected(e.block.location, "NATURE")) e.isCancelled = true
}

internal fun PvpModule.handleEntitySpawn(e: EntitySpawnEvent) {
  if (e.entity is Player) return
  arenas.values
      .filter {
        it.phase == "running" && it.config.regions.any { region -> region.contains(e.location) }
      }
      .forEach { it.spawnedEntities.add(e.entity.uniqueId) }
}

internal fun PvpModule.handleCraft(e: org.bukkit.event.inventory.CraftItemEvent) {
  if (protected(e.whoClicked.location, "CRAFT")) e.isCancelled = true
}

internal fun PvpModule.handleHanging(e: org.bukkit.event.hanging.HangingBreakEvent) {
  if (protected(e.entity.location, "PAINTING")) e.isCancelled = true
}

internal fun PvpModule.handleHangingPlace(e: org.bukkit.event.hanging.HangingPlaceEvent) {
  if (protected(e.entity.location, "PAINTING")) e.isCancelled = true
}

internal fun PvpModule.handleFlow(e: BlockFromToEvent) {
  if (protected(e.toBlock.location, "NATURE")) e.isCancelled = true
}

internal fun PvpModule.handleDecay(e: LeavesDecayEvent) {
  if (protected(e.block.location, "NATURE")) e.isCancelled = true
}

internal fun PvpModule.handleFade(e: BlockFadeEvent) {
  if (protected(e.block.location, "NATURE")) e.isCancelled = true
}

internal fun PvpModule.handleSpawn(e: CreatureSpawnEvent) {
  if (protected(e.location, "MOBS")) e.isCancelled = true
}

internal fun PvpModule.handlePiston(e: BlockPistonExtendEvent) {
  if (
      e.blocks.any {
        protected(it.location, "PISTON") ||
            protected(it.getRelative(e.direction).location, "PISTON")
      }
  )
      e.isCancelled = true
}

internal fun PvpModule.handlePistonRetract(e: BlockPistonRetractEvent) {
  if (e.blocks.any { protected(it.location, "PISTON") }) e.isCancelled = true
}

internal fun PvpModule.handleTeleport(e: PlayerTeleportEvent) {
  if (e.cause == PlayerTeleportEvent.TeleportCause.PLUGIN) return
  val p = players[e.player.uniqueId]
  if (p != null && (!p.fighting || protected(e.from, "TELEPORT"))) e.isCancelled = true
}
