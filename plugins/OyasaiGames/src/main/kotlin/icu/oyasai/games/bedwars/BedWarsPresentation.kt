package icu.oyasai.games.bedwars

import java.time.Duration
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import net.kyori.adventure.title.Title
import org.bukkit.entity.*

internal fun sendTitle(player: Player, title: String, subtitle: String, stayMs: Long = 1500L) {
  val legacy = LegacyComponentSerializer.legacySection()
  player.showTitle(
      Title.title(
          legacy.deserialize(title),
          legacy.deserialize(subtitle),
          Title.Times.times(
              Duration.ofMillis(100),
              Duration.ofMillis(stayMs),
              Duration.ofMillis(250),
          ),
      )
  )
}

internal fun broadcast(match: BwMatch, message: String) {
  match.members.values.forEach { it.player.sendMessage(message) }
}

internal fun teamColor(match: BwMatch, name: String): String =
    when (team(match, name).color) {
      "RED" -> "§c"
      "LIGHT_BLUE" -> "§9"
      "BLUE" -> "§1"
      "YELLOW" -> "§e"
      "LIME" -> "§a"
      "GREEN" -> "§2"
      "CYAN" -> "§b"
      "WHITE" -> "§f"
      "PINK" -> "§d"
      "LIGHT_GRAY" -> "§7"
      "GRAY" -> "§8"
      "ORANGE" -> "§6"
      "MAGENTA" -> "§d"
      "BROWN" -> "§6"
      "PURPLE" -> "§5"
      "BLACK" -> "§0"
      else -> "§f"
    }

internal class BedWarsPresentation(
    private val currentFiles: () -> BedWarsFiles,
    private val currentDisplay: () -> BedWarsDisplay,
    private val configuredSchedule: () -> Map<String, Int>,
) {
  private val files
    get() = currentFiles()

  private val display
    get() = currentDisplay()

  private fun formatTime(seconds: Int): String {
    val s = seconds.coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
  }

  fun show(match: BwMatch) {
    val active = match.phase == BwPhase.RUNNING
    if (
        !files.sba.getBoolean(
            if (active) "game-scoreboard.enabled" else "lobby-scoreboard.enabled",
            true,
        )
    )
        return
    display.tabHealth = files.sba.getBoolean("show-health-in-tablist", true)
    display.nameHealth = files.sba.getBoolean("show-health-under-player-name", true)
    val baseLines = mutableListOf<String>()
    when (match.phase) {
      BwPhase.RUNNING -> {
        val nextEvent = nextGeneratorEvent(match.elapsed.toInt(), configuredSchedule())
        if (nextEvent != null) {
          val label = nextEvent.first.replace("Diamond-", "§bダイヤ ").replace("Emerald-", "§2エメ ")
          baseLines.add("$label: §a${formatTime(nextEvent.second)}")
        } else {
          baseLines.add("§7経過時間: §f${formatTime(match.elapsed.toInt())}")
        }
        baseLines.add("§8 ")
      }
      BwPhase.ENDING -> {
        baseLines.add("§fマップ: §a${match.config.name}")
        baseLines.add("§6§l試合終了！")
        baseLines.add("§f復帰まで: §a${kotlin.math.ceil(match.ending.coerceAtLeast(0.0)).toInt()}秒")
      }
      BwPhase.FAILED -> {
        baseLines.add("§fマップ: §a${match.config.name}")
        baseLines.add("§c試合を中断しました")
      }
      BwPhase.WAITING,
      BwPhase.COUNTDOWN -> {
        baseLines.add("§fマップ: §a${match.config.name}")
        baseLines.add(
            "§f人数: §a${match.members.values.count { !it.spectator }}/${match.config.maxPlayers}"
        )
        baseLines.add(
            when {
              match.phase == BwPhase.COUNTDOWN ->
                  "§f開始まで: §a${kotlin.math.ceil(match.countdown).toInt()}秒"
              match.waitingForTeams -> "§c2チーム以上が必要"
              else -> "§e待機中..."
            }
        )
      }
    }
    val visuals =
        match.config.teams.map { t ->
          val code = teamColor(match, t.name)
          val initial = t.name.firstOrNull()?.uppercaseChar() ?: 'T'
          TeamVisual(t.name, teamNamedColor(match, t.name), "$code[$initial] ")
        }
    val memberTeams =
        match.members.values
            .filter { !it.spectator && it.team.isNotEmpty() }
            .associate { it.player.name to it.team }
    match.members.values.forEach { viewer ->
      val lines = baseLines.toMutableList()
      if (active) {
        match.config.teams.take(8).forEach { t ->
          val color = teamColor(match, t.name)
          val initial = t.name.firstOrNull()?.uppercaseChar() ?: 'T'
          val alive = match.rules.fighters.values.count { it.team == t.name && it.active }
          val status =
              when {
                match.rules.bed(t.name) -> "§a✓"
                alive > 0 -> "§a$alive"
                else -> "§c✗"
              }
          val self = if (!viewer.spectator && viewer.team == t.name) " §7(自分)" else ""
          lines.add("$color$initial §f${t.name}: $status$self")
        }
        val fighter = match.rules.fighters[viewer.player.uniqueId.toString()]
        if (fighter != null) {
          lines.add("§7  ")
          lines.add("§fキル: §a${fighter.kills} §7/ §f最終: §b${fighter.finalKills}")
        }
      }
      display.show(viewer.player, "§e§lBED WARS", lines)
      display.syncTeams(viewer.player, visuals, memberTeams)
    }
  }

  private fun teamNamedColor(match: BwMatch, name: String): NamedTextColor =
      when (team(match, name).color) {
        "RED" -> NamedTextColor.RED
        "LIGHT_BLUE" -> NamedTextColor.BLUE
        "BLUE" -> NamedTextColor.DARK_BLUE
        "YELLOW" -> NamedTextColor.YELLOW
        "LIME" -> NamedTextColor.GREEN
        "GREEN" -> NamedTextColor.DARK_GREEN
        "CYAN" -> NamedTextColor.AQUA
        "WHITE" -> NamedTextColor.WHITE
        "PINK" -> NamedTextColor.LIGHT_PURPLE
        "LIGHT_GRAY" -> NamedTextColor.GRAY
        "GRAY" -> NamedTextColor.DARK_GRAY
        "ORANGE" -> NamedTextColor.GOLD
        "MAGENTA" -> NamedTextColor.LIGHT_PURPLE
        "BROWN" -> NamedTextColor.GOLD
        "PURPLE" -> NamedTextColor.DARK_PURPLE
        "BLACK" -> NamedTextColor.BLACK
        else -> NamedTextColor.WHITE
      }
}
