package icu.oyasai.games.bar.service

import icu.oyasai.games.bar.model.DrunkLevel
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.scoreboard.Scoreboard
import org.bukkit.scoreboard.Team

/** 酔いの段階に応じた体の発光（色はスコアボードのチームで決まる） */
class GlowService {

  companion object {
    private const val TEAM_PREFIX = "obar_"
  }

  private val scoreboard: Scoreboard = Bukkit.getScoreboardManager().mainScoreboard

  init {
    DrunkLevel.entries
        .mapNotNull { it.glowColor }
        .forEach { color ->
          val name = teamName(color)
          val team = scoreboard.getTeam(name) ?: scoreboard.registerNewTeam(name)
          team.color(color)
        }
  }

  fun update(player: Player, level: DrunkLevel) {
    clear(player)
    val color = level.glowColor ?: return
    val team = scoreboard.getTeam(teamName(color)) ?: return
    team.addEntry(player.name)
    player.isGlowing = true
  }

  /** このモジュールが付けた発光だけを消す（ほかのゲームが付けた発光は残す） */
  fun clear(player: Player) {
    val removed = ownTeams().count { it.removeEntry(player.name) }
    if (removed > 0) player.isGlowing = false
  }

  fun unregisterTeams() {
    ownTeams().forEach { it.unregister() }
  }

  private fun ownTeams(): List<Team> = scoreboard.teams.filter { it.name.startsWith(TEAM_PREFIX) }

  private fun teamName(color: NamedTextColor): String =
      TEAM_PREFIX + NamedTextColor.NAMES.key(color)
}
