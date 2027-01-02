package icu.oyasai.games.pvp

import icu.oyasai.games.wholeMoney
import java.time.Duration
import java.util.UUID
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import net.kyori.adventure.title.Title
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.scoreboard.Criteria

internal fun PvpModule.increment(id: UUID, field: String) {
  val path = "$id.$field"
  stats.set(path, stats.getInt(path) + 1)
  saveYaml(statsFile, stats)
}

internal fun PvpModule.reward(p: Participant, type: String) {
  val arena = p.arena
  val c = arena.config
  if (!c.has("Economy") && !c.has("EconomyRefund")) return
  if (
      type == "win" &&
          !winRewardEligible(
              arena.rules.fighters.size,
              arena.elapsed,
              c.int("modules.economy.conditions.minPlayers", 2),
              c.int("modules.economy.conditions.minPlayTime"),
          )
  )
      return
  economy?.pay(p.player.uniqueId, c.yaml.wholeMoney("modules.economy.reward.$type"))
}

internal fun PvpModule.finish(arena: ArenaMatch, winners: Set<String>) {
  if (arena.phase != "running") return
  arena.winners = winners
  arena.phase = "ending"
  arena.countdown = arena.config.int("time.endCountDown", 5)
  val winnersText = winners.joinToString { side ->
    if (arena.config.goal.teams) side
    else {
      val id = UUID.fromString(side)
      Bukkit.getPlayer(id)?.name ?: Bukkit.getOfflinePlayer(id).name ?: "player"
    }
  }
  broadcast(arena, "勝者: ${winnersText.ifEmpty { "引き分け" }}")
  announce(arena, "winner", "${arena.config.name}: $winnersText")
  val titleTimes =
      Title.Times.times(
          Duration.ofMillis(150),
          Duration.ofMillis(2500),
          Duration.ofMillis(500),
      )
  for (p in arena.members.values) {
    val side = if (arena.config.goal.teams) p.team else p.player.uniqueId.toString()
    val heading =
        when {
          winners.isEmpty() -> "引き分け"
          side in winners -> "勝利！"
          else -> "試合終了"
        }
    p.player.showTitle(
        Title.title(
            Component.text(heading),
            Component.text("勝者: ${winnersText.ifEmpty { "なし" }}"),
            titleTimes,
        )
    )
    val fighter = arena.rules.fighters[p.player.uniqueId.toString()] ?: continue
    broadcast(arena, "${p.player.name}: ${fighter.kills} kills / ${fighter.deaths} deaths")
    if (side in winners) {
      increment(p.player.uniqueId, "wins")
      reward(p, "win")
    }
  }
  val payouts =
      try {
        val total = arena.bets.values.fold(0L) { sum, entry -> Math.addExact(sum, entry.amount) }
        val winningTotal =
            arena.bets.values
                .filter { it.target in winners }
                .fold(0L) { sum, entry -> Math.addExact(sum, entry.amount) }
        arena.bets.mapValues { (_, entry) ->
          if (winners.isEmpty()) entry.amount
          else if (entry.target in winners && winningTotal > 0)
              betPayout(
                  entry.amount,
                  winningTotal,
                  total,
                  arena.config.betWinFactor,
              )
          else 0L
        }
      } catch (_: ArithmeticException) {
        plugin.logger.warning("PvPの配当がLongの範囲を超えたため、すべての賭けの元金を返却します。")
        arena.bets.mapValues { it.value.amount }
      }
  for ((id, entry) in arena.bets) {
    val payout = payouts.getValue(id)
    economy?.settle(entry.charge, payout)
    Bukkit.getPluginManager()
        .callEvent(
            icu.oyasai.games.api.event.OyasaiGamesTelemetryEvent(
                domain = "casino",
                action = "sumo_bet",
                actorUuid = id,
                actorName = Bukkit.getPlayer(id)?.name,
                entityKey = arena.config.name,
                numVal = (payout - entry.amount).toDouble(),
                payload =
                    mapOf("bet" to entry.amount, "payout" to payout, "target" to entry.target),
                activityBit = 2048,
            )
        )
  }
  val matchId = "${arena.config.name}:${System.currentTimeMillis()}"
  for (p in arena.members.values) {
    val side = if (arena.config.goal.teams) p.team else p.player.uniqueId.toString()
    val fighter = arena.rules.fighters[p.player.uniqueId.toString()]
    Bukkit.getPluginManager()
        .callEvent(
            icu.oyasai.games.api.event.OyasaiGamesTelemetryEvent(
                domain = "game",
                action = "match_end",
                actorUuid = p.player.uniqueId,
                actorName = p.player.name,
                entityKey = matchId,
                numVal = (fighter?.kills ?: 0).toDouble(),
                payload =
                    mapOf(
                        "game" to "pvp",
                        "arena" to arena.config.name,
                        "victory" to (side in winners),
                        "kills" to (fighter?.kills ?: 0),
                        "deaths" to (fighter?.deaths ?: 0),
                        "elapsedSec" to arena.elapsed,
                    ),
                activityBit = 128,
            )
        )
  }
  arena.bets.clear()
}

