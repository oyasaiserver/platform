package icu.oyasai.games.bedwars

import io.oyasai.chat.api.OyasaiChatApi
import io.oyasai.chat.api.TemporaryChannelHandle
import io.oyasai.chat.api.TemporaryChannelSpec
import java.util.Locale
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin

/**
 * Optional integration with OyasaiChat temporary channels. All OyasaiChatApi references stay
 * isolated here so BedWars continues running cleanly if OyasaiChat is not installed.
 */
internal class BedWarsChatBridge(private val plugin: Plugin) {
  private val fallbackCommands =
      setOf(
          "ch",
          "join",
          "leave",
          "chwho",
          "chlist",
          "msg",
          "tell",
          "message",
          "pm",
          "r",
          "japanize",
          "lang",
      )

  private fun api(): OyasaiChatApi? {
    val chatPlugin = Bukkit.getPluginManager().getPlugin("OyasaiChat") ?: return null
    if (!chatPlugin.isEnabled) return null
    return Bukkit.getServicesManager().load(OyasaiChatApi::class.java)
  }

  fun isAvailable(): Boolean = api() != null

  fun isChatCommand(label: String): Boolean {
    val normalized = label.lowercase(Locale.ROOT)
    return api()?.isChatCommand(normalized) == true || normalized in fallbackCommands
  }

  fun createSession(
      matchId: String,
      solo: Boolean,
      teams: List<Pair<String, String>>,
  ): MatchChatSession? {
    val api = api() ?: return null
    val shortId = matchId.replace("-", "").lowercase(Locale.ROOT).take(12)
    val lobby =
        runCatching {
              api.createTemporaryChannel(
                  plugin,
                  TemporaryChannelSpec(
                      id = "bw_${shortId}_lobby",
                      displayName = "BW-Lobby",
                      prefix = "&e[BW]",
                      aliases = setOf("bw"),
                      restrictedToMembers = true,
                  ),
              )
            }
            .getOrNull() ?: return null
    val spectator =
        runCatching {
              api.createTemporaryChannel(
                  plugin,
                  TemporaryChannelSpec(
                      id = "bw_${shortId}_spec",
                      displayName = "BW-Spec",
                      prefix = "&7[観戦]",
                      aliases = setOf("bw", "spec"),
                      restrictedToMembers = true,
                  ),
              )
            }
            .getOrNull()
    val shared =
        if (solo) {
          runCatching {
                api.createTemporaryChannel(
                    plugin,
                    TemporaryChannelSpec(
                        id = "bw_${shortId}_all",
                        displayName = "BW",
                        prefix = "&e[BW]",
                        aliases = setOf("bw"),
                        restrictedToMembers = true,
                    ),
                )
              }
              .getOrNull()
        } else null
    val teamHandles = linkedMapOf<String, TemporaryChannelHandle>()
    if (!solo) {
      val usedSlugs = hashSetOf<String>()
      teams.forEachIndexed { index, (name, colorCode) ->
        val rawSlug =
            name.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9_-]"), "_").trim('_').take(24)
        val slug = if (rawSlug.isNotBlank() && usedSlugs.add(rawSlug)) rawSlug else "t$index"
        val legacyPrefix = colorCode.replace('§', '&')
        runCatching {
              api.createTemporaryChannel(
                  plugin,
                  TemporaryChannelSpec(
                      id = "bw_${shortId}_$slug",
                      displayName = "BW-$name",
                      prefix = "$legacyPrefix[$name]",
                      aliases = setOf("bw", "team"),
                      restrictedToMembers = true,
                  ),
              )
            }
            .getOrNull()
            ?.let { teamHandles[name] = it }
      }
    }
    return MatchChatSession(api, lobby, spectator, shared, teamHandles)
  }

  class MatchChatSession(
      private val api: OyasaiChatApi,
      private val lobby: TemporaryChannelHandle,
      private val spectator: TemporaryChannelHandle?,
      private val shared: TemporaryChannelHandle?,
      private val teams: Map<String, TemporaryChannelHandle>,
  ) {
    private fun allHandles(): List<TemporaryChannelHandle> = buildList {
      add(lobby)
      spectator?.let(::add)
      shared?.let(::add)
      addAll(teams.values)
    }

    fun joinLobby(player: Player) {
      lobby.addMember(player, switchActive = true)
      removeFromOthers(player, lobby)
    }

    fun moveToTeam(player: Player, teamName: String) {
      val target = shared ?: teams[teamName] ?: lobby
      target.addMember(player, switchActive = true)
      removeFromOthers(player, target)
    }

    fun moveToSpectator(player: Player) {
      val target = spectator ?: return
      target.addMember(player, switchActive = true)
      removeFromOthers(player, target)
    }

    fun removePlayer(player: Player) {
      allHandles().forEach { it.removeMember(player, restorePreviousChannel = true) }
    }

    private fun removeFromOthers(player: Player, keep: TemporaryChannelHandle) {
      allHandles()
          .filter { it !== keep }
          .forEach {
            it.removeMember(player, restorePreviousChannel = false)
          }
    }

    fun shout(sender: Player, teamColorCode: String, message: String): Boolean {
      val prefix = "&6[ALL] ${teamColorCode.replace('§', '&')}"
      return api.broadcastToTemporaryChannels(sender, prefix, "BW-ALL", allHandles(), message)
    }

    fun close() {
      allHandles().forEach { runCatching { it.close() } }
    }
  }
}
