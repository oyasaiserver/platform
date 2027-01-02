package io.oyasai.telemetry.model

import java.time.LocalDate
import java.util.UUID

sealed interface TelemetryRecord {
  data class PlayerJoin(
      val sessionKey: UUID,
      val serverId: String,
      val uuid: UUID,
      val mcid: String,
      val isBedrock: Boolean,
      val clientBrand: String?,
      val clientLocale: String?,
      val protocolVer: Int?,
      val skinHash: String?,
      val ipHash: String?,
      val joinedMs: Long,
      val onSessionIdAssigned: (Long) -> Unit,
  ) : TelemetryRecord

  data class SessionEnd(
      val sessionKey: UUID,
      val sessionId: Long?,
      val uuid: UUID,
      val leftMs: Long,
      val disconnectReason: String?,
      val avgPingMs: Int?,
      val maxPingMs: Int?,
  ) : TelemetryRecord

  data class PresenceSample(
      val tsMin: Long,
      val serverId: String,
      val uuid: UUID,
      val worldName: String,
      val x: Int,
      val y: Int,
      val z: Int,
      val yawBin: Int,
      val activityBits: Int,
      val moveMeters: Int,
      val heldMaterial: String?,
      val lookTargetUuid: UUID?,
  ) : TelemetryRecord

  data class EventRecord(
      val tsMs: Long,
      val serverId: String,
      val worldName: String?,
      val x: Int?,
      val y: Int?,
      val z: Int?,
      val actorUuid: UUID?, // null means system (actor_pid = 0)
      val actorMcid: String?,
      val targetUuid: UUID?,
      val targetMcid: String?,
      val domain: String,
      val action: String,
      val entityKey: String?,
      val numVal: Double?,
      val payloadJson: String?,
      val isDebug: Boolean = false,
  ) : TelemetryRecord

  data class PublicChatRecord(
      val tsMs: Long,
      val serverId: String,
      val worldName: String?,
      val x: Int?,
      val z: Int?,
      val channel: String,
      val source: String, // "mc" / "discord"
      val playerUuid: UUID?,
      val playerMcid: String?,
      val discordId: String?,
      val origLang: String?,
      val rawText: String?,
      val finalText: String,
      val loginElapsedMs: Int?,
      val onlineCount: Int?,
      val nearbyUuids: List<UUID>,
  ) : TelemetryRecord

  data class BlockRegionDelta(
      val dayJst: LocalDate,
      val serverId: String,
      val uuid: UUID,
      val worldName: String,
      val regionX: Int,
      val regionZ: Int,
      val materialKey: String,
      val placedCnt: Int,
      val brokenCnt: Int,
  ) : TelemetryRecord

  data class MilestoneRecord(
      val dayJst: LocalDate,
      val category: String,
      val title: String,
      val summary: String?,
      val actorUuid: UUID?,
  ) : TelemetryRecord
}
