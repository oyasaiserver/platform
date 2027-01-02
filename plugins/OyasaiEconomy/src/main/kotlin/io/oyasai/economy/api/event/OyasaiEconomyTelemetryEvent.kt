package io.oyasai.economy.api.event

import java.util.Collections
import java.util.UUID
import org.bukkit.Location
import org.bukkit.event.Event
import org.bukkit.event.HandlerList

/**
 * Zero-dependency post-commit telemetry event emitted by OyasaiEconomy. Fired only after ledger
 * persistence succeeds. Consumed reflectively by OyasaiTelemetry.
 */
class OyasaiEconomyTelemetryEvent(
    val domain: String,
    val action: String,
    val actorUuid: UUID?,
    val actorName: String?,
    val targetUuid: UUID? = null,
    val targetName: String? = null,
    location: Location? = null,
    val entityKey: String? = null,
    val numVal: Double? = null,
    payload: Map<String, Any?> = emptyMap(),
    val isDebug: Boolean = false,
    val activityBit: Int = 0,
) : Event() {
  private val locSnapshot: Location? = location?.clone()
  val location: Location?
    get() = locSnapshot?.clone()

  val payload: Map<String, Any?> = Collections.unmodifiableMap(LinkedHashMap(payload))

  override fun getHandlers(): HandlerList = handlerList

  companion object {
    @JvmStatic val handlerList = HandlerList()
  }
}
