package io.oyasai.telemetry.collector

import com.google.gson.Gson
import io.oyasai.telemetry.config.TelemetryConfig
import io.oyasai.telemetry.db.TelemetryWriter
import io.oyasai.telemetry.model.ActivityBits
import io.oyasai.telemetry.model.TelemetryRecord
import java.util.UUID
import java.util.logging.Logger
import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin

/**
 * Subscribes to all optional custom plugin events using zero-dependency reflection. Handles both
 * rich existing APIs (OyasaiChat, DirectState, Zombies, SocialLikes3) and the uniform per-plugin
 * *TelemetryEvent convention.
 */
class CustomPluginBridge(
    private val plugin: Plugin,
    private val config: TelemetryConfig,
    private val writer: TelemetryWriter,
    private val sessions: SessionTracker,
    private val presence: PresenceCollector,
    private val logger: Logger,
) {
  private val gson = Gson()
  private val subscriber = ReflectiveEventSubscriber(plugin, logger)

  private val uniformEventClasses =
      listOf(
          "icu.oyasai.utilities.api.event.OyasaiUtilitiesTelemetryEvent",
          "icu.oyasai.games.api.event.OyasaiGamesTelemetryEvent",
          "io.oyasai.economy.api.event.OyasaiEconomyTelemetryEvent",
          "com.github.srain3.sociallikes.api.event.SocialLikesTelemetryEvent",
          "com.github.sahyuya.socialvotes.api.event.SocialVotesTelemetryEvent",
          "io.oyasai.vehicles.api.event.OyasaiVehiclesTelemetryEvent",
          "me.marzipan.OyasaiPets.api.event.OyasaiPetsTelemetryEvent",
          "com.github.sahyuya.oyasaiMusic.api.event.OyasaiMusicTelemetryEvent",
          "icu.oyasai.frames.api.event.OyasaiFramesTelemetryEvent",
          "com.baakun.dynamicprofile.api.event.DynamicProfileTelemetryEvent",
          "io.oyasai.oyasaiAdminTools.api.event.OyasaiAdminToolsTelemetryEvent",
          "me.ankokunsan.entityPose.api.event.EntityPoseTelemetryEvent",
      )

  fun registerAll() {
    registerOyasaiChat()
    registerDirectState()
    registerZombies()
    for (className in uniformEventClasses) {
      registerUniformEvent(className)
    }
  }

  private fun registerOyasaiChat() {
    subscriber.subscribe("io.oyasai.chat.api.event.OyasaiPublicChatEvent") { event ->
      val channelId =
          ReflectiveEventSubscriber.getString(event, "getChannelId")?.lowercase()
              ?: return@subscribe
      // Strict whitelist isolation: staff, pm, temporary or unknown channels never enter
      // t_public_chat.
      if (channelId !in config.publicChatChannels) return@subscribe
      val source = ReflectiveEventSubscriber.getString(event, "getSource") ?: "mc"
      val sender = ReflectiveEventSubscriber.get(event, "getSender") as? Player
      val senderUuid =
          ReflectiveEventSubscriber.get(event, "getSenderUuid") as? UUID ?: sender?.uniqueId
      val senderName = ReflectiveEventSubscriber.getString(event, "getSenderName") ?: sender?.name
      val discordId = ReflectiveEventSubscriber.getString(event, "getDiscordId")
      val origLang = ReflectiveEventSubscriber.getString(event, "getOrigLang")
      val rawText = ReflectiveEventSubscriber.getString(event, "getRawText")
      val finalText = ReflectiveEventSubscriber.getString(event, "getFinalText") ?: return@subscribe

      val now = System.currentTimeMillis()
      val loc = sender?.location
      val loginElapsed = senderUuid?.let { sessions.consumeLoginElapsedMs(it, now) }
      if (senderUuid != null) {
        presence.markBit(senderUuid, ActivityBits.CHAT)
      }
      val nearbyUuids =
          if (sender != null && loc != null) {
            val radiusSq = config.nearbyChatRadius * config.nearbyChatRadius
            sender.world.players
                .asSequence()
                .filter { it.uniqueId != sender.uniqueId && sender.canSee(it) }
                .filter { it.location.distanceSquared(loc) <= radiusSq }
                .map { it.uniqueId }
                .toList()
          } else {
            emptyList()
          }
      writer.offer(
          TelemetryRecord.PublicChatRecord(
              tsMs = now,
              serverId = config.serverId,
              worldName = loc?.world?.name,
              x = loc?.blockX,
              z = loc?.blockZ,
              channel = channelId,
              source = source,
              playerUuid = senderUuid,
              playerMcid = senderName,
              discordId = discordId,
              origLang = origLang,
              rawText = rawText,
              finalText = finalText,
              loginElapsedMs = loginElapsed,
              onlineCount = plugin.server.onlinePlayers.size,
              nearbyUuids = nearbyUuids,
          )
      )
    }
  }

  private fun registerDirectState() {
    subscriber.subscribe("io.oyasai.directstate.api.event.DirectStateActionEvent") { event ->
      val player = ReflectiveEventSubscriber.get(event, "getPlayer") as? Player ?: return@subscribe
      val actionObj = ReflectiveEventSubscriber.get(event, "getAction")
      val actionId =
          ReflectiveEventSubscriber.getString(actionObj, "getId")
              ?: actionObj?.toString()?.lowercase()
              ?: "unknown"
      val loc = ReflectiveEventSubscriber.get(event, "getLocation") as? Location ?: player.location
      val blocksAffected = ReflectiveEventSubscriber.getInt(event, "getBlocksAffected") ?: 1
      val primaryMat =
          ReflectiveEventSubscriber.get(event, "getPrimaryMaterial")?.toString()?.lowercase()
      @Suppress("UNCHECKED_CAST")
      val detail = ReflectiveEventSubscriber.get(event, "getDetail") as? Map<String, Any?>

      presence.markBit(player.uniqueId, ActivityBits.TOOL)
      val payload = LinkedHashMap<String, Any?>()
      if (primaryMat != null) payload["material"] = primaryMat
      if (!detail.isNullOrEmpty()) payload.putAll(detail)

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
              targetUuid = null,
              targetMcid = null,
              domain = "build_tool",
              action = "ds_${actionId}".take(32),
              entityKey = actionId.take(64),
              numVal = blocksAffected.toDouble(),
              payloadJson = if (payload.isEmpty()) null else gson.toJson(payload),
          )
      )
    }
  }

  private fun registerZombies() {
    subscriber.subscribe("me.takucan.zombies.api.ZombiesRunStartEvent") { event ->
      @Suppress("UNCHECKED_CAST")
      val memberIds =
          ReflectiveEventSubscriber.get(event, "getMemberIds") as? List<UUID> ?: return@subscribe
      for (uuid in memberIds) {
        presence.setMinigameActive(uuid, true)
      }
    }

    subscriber.subscribe("me.takucan.zombies.api.ZombiesReviveEvent") { event ->
      val reviver =
          ReflectiveEventSubscriber.get(event, "getReviver") as? Player ?: return@subscribe
      val revived =
          ReflectiveEventSubscriber.get(event, "getRevived") as? Player ?: return@subscribe
      val runId = ReflectiveEventSubscriber.getString(event, "getRunId")
      val arenaId = ReflectiveEventSubscriber.getString(event, "getArenaId")
      val round = ReflectiveEventSubscriber.getInt(event, "getRound") ?: 0
      val debugUsed = ReflectiveEventSubscriber.getBoolean(event, "getDebugUsed") ?: false
      val loc = ReflectiveEventSubscriber.get(event, "getLocation") as? Location ?: revived.location

      writer.offer(
          TelemetryRecord.EventRecord(
              tsMs = System.currentTimeMillis(),
              serverId = config.serverId,
              worldName = loc.world?.name,
              x = loc.blockX,
              y = loc.blockY,
              z = loc.blockZ,
              actorUuid = reviver.uniqueId,
              actorMcid = reviver.name,
              targetUuid = revived.uniqueId,
              targetMcid = revived.name,
              domain = "game",
              action = "zombies_revive",
              entityKey = runId?.take(64),
              numVal = round.toDouble(),
              payloadJson = gson.toJson(mapOf("arenaId" to arenaId, "round" to round)),
              isDebug = debugUsed,
          )
      )
    }

    subscriber.subscribe("me.takucan.zombies.api.ZombiesRunEndEvent") { event ->
      val runId = ReflectiveEventSubscriber.getString(event, "getRunId") ?: return@subscribe
      val arenaId = ReflectiveEventSubscriber.getString(event, "getArenaId")
      val mapId = ReflectiveEventSubscriber.getString(event, "getMapId")
      val difficultyId = ReflectiveEventSubscriber.getString(event, "getDifficultyId")
      val victory = ReflectiveEventSubscriber.getBoolean(event, "getVictory") ?: false
      val finalRound = ReflectiveEventSubscriber.getInt(event, "getFinalRound") ?: 0
      val durationMs = ReflectiveEventSubscriber.getLong(event, "getDurationMs") ?: 0L
      val trackStats = ReflectiveEventSubscriber.getBoolean(event, "getTrackStats") ?: true
      val debugUsed = ReflectiveEventSubscriber.getBoolean(event, "getDebugUsed") ?: false
      val abandoned = ReflectiveEventSubscriber.getBoolean(event, "getAbandoned") ?: false
      val isDebug = debugUsed || !trackStats

      @Suppress("UNCHECKED_CAST")
      val members =
          ReflectiveEventSubscriber.get(event, "getMembers") as? List<Any> ?: return@subscribe
      val now = System.currentTimeMillis()
      for (m in members) {
        val uuid = ReflectiveEventSubscriber.get(m, "getPlayerId") as? UUID ?: continue
        presence.setMinigameActive(uuid, false)
        val kills = ReflectiveEventSubscriber.getInt(m, "getKills") ?: 0
        val downs = ReflectiveEventSubscriber.getInt(m, "getDowns") ?: 0
        val revives = ReflectiveEventSubscriber.getInt(m, "getRevives") ?: 0
        val headshots = ReflectiveEventSubscriber.getInt(m, "getHeadshots") ?: 0
        val survived = ReflectiveEventSubscriber.getBoolean(m, "getSurvived") ?: false
        val quit = ReflectiveEventSubscriber.getBoolean(m, "getQuit") ?: false
        val payload =
            mapOf(
                "arenaId" to arenaId,
                "mapId" to mapId,
                "difficultyId" to difficultyId,
                "victory" to victory,
                "abandoned" to abandoned,
                "finalRound" to finalRound,
                "durationMs" to durationMs,
                "kills" to kills,
                "downs" to downs,
                "revives" to revives,
                "headshots" to headshots,
                "survived" to survived,
                "quit" to quit,
            )
        writer.offer(
            TelemetryRecord.EventRecord(
                tsMs = now,
                serverId = config.serverId,
                worldName = null,
                x = null,
                y = null,
                z = null,
                actorUuid = uuid,
                actorMcid = null,
                targetUuid = null,
                targetMcid = null,
                domain = "game",
                action = "zombies_run_end",
                entityKey = runId.take(64),
                numVal = kills.toDouble(),
                payloadJson = gson.toJson(payload),
                isDebug = isDebug,
            )
        )
      }
    }
  }

  private fun registerUniformEvent(className: String) {
    subscriber.subscribe(className) { event ->
      val domain = ReflectiveEventSubscriber.getString(event, "getDomain") ?: return@subscribe
      val action = ReflectiveEventSubscriber.getString(event, "getAction") ?: return@subscribe
      val actorUuid = ReflectiveEventSubscriber.get(event, "getActorUuid") as? UUID
      val actorName = ReflectiveEventSubscriber.getString(event, "getActorName")
      val targetUuid = ReflectiveEventSubscriber.get(event, "getTargetUuid") as? UUID
      val targetName = ReflectiveEventSubscriber.getString(event, "getTargetName")
      val loc = ReflectiveEventSubscriber.get(event, "getLocation") as? Location
      val entityKey = ReflectiveEventSubscriber.getString(event, "getEntityKey")
      val numVal = ReflectiveEventSubscriber.getDouble(event, "getNumVal")
      val isDebug = ReflectiveEventSubscriber.getBoolean(event, "isDebug") ?: false
      val activityBit = ReflectiveEventSubscriber.getInt(event, "getActivityBit") ?: 0
      @Suppress("UNCHECKED_CAST")
      val payload = ReflectiveEventSubscriber.get(event, "getPayload") as? Map<String, Any?>

      if (actorUuid != null && activityBit != 0) {
        presence.markBit(actorUuid, activityBit)
      }
      writer.offer(
          TelemetryRecord.EventRecord(
              tsMs = System.currentTimeMillis(),
              serverId = config.serverId,
              worldName = loc?.world?.name,
              x = loc?.blockX,
              y = loc?.blockY,
              z = loc?.blockZ,
              actorUuid = actorUuid,
              actorMcid = actorName,
              targetUuid = targetUuid,
              targetMcid = targetName,
              domain = domain.take(24),
              action = action.take(32),
              entityKey = entityKey?.take(64),
              numVal = numVal,
              payloadJson = if (payload.isNullOrEmpty()) null else gson.toJson(payload),
              isDebug = isDebug,
          )
      )
    }
  }
}
