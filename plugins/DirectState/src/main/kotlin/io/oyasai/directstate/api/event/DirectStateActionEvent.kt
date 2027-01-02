package io.oyasai.directstate.api.event

import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.event.Event
import org.bukkit.event.HandlerList

/**
 * Fired synchronously on the main thread after a DirectState action is committed.
 *
 * Cancelled or no-op operations do not fire this event. Exposed locations and detail maps are
 * defensive copies or immutable collections.
 */
class DirectStateActionEvent
@JvmOverloads
constructor(
    val player: Player,
    val action: DirectStateAction,
    location: Location,
    val blocksAffected: Int,
    val primaryMaterial: Material? = null,
    detail: Map<String, Any> = emptyMap(),
) : Event() {
  private val locationSnapshot: Location = location.clone()

  /** Defensive copy of the action's target or origin location. */
  val location: Location
    get() = locationSnapshot.clone()

  /** Unmodifiable map containing optional action-specific metadata. */
  val detail: Map<String, Any> = java.util.Map.copyOf(detail)

  init {
    require(blocksAffected >= 0) { "blocksAffected must be non-negative: $blocksAffected" }
  }

  override fun getHandlers(): HandlerList = handlerList

  companion object {
    @JvmStatic val handlerList = HandlerList()
  }
}
