package io.oyasai.worldgen.world

import com.destroystokyo.paper.event.player.PlayerAdvancementCriterionGrantEvent
import org.bukkit.Material
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.entity.CreatureSpawnEvent
import org.bukkit.event.entity.EntityRegainHealthEvent
import org.bukkit.event.entity.EntitySpawnEvent
import org.bukkit.event.entity.FoodLevelChangeEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerPortalEvent
import org.bukkit.event.player.PlayerRespawnEvent
import org.bukkit.event.player.PlayerTeleportEvent
import org.bukkit.event.weather.ThunderChangeEvent
import org.bukkit.event.weather.WeatherChangeEvent
import org.bukkit.event.world.PortalCreateEvent

internal class WorldRulesListener(private val registry: NormalWorlds) : Listener {
  @EventHandler(ignoreCancelled = true)
  fun onFood(event: FoodLevelChangeEvent) {
    val player = event.entity as? Player ?: return
    if (event.foodLevel < player.foodLevel && registry.entry(player.world)?.hunger == false) {
      event.isCancelled = true
    }
  }

  @EventHandler(ignoreCancelled = true)
  fun onHeal(event: EntityRegainHealthEvent) {
    if (
        event.regainReason == EntityRegainHealthEvent.RegainReason.REGEN &&
            registry.entry(event.entity.world)?.autoHeal == false
    )
        event.isCancelled = true
  }

  @EventHandler(ignoreCancelled = true)
  fun onAdvancement(event: PlayerAdvancementCriterionGrantEvent) {
    if (registry.entry(event.player.world)?.allowAdvancementGrant == false) event.isCancelled = true
  }

  @EventHandler(ignoreCancelled = true)
  fun onWeather(event: WeatherChangeEvent) {
    if (event.toWeatherState() && registry.entry(event.world)?.allowWeather == false)
        event.isCancelled = true
  }

  @EventHandler(ignoreCancelled = true)
  fun onThunder(event: ThunderChangeEvent) {
    if (event.toThunderState() && registry.entry(event.world)?.allowWeather == false)
        event.isCancelled = true
  }

  @EventHandler(ignoreCancelled = true)
  fun onCreatureSpawn(event: CreatureSpawnEvent) {
    if (
        event.spawnReason !in exemptSpawnReasons &&
            registry.entry(event.location.world)?.allowsSpawn(event.entity.spawnCategory) == false
    ) {
      event.isCancelled = true
    }
  }

  @EventHandler(ignoreCancelled = true)
  fun onEntitySpawn(event: EntitySpawnEvent) {
    if (
        event.entity !is LivingEntity &&
            registry.entry(event.location.world)?.allowsSpawn(event.entity.spawnCategory) == false
    ) {
      event.isCancelled = true
    }
  }

  @EventHandler(priority = EventPriority.LOW)
  fun onRespawn(event: PlayerRespawnEvent) {
    if (event.respawnReason != PlayerRespawnEvent.RespawnReason.DEATH) return
    val destination = registry.entry(event.respawnLocation.world)
    if (event.isBedSpawn && destination?.bedRespawn != false) return
    if (event.isAnchorSpawn && destination?.anchorRespawn != false) return
    val world = event.player.world
    if (registry.entry(world) != null) event.respawnLocation = registry.spawn(world)
    else if (destination != null)
        event.respawnLocation = registry.spawn(event.respawnLocation.world)
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
  fun onTeleport(event: PlayerTeleportEvent) {
    val world = event.to.world
    if (event.from.world == world) return
    val entry = registry.entry(world) ?: return
    if (
        entry.playerLimit < 0 ||
            world.players.size < entry.playerLimit ||
            event.player.hasWorldBypass("playerlimit", entry.name)
    )
        return
    event.isCancelled = true
    event.player.sendMessage("[MV] ${entry.name} は入場上限（${entry.playerLimit}人）に達しています")
  }

  // PlayerPortalEvent has its own handler list. Check after OWG resolves portal destinations.
  @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
  fun onPortal(event: PlayerPortalEvent) = onTeleport(event)

  @EventHandler(ignoreCancelled = true)
  fun onPortalCreate(event: PortalCreateEvent) {
    val type =
        when (event.reason) {
          PortalCreateEvent.CreateReason.FIRE ->
              if (event.blocks.any { it.type == Material.NETHER_PORTAL }) "nether" else return
          PortalCreateEvent.CreateReason.NETHER_PAIR -> "nether"
          PortalCreateEvent.CreateReason.END_PLATFORM -> "end"
        }
    val form = registry.entry(event.world)?.portalForm ?: return
    if (form != "all" && form != type) event.isCancelled = true
  }

  @EventHandler(ignoreCancelled = true)
  fun onEndPortalFrame(event: PlayerInteractEvent) {
    if (
        event.action != Action.RIGHT_CLICK_BLOCK ||
            event.clickedBlock?.type != Material.END_PORTAL_FRAME ||
            event.item?.type != Material.ENDER_EYE
    )
        return
    val form = registry.entry(event.player.world)?.portalForm ?: return
    if (form != "all" && form != "end") event.isCancelled = true
  }

  companion object {
    private val exemptSpawnReasons =
        setOf(
            CreatureSpawnEvent.SpawnReason.CUSTOM,
            CreatureSpawnEvent.SpawnReason.COMMAND,
            CreatureSpawnEvent.SpawnReason.BREEDING,
            CreatureSpawnEvent.SpawnReason.SPAWNER_EGG,
        )
  }
}
