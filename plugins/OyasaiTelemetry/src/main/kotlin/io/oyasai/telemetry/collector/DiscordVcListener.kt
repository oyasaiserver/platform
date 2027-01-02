package io.oyasai.telemetry.collector

import com.google.gson.Gson
import github.scarsz.discordsrv.DiscordSRV
import github.scarsz.discordsrv.dependencies.jda.api.events.guild.voice.GuildVoiceUpdateEvent
import github.scarsz.discordsrv.dependencies.jda.api.hooks.ListenerAdapter
import io.oyasai.telemetry.config.TelemetryConfig
import io.oyasai.telemetry.db.TelemetryWriter
import io.oyasai.telemetry.model.TelemetryRecord
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.logging.Logger
import org.bukkit.plugin.Plugin

/**
 * Records ONLY join/leave metadata for explicitly whitelisted public Discord voice channels. Never
 * touches audio, DMs, or unlisted/staff voice channels. Only load this class when DiscordSRV is
 * verified present on the server.
 */
class DiscordVcListener(
    private val config: TelemetryConfig,
    private val writer: TelemetryWriter,
    private val logger: Logger,
) : ListenerAdapter(), AutoCloseable {
  private val gson = Gson()
  private val joinTimesMs = ConcurrentHashMap<String, Long>()
  private var attached = false

  fun attach() {
    try {
      val jda = DiscordSRV.getPlugin()?.jda ?: return
      jda.addEventListener(this)
      attached = true
      logger.info(
          "OyasaiTelemetry attached Discord public VC listener (${config.publicVcChannelIds.size} whitelisted channels)."
      )
    } catch (ex: Throwable) {
      logger.warning("OyasaiTelemetry could not attach DiscordSRV VC listener: ${ex.message}")
    }
  }

  override fun onGuildVoiceUpdate(event: GuildVoiceUpdateEvent) {
    val discordId = event.member.id
    val linkedUuid: UUID? =
        try {
          DiscordSRV.getPlugin()?.accountLinkManager?.getUuid(discordId)
        } catch (_: Throwable) {
          null
        }
    val now = System.currentTimeMillis()
    val left = event.channelLeft
    val joined = event.channelJoined

    if (left != null && left.id in config.publicVcChannelIds) {
      val key = "$discordId|${left.id}"
      val start = joinTimesMs.remove(key)
      val staySec = if (start != null) ((now - start) / 1000.0).coerceAtLeast(0.0) else null
      emit("leave", left.id, left.name, discordId, linkedUuid, staySec, now)
    }
    if (joined != null && joined.id in config.publicVcChannelIds) {
      val key = "$discordId|${joined.id}"
      joinTimesMs[key] = now
      emit("join", joined.id, joined.name, discordId, linkedUuid, null, now)
    }
  }

  private fun emit(
      action: String,
      channelId: String,
      channelName: String,
      discordId: String,
      linkedUuid: UUID?,
      staySeconds: Double?,
      tsMs: Long,
  ) {
    writer.offer(
        TelemetryRecord.EventRecord(
            tsMs = tsMs,
            serverId = config.serverId,
            worldName = null,
            x = null,
            y = null,
            z = null,
            actorUuid = linkedUuid,
            actorMcid = null,
            targetUuid = null,
            targetMcid = null,
            domain = "vc",
            action = action,
            entityKey = channelId.take(64),
            numVal = staySeconds,
            payloadJson =
                gson.toJson(mapOf("discordId" to discordId, "channelName" to channelName)),
        )
    )
  }

  override fun close() {
    if (!attached) return
    attached = false
    try {
      DiscordSRV.getPlugin()?.jda?.removeEventListener(this)
    } catch (_: Throwable) {}
  }

  companion object {
    fun attachIfAvailable(
        plugin: Plugin,
        config: TelemetryConfig,
        writer: TelemetryWriter,
        logger: Logger,
    ): AutoCloseable? {
      if (config.publicVcChannelIds.isEmpty()) return null
      if (plugin.server.pluginManager.getPlugin("DiscordSRV") == null) return null
      return DiscordVcListener(config, writer, logger).also { it.attach() }
    }
  }
}
