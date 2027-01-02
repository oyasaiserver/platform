package io.oyasai.oyasaiban.api.event

import java.util.UUID

/**
 * Zero-dependency Velocity telemetry event emitted by OyasaiBan after ban/unban commits. Consumed
 * reflectively by OyasaiTelemetryVelocityPlugin if installed.
 */
data class OyasaiBanTelemetryEvent(
    val action: String, // "ban" / "unban"
    val actorUuid: UUID?,
    val actorName: String,
    val targetUuid: UUID,
    val targetName: String,
    val punishmentType: String?,
    val reason: String?,
    val durationLabel: String?,
)
