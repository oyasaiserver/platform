package io.oyasai.telemetry.collector

import com.google.gson.Gson
import io.oyasai.telemetry.config.TelemetryConfig
import io.oyasai.telemetry.db.TelemetryWriter
import io.oyasai.telemetry.model.ActivityBits
import io.oyasai.telemetry.model.TelemetryRecord
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import org.bukkit.entity.Player
import org.bukkit.entity.Snowball
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.entity.ProjectileHitEvent
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.player.PlayerAdvancementDoneEvent
import org.bukkit.event.player.PlayerCommandPreprocessEvent
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.event.player.PlayerTeleportEvent
import org.bukkit.event.player.PlayerToggleSneakEvent

class StandardEventListener(
    private val config: TelemetryConfig,
    private val writer: TelemetryWriter,
    private val presence: PresenceCollector,
) : Listener {
  private val gson = Gson()
  private val lastSneakGreetMs = ConcurrentHashMap<UUID, Long>()

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  fun onMove(event: PlayerMoveEvent) {
    val from = event.from
    val to = event.to
    if (
        from.x == to.x &&
            from.y == to.y &&
            from.z == to.z &&
            from.yaw == to.yaw &&
            from.pitch == to.pitch
    ) {
      return
    }
    presence.markMovement(
        player = event.player,
        fromX = from.x,
        fromY = from.y,
        fromZ = from.z,
        toX = to.x,
        toY = to.y,
        toZ = to.z,
        toYaw = to.yaw,
        toPitch = to.pitch,
        fromYaw = from.yaw,
        fromPitch = from.pitch,
    )
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  fun onSneak(event: PlayerToggleSneakEvent) {
    val player = event.player
    presence.markBit(player.uniqueId, ActivityBits.BODY)
    if (!event.isSneaking) return
    // Detect quick sneak greetings toward nearest player within 8m (cooldown 5s).
    val now = System.currentTimeMillis()
    val prev = lastSneakGreetMs[player.uniqueId] ?: 0L
    if (now - prev < 5000L) return
    val nearest =
        player.world.players
            .asSequence()
            .filter { it.uniqueId != player.uniqueId && player.canSee(it) }
            .map { it to it.location.distanceSquared(player.location) }
            .filter { it.second <= 64.0 }
            .minByOrNull { it.second }
            ?.first ?: return
    lastSneakGreetMs[player.uniqueId] = now
    val loc = player.location
    writer.offer(
        TelemetryRecord.EventRecord(
            tsMs = now,
            serverId = config.serverId,
            worldName = loc.world?.name,
            x = loc.blockX,
            y = loc.blockY,
            z = loc.blockZ,
            actorUuid = player.uniqueId,
            actorMcid = player.name,
            targetUuid = nearest.uniqueId,
            targetMcid = nearest.name,
            domain = "social",
            action = "sneak_greet",
            entityKey = null,
            numVal = null,
            payloadJson = null,
        )
    )
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  fun onInventoryClick(event: InventoryClickEvent) {
    val player = event.whoClicked as? Player ?: return
    presence.markBit(player.uniqueId, ActivityBits.INTERACT_CMD)
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  fun onCommand(event: PlayerCommandPreprocessEvent) {
    val player = event.player
    presence.markBit(player.uniqueId, ActivityBits.INTERACT_CMD)
    val raw = event.message.trim().removePrefix("/")
    if (raw.isEmpty()) return
    val parts = raw.split(Regex("\\s+"))
    val label = parts[0].substringAfterLast(':').lowercase()
    if (label !in config.funCommands) return

    val args = if (parts.size > 1) parts.drop(1) else emptyList()
    var target: Player? = null
    for (arg in args) {
      val exact = player.server.getPlayerExact(arg)
      if (exact != null) {
        target = exact
        break
      }
    }
    val numericArg = args.firstNotNullOfOrNull { it.toDoubleOrNull() }
    val loc = player.location
    writer.offer(
        TelemetryRecord.EventRecord(
            tsMs = System.currentTimeMillis(),
            serverId = config.serverId,
            worldName = loc.world?.name,
            x = loc.blockX,
            y = loc.blockY,
            z = loc.blockZ,
            actorUuid = player.uniqueId,
            actorMcid = player.name,
            targetUuid = target?.uniqueId,
            targetMcid = target?.name,
            domain = "fun_cmd",
            action = label.take(32),
            entityKey = label.take(64),
            numVal = numericArg,
            payloadJson = null,
        )
    )
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  fun onTeleport(event: PlayerTeleportEvent) {
    if (
        event.cause == PlayerTeleportEvent.TeleportCause.UNKNOWN ||
            event.cause == PlayerTeleportEvent.TeleportCause.CHORUS_FRUIT ||
            event.cause == PlayerTeleportEvent.TeleportCause.ENDER_PEARL
    ) {
      return
    }
    val from = event.from
    val to = event.to
    val sameWorld = from.world?.uid == to.world?.uid
    val dist = if (sameWorld) from.distance(to) else -1.0
    if (sameWorld && dist < config.tpMinDistance) return

    // Only infer a target player if the teleport lands right next to someone (<= 3m).
    val target =
        to.world
            ?.players
            ?.asSequence()
            ?.filter { it.uniqueId != event.player.uniqueId && event.player.canSee(it) }
            ?.map { it to it.location.distanceSquared(to) }
            ?.filter { it.second <= 9.0 }
            ?.minByOrNull { it.second }
            ?.first

    val action =
        when (event.cause) {
          PlayerTeleportEvent.TeleportCause.COMMAND ->
              if (target != null) "tp_player" else "command_tp"
          PlayerTeleportEvent.TeleportCause.PLUGIN ->
              if (target != null) "plugin_tp_player" else "plugin_tp"
          else -> event.cause.name.lowercase()
        }
    writer.offer(
        TelemetryRecord.EventRecord(
            tsMs = System.currentTimeMillis(),
            serverId = config.serverId,
            worldName = to.world?.name,
            x = to.blockX,
            y = to.blockY,
            z = to.blockZ,
            actorUuid = event.player.uniqueId,
            actorMcid = event.player.name,
            targetUuid = target?.uniqueId,
            targetMcid = target?.name,
            domain = "tp",
            action = action.take(32),
            entityKey = to.world?.name?.take(64),
            numVal = if (dist >= 0.0) dist else null,
            payloadJson = null,
        )
    )
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  fun onSnowballHit(event: ProjectileHitEvent) {
    val snowball = event.entity as? Snowball ?: return
    val shooter = snowball.shooter as? Player ?: return
    val hit = event.hitEntity as? Player ?: return
    if (shooter.uniqueId == hit.uniqueId) return
    val loc = hit.location
    writer.offer(
        TelemetryRecord.EventRecord(
            tsMs = System.currentTimeMillis(),
            serverId = config.serverId,
            worldName = loc.world?.name,
            x = loc.blockX,
            y = loc.blockY,
            z = loc.blockZ,
            actorUuid = shooter.uniqueId,
            actorMcid = shooter.name,
            targetUuid = hit.uniqueId,
            targetMcid = hit.name,
            domain = "social",
            action = "snowball_hit",
            entityKey = "snowball",
            numVal = 1.0,
            payloadJson = null,
        )
    )
  }

  @EventHandler(priority = EventPriority.MONITOR)
  fun onDeath(event: PlayerDeathEvent) {
    val victim = event.entity
    val killer = victim.killer
    val loc = victim.location
    val cause = victim.lastDamageCause?.cause?.name?.lowercase() ?: "unknown"
    val domain = if (killer != null && killer.uniqueId != victim.uniqueId) "pvp" else "survival"
    val action = if (domain == "pvp") "kill" else "death"
    writer.offer(
        TelemetryRecord.EventRecord(
            tsMs = System.currentTimeMillis(),
            serverId = config.serverId,
            worldName = loc.world?.name,
            x = loc.blockX,
            y = loc.blockY,
            z = loc.blockZ,
            actorUuid = if (domain == "pvp") killer!!.uniqueId else victim.uniqueId,
            actorMcid = if (domain == "pvp") killer!!.name else victim.name,
            targetUuid = if (domain == "pvp") victim.uniqueId else null,
            targetMcid = if (domain == "pvp") victim.name else null,
            domain = domain,
            action = action,
            entityKey = cause.take(64),
            numVal = 1.0,
            payloadJson = gson.toJson(mapOf("world" to loc.world?.name)),
        )
    )
  }

  @EventHandler(priority = EventPriority.MONITOR)
  fun onAdvancement(event: PlayerAdvancementDoneEvent) {
    val key = event.advancement.key.toString()
    if (key.contains("recipes/")) return
    val loc = event.player.location
    writer.offer(
        TelemetryRecord.EventRecord(
            tsMs = System.currentTimeMillis(),
            serverId = config.serverId,
            worldName = loc.world?.name,
            x = loc.blockX,
            y = loc.blockY,
            z = loc.blockZ,
            actorUuid = event.player.uniqueId,
            actorMcid = event.player.name,
            targetUuid = null,
            targetMcid = null,
            domain = "survival",
            action = "advancement",
            entityKey = key.take(64),
            numVal = 1.0,
            payloadJson = null,
        )
    )
  }
}
