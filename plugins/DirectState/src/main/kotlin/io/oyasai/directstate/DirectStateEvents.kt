package io.oyasai.directstate

import io.oyasai.directstate.api.event.DirectStateAction
import io.oyasai.directstate.api.event.DirectStateActionEvent
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.entity.Player

/** Fires a post-commit [DirectStateActionEvent] synchronously on the server plugin manager. */
internal fun fireDirectStateAction(
    player: Player,
    action: DirectStateAction,
    location: Location,
    blocksAffected: Int,
    primaryMaterial: Material? = null,
    detail: Map<String, Any> = emptyMap(),
) {
  if (blocksAffected <= 0) return
  player.server.pluginManager.callEvent(
      DirectStateActionEvent(
          player = player,
          action = action,
          location = location,
          blocksAffected = blocksAffected,
          primaryMaterial = primaryMaterial,
          detail = detail,
      ),
  )
}
