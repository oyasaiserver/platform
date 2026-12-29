package icu.oyasai.games.bedwars

import icu.oyasai.games.OyasaiGamesPlugin
import java.util.UUID
import org.bukkit.*
import org.bukkit.entity.*
import org.bukkit.event.player.*

internal class BedWarsChat(
    private val plugin: OyasaiGamesPlugin,
    private val members: Map<UUID, BwMember>,
    private val currentFiles: () -> BedWarsFiles,
) {
  private val files
    get() = currentFiles()

  private val chatPlayers = java.util.concurrent.ConcurrentHashMap.newKeySet<UUID>()
  private val chatBridge = BedWarsChatBridge(plugin)

  fun add(id: UUID) {
    chatPlayers.add(id)
  }

  fun remove(id: UUID) {
    chatPlayers.remove(id)
  }

  fun ensureChatSession(match: BwMatch): BedWarsChatBridge.MatchChatSession? {
    if (!chatBridge.isAvailable()) return null
    val existing = match.chatSession
    if (existing != null) return existing
    val teams = match.config.teams.map { it.name to teamColor(match, it.name) }
    val created = chatBridge.createSession(match.id, match.config.mode == "solo", teams)
    match.chatSession = created
    return created
  }

  fun shout(player: Player, message: String) {
    val p = members[player.uniqueId] ?: error("試合に参加してください")
    check(message.isNotBlank()) { "メッセージを入力してください" }
    val session = p.match.chatSession
    if (session != null) {
      val color = if (p.spectator || p.team.isEmpty()) "§7" else teamColor(p.match, p.team)
      session.shout(player, color, message)
    } else {
      val color = if (p.spectator || p.team.isEmpty()) "§7" else teamColor(p.match, p.team)
      broadcast(p.match, "§6[ALL] $color${player.name}§f: $message")
    }
  }

  fun chat(event: io.papermc.paper.event.player.AsyncChatEvent) {
    if (event.player.uniqueId !in chatPlayers) return
    if (chatBridge.isAvailable()) return
    event.isCancelled = true
    val message =
        net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText()
            .serialize(event.message())
    Bukkit.getScheduler()
        .runTask(
            plugin,
            Runnable {
              val p = members[event.player.uniqueId] ?: return@Runnable
              val lobby = p.match.phase in setOf(BwPhase.WAITING, BwPhase.COUNTDOWN)
              val solo = p.match.config.mode == "solo"
              val all =
                  solo ||
                      message.startsWith(
                          files.sba.getString("chat-format.game-chat.all-chat-prefix", "@a")!!
                      )
              val path =
                  if (lobby) "chat-format.lobby-chat.format"
                  else if (p.spectator) "chat-format.game-chat.format-spectator"
                  else if (all) "chat-format.game-chat.all-chat-format"
                  else "chat-format.game-chat.format"
              val chatEnabled =
                  files.sba.getBoolean(
                      if (lobby) "chat-format.lobby-chat.enabled"
                      else "chat-format.game-chat.enabled",
                      true,
                  )
              val template =
                  (if (chatEnabled) files.sba.getString(path, "%color%%player% §8> §f%message%")!!
                      else "%color%%player% §8> §f%message%")
                      .replace('&', '§')
              val text =
                  template
                      .replace("%player%", p.player.name)
                      .replace("%team%", p.team)
                      .replace(
                          "%color%",
                          if (p.spectator || p.team.isEmpty()) "§7" else teamColor(p.match, p.team),
                      )
                      .replace(
                          "%message%",
                          if (!solo && all)
                              message.removePrefix(
                                  files.sba.getString(
                                      "chat-format.game-chat.all-chat-prefix",
                                      "@a",
                                  )!!
                              )
                          else message,
                      )
              p.match.members.values
                  .filter {
                    lobby ||
                        all ||
                        if (p.spectator) it.spectator else !it.spectator && it.team == p.team
                  }
                  .forEach { it.player.sendMessage(text) }
            },
        )
  }

  fun command(event: PlayerCommandPreprocessEvent) {
    val p = members[event.player.uniqueId] ?: return
    val name = event.message.substringBefore(' ').removePrefix("/").substringAfter(':').lowercase()
    if (
        name !in setOf("bw", "bedwars", "bwparty", "party", "shout") &&
            !chatBridge.isChatCommand(name)
    )
        event.isCancelled = true
    else if (name == "shout") {
      event.isCancelled = true
      val message = event.message.substringAfter(' ', "")
      runCatching { shout(event.player, message) }
          .onFailure { event.player.sendMessage(it.message ?: "発言できません") }
    }
  }
}
