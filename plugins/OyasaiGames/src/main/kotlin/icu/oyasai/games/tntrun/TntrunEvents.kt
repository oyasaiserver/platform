package icu.oyasai.games.tntrun

import org.bukkit.entity.Player
import org.bukkit.entity.Projectile
import org.bukkit.event.block.Action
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
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerSwapHandItemsEvent
import org.bukkit.event.player.PlayerTeleportEvent
import org.bukkit.event.player.PlayerToggleFlightEvent

internal fun TntrunModule.handleClick(e: PlayerInteractEvent) {
  if (e.hand != org.bukkit.inventory.EquipmentSlot.HAND) return
  if (e.action == Action.RIGHT_CLICK_BLOCK) {
    val block = e.clickedBlock ?: return
    val entry = signEntries().firstOrNull { it.second.block == block }
    if (entry != null) {
      e.isCancelled = true
      try {
        joinGroup(e.player, arenas[arenaName(entry.first, arenas.keys)] ?: error("このアリーナは無効です"))
      } catch (ex: Exception) {
        e.player.sendMessage("TNTRun: ${ex.message}")
      }
      return
    }
  }
  val p = players[e.player.uniqueId]
  if (p == null) {
    if (e.clickedBlock?.let { matchAt(it.location) } != null) e.isCancelled = true
    return
  }
  e.isCancelled = true
  if (e.action != Action.RIGHT_CLICK_AIR && e.action != Action.RIGHT_CLICK_BLOCK) return
  val slot = e.player.inventory.heldItemSlot
  val key =
      listOf("vote", "info", "shop", "stats", "leave").firstOrNull {
        global.getBoolean("items.$it.use", true) &&
            slot ==
                global.getInt(
                    "items.$it.slot",
                    mapOf("vote" to 0, "info" to 1, "shop" to 2, "stats" to 3, "leave" to 8)[it]!!,
                )
      } ?: return
  try {
    when (key) {
      "leave" -> safelyLeave(p)
      "vote" -> vote(p)
      "shop" -> openShop(p)
      "stats" -> e.player.sendMessage("TNTRun: ${data.stats(e.player.uniqueId)}")
      else ->
          e.player.sendMessage(
              "${p.match.config.name}: ${p.match.rules.active.size}/${p.match.config.maximum}"
          )
    }
  } catch (ex: Exception) {
    e.player.sendMessage("TNTRun: ${ex.message}")
  }
}

internal fun TntrunModule.handleInventory(e: InventoryClickEvent) {
  val p = players[e.whoClicked.uniqueId] ?: return
  e.isCancelled = true
  val holder = e.view.topInventory.holder as? RunShopHolder ?: return
  if (e.clickedInventory != e.view.topInventory || !e.isLeftClick || e.isShiftClick) return
  val key = holder.offers[e.rawSlot] ?: return
  try {
    buy(p, key)
    openShop(p)
  } catch (ex: Exception) {
    p.player.sendMessage("TNTRun: ${ex.message}")
    if (bankHasUncertainty(p.player.uniqueId)) isolated(p.match) { throw ex }
  }
}

internal fun TntrunModule.handleInteractEntity(e: PlayerInteractEntityEvent) {
  if (e.player.uniqueId in players) e.isCancelled = true
}

internal fun TntrunModule.handleDamageEntity(e: EntityDamageByEntityEvent) {
  val source = e.damager.let { if (it is Projectile) it.shooter else it } as? Player
  if (source?.uniqueId in players && e.entity !is Player) e.isCancelled = true
}

internal fun TntrunModule.handleBucket(e: PlayerBucketEmptyEvent) {
  if (e.player.uniqueId in players || matchAt(e.block.location) != null) e.isCancelled = true
}

internal fun TntrunModule.handleBucketFill(e: PlayerBucketFillEvent) {
  if (e.player.uniqueId in players || matchAt(e.block.location) != null) e.isCancelled = true
}

internal fun TntrunModule.handleGrow(e: BlockGrowEvent) {
  if (matchAt(e.block.location) != null) e.isCancelled = true
}

internal fun TntrunModule.handleSpread(e: BlockSpreadEvent) {
  if (matchAt(e.block.location) != null) e.isCancelled = true
}

internal fun TntrunModule.handlePhysics(e: BlockPhysicsEvent) {
  if (
      matchAt(e.block.location)?.rules?.phase in
          listOf(Phase.RUNNING, Phase.REGENERATING, Phase.FAILED)
  )
      e.isCancelled = true
}

internal fun TntrunModule.handleHunger(e: FoodLevelChangeEvent) {
  if (e.entity.uniqueId in players) e.isCancelled = true
}

internal fun TntrunModule.handleDrag(e: InventoryDragEvent) {
  if (e.whoClicked.uniqueId in players) e.isCancelled = true
}

internal fun TntrunModule.handleDrop(e: PlayerDropItemEvent) {
  if (e.player.uniqueId in players || matchAt(e.itemDrop.location) != null) e.isCancelled = true
}

internal fun TntrunModule.handlePickup(e: EntityPickupItemEvent) {
  if (e.entity.uniqueId in players || matchAt(e.item.location) != null) e.isCancelled = true
}

internal fun TntrunModule.handleSwap(e: PlayerSwapHandItemsEvent) {
  if (e.player.uniqueId in players) e.isCancelled = true
}

internal fun TntrunModule.handleQuit(e: PlayerQuitEvent) {
  players[e.player.uniqueId]?.let { safelyLeave(it) }
  parties.leave(e.player.uniqueId)
}