internal fun PvpModule.betTargets(arena: ArenaMatch): Map<String, String> =
    if (arena.config.goal.teams) arena.rules.sides().associateWith { it }
    else
        arena.rules.fighters.values
            .filter { it.active }
            .mapNotNull { fighter ->
              Bukkit.getPlayer(UUID.fromString(fighter.id))?.name?.let { it to fighter.id }
            }
            .toMap()

internal fun PvpModule.leave(player: Player, returnKind: String = "exit") {
  val p =
      players[player.uniqueId]
          ?: run {
            recover(player)
            return
          }
  val arena = p.arena
  // Remove membership only after recovery succeeds. Failed recovery keeps event
  // protections and blocks further participation until an administrator fixes it.
  val destination =
      if (returnKind == "old") null
      else
          arena.config
              .text("tp.$returnKind", "old")
              .takeUnless { it == "old" }
              ?.let { spawnKey ->
                val point = arena.config.spawns[spawnKey]
                if (point == null) {
                  plugin.logger.warning(
                      "PvP ${arena.config.name}: tp.$returnKind のスポーン '$spawnKey' が見つからないため元の位置へ戻します"
                  )
                  null
                } else point.location()
              }
  if (!store.restore(player, destination)) return
  player.scoreboard = p.board
  if (arena.phase in setOf("waiting", "countdown") || p.player.uniqueId !in arena.played)
      economy?.refund(p.charge)
  players.remove(player.uniqueId)
  arena.members.remove(player.uniqueId)
  val wasFighter = arena.rules.fighters[player.uniqueId.toString()] != null
  arena.rules.fighters[player.uniqueId.toString()]?.active = false
  if (arena.phase == "countdown" && !canStart(arena)) arena.phase = "waiting"
  if (arena.phase == "running" && wasFighter) arena.rules.winners()?.let { finish(arena, it) }
}

internal fun PvpModule.reset(arena: ArenaMatch) {
  arena.members.values.toList().forEach { p ->
    val kind =
        if (
            (if (arena.config.goal.teams) p.team else p.player.uniqueId.toString()) in arena.winners
        )
            "win"
        else "lose"
    leave(p.player, kind)
  }
  // A death screen defers recovery until respawn; keep ending and retry next tick.
  if (arena.members.isNotEmpty()) return
  arena.spawnedEntities.forEach { Bukkit.getEntity(it)?.remove() }
  arena.spawnedEntities.clear()
  arena.terrain.restore()
  if (arena.matchFile.exists()) {
    restoreSchematic(folder, arena.config)
    check(arena.matchFile.delete())
  }
  arena.rules = MatchRules(arena.config.goal, arena.config.limit)
  arena.played.clear()
  arena.winners = emptySet()
  arena.elapsed = 0
  arena.countdown = 0
  arena.initialPlayers = 0
  arena.board = null
  arena.phase = "waiting"
  arena.after = false
}

internal fun PvpModule.abort(arena: ArenaMatch) {
  arena.phase = "ending"
  arena.bets.values.forEach { economy?.refund(it.charge) }
  arena.bets.clear()
  arena.members.values.forEach { economy?.refund(it.charge) }
  reset(arena)
}

internal fun PvpModule.broadcast(arena: ArenaMatch, message: String) =
    arena.members.values.forEach { it.player.sendMessage(message) }

internal fun PvpModule.announce(arena: ArenaMatch, event: String, message: String) {
  if (arena.config.has("Announcements") && arena.config.bool("modules.announcements.$event"))
      Bukkit.broadcast(LegacyComponentSerializer.legacySection().deserialize(message))
}

internal fun PvpModule.scoreboard(arena: ArenaMatch) {
  if (!arena.config.has("NCModule")) return
  val board =
      arena.board
          ?: Bukkit.getScoreboardManager().newScoreboard.also {
            it.registerNewObjective("pvp", Criteria.DUMMY, Component.text("PvP K / D"))
                .displaySlot = org.bukkit.scoreboard.DisplaySlot.SIDEBAR
            arena.board = it
          }
  val objective = board.getObjective("pvp") ?: return
  board.entries.toList().forEach { board.resetScores(it) }
  val usedNames = hashMapOf<String, Int>()
  arena.rules.fighters.values.forEach { f ->
    val rawName =
        Bukkit.getPlayer(UUID.fromString(f.id))?.name
            ?: Bukkit.getOfflinePlayer(UUID.fromString(f.id)).name
            ?: "offline"
    val base = "$rawName ${f.kills}/${f.deaths} L:${f.lives}"
    val count = usedNames.getOrDefault(base, 0)
    usedNames[base] = count + 1
    val entry = if (count == 0) base else "$base ($count)"
    objective.getScore(entry).score = f.kills
  }
  arena.members.values.forEach {
    if (it.player.scoreboard !== board) it.player.scoreboard = board
  }
}
