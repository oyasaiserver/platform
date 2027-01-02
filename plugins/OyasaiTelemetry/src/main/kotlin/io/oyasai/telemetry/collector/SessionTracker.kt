package io.oyasai.telemetry.collector

import io.oyasai.telemetry.config.TelemetryConfig
import io.oyasai.telemetry.db.TelemetryWriter
import io.oyasai.telemetry.model.TelemetryRecord
import io.oyasai.telemetry.util.Hashing
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.plugin.Plugin

class SessionTracker(
    private val plugin: Plugin,
    private val config: TelemetryConfig,
    private val writer: TelemetryWriter,
) : Listener {
  private class ActiveSession(
      val sessionKey: UUID,
      val joinedMs: Long,
      var sessionId: Long? = null,
      var pingSum: Long = 0L,
      var pingCount: Int = 0,
      var maxPingMs: Int = 0,
      val firstChatRecorded: AtomicBoolean = AtomicBoolean(false),
  )

  private val sessions = ConcurrentHashMap<UUID, ActiveSession>()
  private val bedrockDetector: ((UUID) -> Boolean)? = resolveBedrockDetector()
  private val lastSkinSync = AtomicLong(0L)

  fun startPingSampler() {
    val ticks = config.pingIntervalSeconds * 20L
    plugin.server.scheduler.runTaskTimer(
        plugin,
        Runnable {
          for (player in plugin.server.onlinePlayers) {
            val active = sessions[player.uniqueId] ?: continue
            val ping = player.ping.coerceAtLeast(0)
            active.pingSum += ping.toLong()
            active.pingCount += 1
            if (ping > active.maxPingMs) active.maxPingMs = ping
          }
        },
        ticks,
        ticks,
    )
  }

  /** Returns login_elapsed_ms only once per session (for the player's first public chat). */
  fun consumeLoginElapsedMs(uuid: UUID, nowMs: Long): Int? {
    val active = sessions[uuid] ?: return null
    if (!active.firstChatRecorded.compareAndSet(false, true)) return null
    return (nowMs - active.joinedMs).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
  }

  fun onEnableSeedOnline() {
    for (player in plugin.server.onlinePlayers) {
      recordJoin(player)
    }
  }

  fun onDisableFlushAll() {
    val now = System.currentTimeMillis()
    for ((uuid, active) in sessions) {
      enqueueEnd(uuid, active, now, "server_stop")
    }
    sessions.clear()
  }

  @EventHandler(priority = EventPriority.MONITOR)
  fun onJoin(event: PlayerJoinEvent) {
    recordJoin(event.player)
  }

  @EventHandler(priority = EventPriority.MONITOR)
  fun onQuit(event: PlayerQuitEvent) {
    val player = event.player
    val uuid = player.uniqueId
    val active = sessions.remove(uuid) ?: return
    val finalPing = player.ping.coerceAtLeast(0)
    if (active.pingCount == 0 || finalPing > 0) {
      active.pingSum += finalPing.toLong()
      active.pingCount += 1
      if (finalPing > active.maxPingMs) active.maxPingMs = finalPing
    }
    enqueueEnd(uuid, active, System.currentTimeMillis(), event.reason.name.lowercase())
  }

  private fun recordJoin(player: Player) {
    val uuid = player.uniqueId
    val now = System.currentTimeMillis()
    val sessionKey = UUID.randomUUID()
    val active = ActiveSession(sessionKey = sessionKey, joinedMs = now)
    sessions[uuid] = active

    val initialPing = player.ping.coerceAtLeast(0)
    if (initialPing > 0) {
      active.pingSum += initialPing.toLong()
      active.pingCount = 1
      active.maxPingMs = initialPing
    }

    val isBedrock = isBedrockPlayer(uuid)
    val brand =
        try {
          player.clientBrandName
        } catch (_: Throwable) {
          null
        }
    val locale =
        try {
          player.locale().toLanguageTag().replace('-', '_').lowercase()
        } catch (_: Throwable) {
          null
        }
    val protocolVer =
        try {
          player.protocolVersion
        } catch (_: Throwable) {
          null
        }
    val skinHash =
        try {
          Hashing.hashSkinUrl(player.playerProfile.textures.skin?.toString())
        } catch (_: Throwable) {
          null
        }
    val rawIp = player.address?.address?.hostAddress
    val ipHash = Hashing.hashIp(rawIp, config.ipHashSalt)

    writer.offer(
        TelemetryRecord.PlayerJoin(
            sessionKey = sessionKey,
            serverId = config.serverId,
            uuid = uuid,
            mcid = player.name,
            isBedrock = isBedrock,
            clientBrand = brand,
            clientLocale = locale,
            protocolVer = protocolVer,
            skinHash = skinHash,
            ipHash = ipHash,
            joinedMs = now,
            onSessionIdAssigned = { id -> active.sessionId = id },
        )
    )
  }

  private fun enqueueEnd(uuid: UUID, active: ActiveSession, leftMs: Long, reason: String?) {
    val avgPing = if (active.pingCount > 0) (active.pingSum / active.pingCount).toInt() else null
    val maxPing = if (active.pingCount > 0) active.maxPingMs else null
    writer.offer(
        TelemetryRecord.SessionEnd(
            sessionKey = active.sessionKey,
            sessionId = active.sessionId,
            uuid = uuid,
            leftMs = leftMs,
            disconnectReason = reason,
            avgPingMs = avgPing,
            maxPingMs = maxPing,
        )
    )
  }

  private fun isBedrockPlayer(uuid: UUID): Boolean {
    bedrockDetector?.let { detector ->
      try {
        if (detector(uuid)) return true
      } catch (_: Throwable) {}
    }
    return uuid.mostSignificantBits == 0L
  }

  private fun resolveBedrockDetector(): ((UUID) -> Boolean)? {
    if (plugin.server.pluginManager.getPlugin("floodgate") == null) return null
    return try {
      val cls = Class.forName("org.geysermc.floodgate.api.FloodgateApi")
      val getInstance = cls.getMethod("getInstance")
      val isFloodgate = cls.getMethod("isFloodgatePlayer", UUID::class.java)
      val api = getInstance.invoke(null) ?: return null
      val fn: (UUID) -> Boolean = { uuid -> isFloodgate.invoke(api, uuid) == true }
      fn
    } catch (_: Throwable) {
      null
    }
  }
}