internal fun TntrunModule.handleDeath(e: PlayerDeathEvent) {
  if (store.pending(e.entity)) {
    e.drops.clear()
    e.droppedExp = 0
    e.keepInventory = true
    e.keepLevel = true
    players[e.entity.uniqueId]?.let { safelyLeave(it) }
  }
}

internal fun TntrunModule.handleDamage(e: EntityDamageEvent) {
  if (
      e is EntityDamageByEntityEvent &&
          e.damager is org.bukkit.entity.Firework &&
          "oyasaigames.tntrun.firework" in e.damager.scoreboardTags
  ) {
    e.isCancelled = true
    return
  }
  val target = e.entity as? Player ?: return
  val p = players[target.uniqueId]
  val source =
      (e as? EntityDamageByEntityEvent)?.damager.let { if (it is Projectile) it.shooter else it }
          as? Player
  val attacker = source?.let { players[it.uniqueId] }
  if (p == null) {
    if (attacker != null) e.isCancelled = true
    return
  }
  if (
      e.cause == EntityDamageEvent.DamageCause.FALL ||
          p.spectator ||
          p.match.rules.phase != Phase.RUNNING ||
          p.match.config.yaml.getString("damageenabled", "NO") == "NO"
  ) {
    e.isCancelled = true
    return
  }
  if (
      e is EntityDamageByEntityEvent &&
          (attacker == null || attacker.match !== p.match || attacker.spectator)
  ) {
    e.isCancelled = true
    return
  }
  if (
      source != null &&
          source.inventory.itemInMainHand.type.isAir &&
          !p.match.config.yaml.getBoolean("punchDamage", true)
  ) {
    e.isCancelled = true
    return
  }
  if (e.finalDamage >= target.health) {
    e.isCancelled = true
    isolated(p.match) {
      p.match.rules.remove(listOf(target.uniqueId))
      eliminate(p)
    }
  }
}

internal fun TntrunModule.handleFlight(e: PlayerToggleFlightEvent) {
  val p = players[e.player.uniqueId] ?: return
  e.isCancelled = true
  e.player.isFlying = false
  if (
      p.spectator ||
          p.match.rules.phase != Phase.RUNNING ||
          !p.match.config.yaml.getBoolean("allowDoublejumps", true)
  )
      return
  val id = e.player.uniqueId
  if (data.jumps(id) <= 0) return
  isolated(p.match) {
    data.setJumps(id, data.jumps(id) - 1)
    e.player.allowFlight = false
    e.player.velocity =
        e.player.location.direction
            .multiply(global.getDouble("doublejumps.multiplier", 1.5))
            .setY(global.getDouble("doublejumps.height", 0.7))
  }
}

internal fun TntrunModule.handleTeleportEvent(e: PlayerTeleportEvent) {
  if (e.player.uniqueId in players && !internalTeleport) {
    val p = players[e.player.uniqueId]!!
    if (
        p.spectator &&
            e.cause == PlayerTeleportEvent.TeleportCause.SPECTATE &&
            matchAt(e.to) === p.match
    )
        return
    e.isCancelled = true
  }
}

internal fun TntrunModule.handleCommand(e: PlayerCommandPreprocessEvent) {
  if (e.player.uniqueId !in players) return
  val command = e.message.trim().substringBefore(' ').removePrefix("/").lowercase()
  if (command.substringAfter(':') !in listOf("tntrun", "tr")) {
    e.isCancelled = true
    e.player.sendMessage("先に /tntrun leave で退出してください。")
  }
}

internal fun TntrunModule.handleBreakBlock(e: BlockBreakEvent) {
  if (e.player.uniqueId in players || matchAt(e.block.location) != null) e.isCancelled = true
}

internal fun TntrunModule.handlePlaceBlock(e: BlockPlaceEvent) {
  if (e.player.uniqueId in players || matchAt(e.block.location) != null) e.isCancelled = true
}

internal fun TntrunModule.handleEntityBlock(e: EntityChangeBlockEvent) {
  if (matchAt(e.block.location) != null) e.isCancelled = true
}

internal fun TntrunModule.handleExplode(e: EntityExplodeEvent) {
  e.blockList().removeIf { matchAt(it.location) != null }
}

internal fun TntrunModule.handleBlockExplode(e: BlockExplodeEvent) {
  e.blockList().removeIf { matchAt(it.location) != null }
}

internal fun TntrunModule.handleFlow(e: BlockFromToEvent) {
  if (matchAt(e.block.location) != null || matchAt(e.toBlock.location) != null) e.isCancelled = true
}

internal fun TntrunModule.handleBurn(e: BlockBurnEvent) {
  if (matchAt(e.block.location) != null) e.isCancelled = true
}

internal fun TntrunModule.handleFade(e: BlockFadeEvent) {
  if (matchAt(e.block.location) != null) e.isCancelled = true
}

internal fun TntrunModule.handleForm(e: BlockFormEvent) {
  if (matchAt(e.block.location) != null) e.isCancelled = true
}

internal fun TntrunModule.handlePiston(e: BlockPistonExtendEvent) {
  if (
      e.blocks.any {
        matchAt(it.location) != null || matchAt(it.getRelative(e.direction).location) != null
      }
  )
      e.isCancelled = true
}

internal fun TntrunModule.handlePistonBack(e: BlockPistonRetractEvent) {
  if (
      e.blocks.any {
        matchAt(it.location) != null || matchAt(it.getRelative(e.direction).location) != null
      }
  )
      e.isCancelled = true
}
