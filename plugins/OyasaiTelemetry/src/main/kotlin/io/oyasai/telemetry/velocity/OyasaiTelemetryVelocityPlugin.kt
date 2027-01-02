package io.oyasai.telemetry.velocity

import com.google.gson.Gson
import com.google.inject.Inject
import com.velocitypowered.api.event.Subscribe
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent
import com.velocitypowered.api.proxy.ProxyServer
import io.oyasai.telemetry.config.TelemetryConfig
import io.oyasai.telemetry.db.DictionaryCache
import io.oyasai.telemetry.db.TelemetryDatabase
import io.oyasai.telemetry.db.TelemetryWriter
import io.oyasai.telemetry.model.TelemetryRecord
import java.util.UUID
import java.util.logging.Logger

/**
 * Minimal Velocity entrypoint capturing proxy-only lifecycle events (e.g. OyasaiBan ban/unban) into
 * the same MariaDB oyasai_telemetry database without loading any Bukkit classes.
 */
class OyasaiTelemetryVelocityPlugin
@Inject
constructor(
    private val proxy: ProxyServer,
    private val slf4jLogger: org.slf4j.Logger,
) {
  private val julLogger: Logger = Logger.getLogger("OyasaiTelemetry-Velocity")
  private val gson = Gson()
  private lateinit var config: TelemetryConfig
  private lateinit var database: TelemetryDatabase
  private lateinit var writer: TelemetryWriter

  @Subscribe
  fun onInit(event: ProxyInitializeEvent) {
    config = TelemetryConfig.fromEnv()
    database = TelemetryDatabase(config, julLogger)
    writer = TelemetryWriter(config, database, DictionaryCache(), julLogger)
    val connected = database.connect()
    if (connected) {
      writer.start()
    }
    registerBanEventListener()
    slf4jLogger.info("OyasaiTelemetry (Velocity) initialized (dbConnected={}).", connected)
  }

  @Subscribe
  fun onShutdown(event: ProxyShutdownEvent) {
    if (::writer.isInitialized) writer.close()
    if (::database.isInitialized) database.close()
  }

  @Suppress("UNCHECKED_CAST")
  private fun registerBanEventListener() {
    val cls =
        try {
          Class.forName("io.oyasai.oyasaiban.api.event.OyasaiBanTelemetryEvent")
        } catch (_: ClassNotFoundException) {
          return
        }
    proxy.eventManager.register(this, cls as Class<Any>) { ev ->
      try {
        val action = get(ev, "getAction")?.toString() ?: return@register
        val actorUuid = get(ev, "getActorUuid") as? UUID
        val actorName = get(ev, "getActorName")?.toString()
        val targetUuid = get(ev, "getTargetUuid") as? UUID ?: return@register
        val targetName = get(ev, "getTargetName")?.toString()
        val type = get(ev, "getPunishmentType")?.toString()
        val reason = get(ev, "getReason")?.toString()
        val duration = get(ev, "getDurationLabel")?.toString()
        writer.offer(
            TelemetryRecord.EventRecord(
                tsMs = System.currentTimeMillis(),
                serverId = config.serverId,
                worldName = null,
                x = null,
                y = null,
                z = null,
                actorUuid = actorUuid,
                actorMcid = actorName,
                targetUuid = targetUuid,
                targetMcid = targetName,
                domain = "lifecycle",
                action = action.take(32),
                entityKey = type?.take(64),
                numVal = null,
                payloadJson = gson.toJson(mapOf("reason_cat" to reason, "duration" to duration)),
            )
        )
      } catch (ex: Throwable) {
        slf4jLogger.warn("Failed to record OyasaiBan telemetry event: {}", ex.message)
      }
    }
    slf4jLogger.info("OyasaiTelemetry (Velocity) subscribed to OyasaiBanTelemetryEvent.")
  }

  private fun get(target: Any, methodName: String): Any? =
      try {
        target.javaClass.getMethod(methodName).invoke(target)
      } catch (_: Throwable) {
        null
      }
}
