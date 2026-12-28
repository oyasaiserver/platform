package icu.oyasai.games.pvp

import java.io.File
import java.util.UUID
import org.bukkit.entity.Player
import org.bukkit.scoreboard.Scoreboard

internal class Participant(
    val player: Player,
    val arena: ArenaMatch,
    val team: String,
    var spectator: Boolean,
    val board: Scoreboard,
) {
  var ready = false
  var kit: String? = null
  var nextKit: String? = null
  var protectedUntil = 0L
  var pendingDeath = false
  var switches = 0
  var charge: String? = null
  var lastAttacker: Player? = null
  var lastHit = 0L
  val fighting: Boolean
    get() =
        !spectator && arena.phase == "running" && player.uniqueId.toString() in arena.rules.fighters

  val inLounge: Boolean
    get() =
        !spectator &&
            (arena.phase in setOf("waiting", "countdown") ||
                arena.phase == "running" && player.uniqueId.toString() !in arena.rules.fighters)
}

internal data class Bet(val target: String, val amount: Long, val charge: String)

internal class ArenaMatch(val config: ArenaConfig, folder: File) {
  var rules =
      MatchRules(
          config.goal,
          config.limit,
          if (config.goal.teams) config.bool("goal.teamdm.suicideScore")
          else config.bool("uses.suicidepunish"),
      )
  val members = linkedMapOf<UUID, Participant>()
  val played = hashSetOf<UUID>()
  val terrain = PvpTerrain(folder, config)
  var phase = "waiting"
  var countdown = 0
  var elapsed = 0
  var initialPlayers = 0
  var after = false
  val bets = linkedMapOf<UUID, Bet>()
  var winners = emptySet<String>()
  val matchFile = File(folder, "matches/${config.name}.yml")
  val spawnedEntities = hashSetOf<UUID>()
  var board: Scoreboard? = null
}
