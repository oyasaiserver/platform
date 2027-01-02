package io.oyasai.telemetry.collector

import io.oyasai.telemetry.config.TelemetryConfig
import io.oyasai.telemetry.db.TelemetryWriter
import io.oyasai.telemetry.model.ActivityBits
import io.oyasai.telemetry.model.TelemetryRecord
import io.oyasai.telemetry.util.GeoMath
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt
import kotlin.math.sqrt
import org.bukkit.GameMode
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.plugin.Plugin

class PresenceCollector(
    private val plugin: Plugin,
    private val config: TelemetryConfig,
    private val writer: TelemetryWriter,
) : Listener {
  private class MinuteAccumulator(
      var worldName: String,
      var lastX: Double,
      var lastY: Double,
      var lastZ: Double,
      var lastYaw: Float,
      var moveMeters: Double = 0.0,
      var activityBits: Int = 0,
      val lookCounts: MutableMap<UUID, Int> = HashMap(),
  )

  private val accumulators = ConcurrentHashMap<UUID, MinuteAccumulator>()
  private val activeMinigamePlayers = ConcurrentHashMap.newKeySet<UUID>()

  fun markBit(uuid: UUID, bit: Int) {
    accumulators[uuid]?.let { it.activityBits = it.activityBits or bit }
  }

  fun setMinigameActive(uuid: UUID, active: Boolean) {
    if (active) {
      activeMinigamePlayers.add(uuid)
      markBit(uuid, ActivityBits.MINIGAME)
    } else {
      activeMinigamePlayers.remove(uuid)
    }
  }

  fun markMovement(
      player: Player,
      fromX: Double,
      fromY: Double,
      fromZ: Double,
      toX: Double,
      toY: Double,
      toZ: Double,
      toYaw: Float,
      toPitch: Float,
      fromYaw: Float,
      fromPitch: Float,
  ) {
    val uuid = player.uniqueId
    val worldName = player.world.name
    val acc =
        accumulators.computeIfAbsent(uuid) {
          MinuteAccumulator(worldName, toX, toY, toZ, toYaw)
        }
    if (acc.worldName != worldName) {
      acc.worldName = worldName
      acc.lastX = toX
      acc.lastY = toY
      acc.lastZ = toZ
    } else {
      val dx = toX - fromX
      val dy = toY - fromY
      val dz = toZ - fromZ
      val dist = sqrt(dx * dx + dy * dy + dz * dz)
      if (dist in 0.01..50.0) {
        acc.moveMeters += dist
        if (acc.moveMeters >= 1.0) {
          acc.activityBits = acc.activityBits or ActivityBits.MOVE
        }
      }
      acc.lastX = toX
      acc.lastY = toY
      acc.lastZ = toZ
    }
    if (GeoMath.angleDiffDeg(fromYaw, toYaw) >= 5f || kotlin.math.abs(fromPitch - toPitch) >= 5f) {
      acc.activityBits = acc.activityBits or ActivityBits.LOOK
    }
    acc.lastYaw = toYaw
    if (player.isFlying || player.isGliding) {
      acc.activityBits = acc.activityBits or ActivityBits.FLY
    }
    if (player.isInsideVehicle) {
      acc.activityBits = acc.activityBits or ActivityBits.VEHICLE
    }
    if (activeMinigamePlayers.contains(uuid)) {
      acc.activityBits = acc.activityBits or ActivityBits.MINIGAME
    }
  }

  fun start() {
    val lookTicks = config.lookSampleIntervalSeconds * 20L
    plugin.server.scheduler.runTaskTimer(
        plugin,
        Runnable { sampleLookTargets() },
        lookTicks,
        lookTicks,
    )
    // Flush every 60 seconds aligned roughly to minute intervals.
    plugin.server.scheduler.runTaskTimer(plugin, Runnable { flushMinute() }, 1200L, 1200L)
  }

  fun flushAllNow() {
    flushMinute()
  }

  @EventHandler(priority = EventPriority.MONITOR)
  fun onQuit(event: PlayerQuitEvent) {
    val player = event.player
    val uuid = player.uniqueId
    flushPlayer(player, System.currentTimeMillis() / 60_000L, reseed = false)
    activeMinigamePlayers.remove(uuid)
    accumulators.remove(uuid)
  }

  private fun sampleLookTargets() {
    val online = plugin.server.onlinePlayers.toList()
    if (online.size < 2) return
    val maxDistSq = config.lookMaxDistance * config.lookMaxDistance
    val maxAngle = config.lookMaxAngleDeg

    // Group by world to keep complexity O(N^2 / worlds).
    val byWorld = online.groupBy { it.world.uid }
    for (observer in online) {
      if (observer.gameMode == GameMode.SPECTATOR && observer.isDead) continue
      val peers = byWorld[observer.world.uid] ?: continue
      if (peers.size < 2) continue
      val eye = observer.eyeLocation
      val dir = eye.direction
      var bestTarget: Player? = null
      var bestAngle = maxAngle + 1e-6

      for (candidate in peers) {
        if (candidate.uniqueId == observer.uniqueId) continue
        if (!observer.canSee(candidate)) continue
        val targetPos = candidate.eyeLocation
        val dx = targetPos.x - eye.x
        val dy = targetPos.y - eye.y
        val dz = targetPos.z - eye.z
        val distSq = dx * dx + dy * dy + dz * dz
        if (distSq > maxDistSq || distSq < 0.01) continue
        val angle = GeoMath.vectorAngleDeg(dir.x, dir.y, dir.z, dx, dy, dz)
        if (angle < bestAngle) {
          if (observer.hasLineOfSight(candidate)) {
            bestAngle = angle
            bestTarget = candidate
          }
        }
      }

      if (bestTarget != null) {
        val acc =
            accumulators.computeIfAbsent(observer.uniqueId) {
              val loc = observer.location
              MinuteAccumulator(observer.world.name, loc.x, loc.y, loc.z, loc.yaw)
            }
        acc.lookCounts.merge(bestTarget.uniqueId, 1, Int::plus)
      }
    }
  }

  private fun flushMinute() {
    val tsMin = System.currentTimeMillis() / 60_000L
    for (player in plugin.server.onlinePlayers) {
      flushPlayer(player, tsMin, reseed = true)
    }
  }

  private fun flushPlayer(player: Player, tsMin: Long, reseed: Boolean) {
    val uuid = player.uniqueId
    val loc = player.location
    val acc = accumulators.remove(uuid)
    val bits =
        (acc?.activityBits ?: 0)
            .let { if (player.isFlying || player.isGliding) it or ActivityBits.FLY else it }
            .let { if (player.isInsideVehicle) it or ActivityBits.VEHICLE else it }
            .let { if (activeMinigamePlayers.contains(uuid)) it or ActivityBits.MINIGAME else it }
    val moveMeters = (acc?.moveMeters ?: 0.0).roundToInt().coerceIn(0, 65_535)
    val heldMat = player.inventory.itemInMainHand.type.takeUnless { it.isAir }?.name?.lowercase()
    val lookTargetUuid = acc?.lookCounts?.let { GeoMath.pickMode(it) }

    writer.offer(
        TelemetryRecord.PresenceSample(
            tsMin = tsMin,
            serverId = config.serverId,
            uuid = uuid,
            worldName = loc.world?.name ?: "unknown",
            x = loc.blockX,
            y = loc.blockY,
            z = loc.blockZ,
            yawBin = GeoMath.yawBin(loc.yaw),
            activityBits = bits,
            moveMeters = moveMeters,
            heldMaterial = heldMat,
            lookTargetUuid = lookTargetUuid,
        )
    )

    if (reseed) {
      accumulators[uuid] =
          MinuteAccumulator(
              worldName = loc.world?.name ?: "unknown",
              lastX = loc.x,
              lastY = loc.y,
              lastZ = loc.z,
              lastYaw = loc.yaw,
          )
    }
  }
}
