package io.oyasai.chat.api.event

import java.util.UUID
import org.bukkit.entity.Player
import org.bukkit.event.Event
import org.bukkit.event.HandlerList

/**
 * Fired synchronously on the origin backend when a non-temporary public channel message is
 * committed (either from a local player or an external bridge such as Discord).
 *
 * Listeners must filter by their own channel whitelist (e.g., excluding staff channels).
 */
class OyasaiPublicChatEvent(
    val channelId: String,
    val source: String, // "mc" or "discord"
    val sender: Player?,
    val senderUuid: UUID?,
    val senderName: String,
    val discordId: String?,
    val origLang: String?,
    val rawText: String?,
    val finalText: String,
) : Event() {
  override fun getHandlers(): HandlerList = handlerList

  companion object {
    @JvmStatic val handlerList = HandlerList()
  }
}
