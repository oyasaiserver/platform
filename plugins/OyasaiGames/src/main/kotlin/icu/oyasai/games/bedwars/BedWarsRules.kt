package icu.oyasai.games.bedwars

import java.util.Locale
import kotlin.math.round

// Keep reading final-kill configuration, but do not pay it to match observed legacy behaviour.
internal fun bedWarsRewardAmount(type: String, configured: Long): Long =
    if (type == "final-kill") 0L else configured

internal data class BwPlayerGear(
    var armorTier: String? = null,
    var hasShears: Boolean = false,
    var pickaxeTier: Int = 0,
    var axeTier: Int = 0,
) {
  fun onDeath() {
    if (pickaxeTier > 1) pickaxeTier--
    if (axeTier > 1) axeTier--
  }
}

internal data class BwFighter(
    val id: String,
    val team: String,
    var active: Boolean = true,
    var respawning: Boolean = false,
    var kills: Int = 0,
    var deaths: Int = 0,
    var finalKills: Int = 0,
)

internal class BwRules {
  val fighters = linkedMapOf<String, BwFighter>()
  val beds = linkedMapOf<String, Boolean>()

  fun add(id: String, team: String) {
    require(id !in fighters) { "Player already participating" }
    fighters[id] = BwFighter(id, team)
    beds.putIfAbsent(team, true)
  }

  fun bed(team: String): Boolean = beds[team] == true

  fun destroyBed(team: String, attackerTeam: String): Boolean {
    if (team == attackerTeam || !bed(team)) return false
    beds[team] = false
    return true
  }

  // Null means that this death was already processed or the victim was eliminated.
  fun die(id: String, killer: String? = null): Boolean? {
    val victim = fighters[id] ?: return null
    if (!victim.active || victim.respawning) return null
    val final = !bed(victim.team)
    victim.deaths++
    victim.active = !final
    victim.respawning = !final
    fighters[killer]
        ?.takeIf { it.team != victim.team }
        ?.let {
          it.kills++
          if (final) it.finalKills++
        }
    return final
  }

  fun respawn(id: String): Boolean {
    val player = fighters[id] ?: return false
    if (!player.active || !player.respawning) return false
    player.respawning = false
    return true
  }

  fun rejoin(id: String, team: String, respawning: Boolean = false): Boolean {
    val player = fighters[id] ?: return false
    if (player.active || player.team != team || !bed(team)) return false
    player.active = true
    player.respawning = respawning
    return true
  }

  fun eliminate(id: String) {
    fighters[id]?.let {
      it.active = false
      it.respawning = false
    }
  }

  fun aliveTeams(): Set<String> =
      fighters.values.filter { it.active }.mapTo(linkedSetOf()) { it.team }

  fun winner(): String? = aliveTeams().singleOrNull()

  fun canFinish(): Boolean = aliveTeams().size <= 1
}

internal fun chooseTeam(capacities: Map<String, Int>, members: Map<*, String>): String? =
    chooseTeamForGroup(capacities, members, 1)

internal fun chooseTeamForGroup(
    capacities: Map<String, Int>,
    members: Map<*, String>,
    groupSize: Int,
): String? {
  require(capacities.values.all { it > 0 } && groupSize >= 1)
  val counts = members.values.groupingBy { it }.eachCount()
  return capacities.keys
      .filter { capacities.getValue(it) - (counts[it] ?: 0) >= groupSize }
      .minByOrNull { counts[it] ?: 0 }
}

internal fun assignLobbyTeams(
    capacities: Map<String, Int>,
    selections: Map<java.util.UUID, String?>,
    partyGroups: List<List<java.util.UUID>>,
): Map<java.util.UUID, String> {
  require(capacities.values.all { it > 0 })
  val assigned = linkedMapOf<java.util.UUID, String>()
  val counts = capacities.keys.associateWith { 0 }.toMutableMap()

  // 1. Honor explicit player selections (respecting capacity).
  selections.forEach { (id, wanted) ->
    if (wanted != null && wanted in capacities) {
      val current = counts.getValue(wanted)
      if (current < capacities.getValue(wanted)) {
        assigned[id] = wanted
        counts[wanted] = current + 1
      }
    }
  }

  // 2. Keep unselected party members together when a team has room.
  partyGroups
      .filter { it.size > 1 }
      .forEach { group ->
        val pending = group.filter { it in selections && it !in assigned }
        if (pending.size > 1) {
          val team = chooseTeamForGroup(capacities, assigned, pending.size)
          if (team != null) {
            pending.forEach { id ->
              assigned[id] = team
              counts[team] = counts.getValue(team) + 1
            }
          }
        }
      }

  // 3. Balance all remaining players into teams.
  selections.keys.forEach { id ->
    if (id !in assigned) {
      val team = chooseTeam(capacities, assigned) ?: return@forEach
      assigned[id] = team
      counts[team] = counts.getValue(team) + 1
    }
  }
  return assigned
}

internal fun canStartAssigning(
    capacities: Map<String, Int>,
    selections: Map<java.util.UUID, String?>,
    partyGroups: List<List<java.util.UUID>>,
    minPlayers: Int,
): Map<java.util.UUID, String>? {
  if (selections.size < minPlayers) return null
  val assigned = assignLobbyTeams(capacities, selections, partyGroups)
  if (assigned.size != selections.size) return null
  if (assigned.values.distinct().size < 2) return null
  return assigned
}

internal fun shouldReturnToLobby(
    playerWorld: String,
    playerY: Double,
    playerInArena: Boolean,
    lobbyWorld: String,
    lobbyY: Double,
    worldMinHeight: Int,
): Boolean {
  if (playerWorld != lobbyWorld) return true
  if (!playerY.isFinite() || playerY < worldMinHeight) return true
  return !playerInArena && playerY < lobbyY - 40.0
}

internal fun trapPrice(queueSize: Int, resource: String = "diamond"): BedWarsPrice? {
  require(queueSize >= 0)
  val cost = listOf(1, 2, 4).getOrNull(queueSize) ?: return null
  return BedWarsPrice(resource, cost)
}

internal fun resolveBwName(input: String, names: Collection<String>): String? =
    names.filter { it.lowercase(Locale.ROOT) == input.lowercase(Locale.ROOT) }.singleOrNull()

internal val defaultGeneratorSchedule: Map<String, Int> =
    linkedMapOf(
        "Diamond-II" to 360,
        "Emerald-II" to 720,
        "Diamond-III" to 1080,
        "Emerald-III" to 1440,
    )

internal fun effectiveGeneratorSchedule(configured: Map<String, Int>): Map<String, Int> =
    configured.ifEmpty {
      defaultGeneratorSchedule
    }

internal fun generatorIntervalTicks(baseSeconds: Double, level: Double = 1.0): Long {
  require(baseSeconds.isFinite() && baseSeconds > 0 && level.isFinite() && level > 0)
  val ticks = round(baseSeconds * 20.0 / level)
  require(ticks.isFinite() && ticks < Long.MAX_VALUE.toDouble())
  return ticks.toLong().coerceAtLeast(1L)
}

internal fun timedGeneratorLevel(type: String, elapsed: Int, schedule: Map<String, Int>): Int {
  require(elapsed >= 0)
  val prefix = "${type.lowercase(Locale.ROOT)}-"
  return schedule.entries
      .filter { it.key.lowercase(Locale.ROOT).startsWith(prefix) && it.value <= elapsed }
      .maxOfOrNull {
        when (it.key.substring(prefix.length).uppercase(Locale.ROOT)) {
          "II" -> 2
          "III" -> 3
          "IV" -> 4
          else -> 1
        }
      } ?: 1
}

internal fun nextGeneratorEvent(elapsed: Int, schedule: Map<String, Int>): Pair<String, Int>? {
  require(elapsed >= 0)
  return schedule.entries
      .filter { it.value > elapsed }
      .minByOrNull { it.value }
      ?.let { it.key to (it.value - elapsed) }
}

internal fun generatorSpeedMultiplier(
    type: String,
    tier: Int,
    forgeLevel: Int = 0,
    startLevel: Double = 1.0,
): Double {
  val base =
      when (type.lowercase(Locale.ROOT)) {
        "diamond" ->
            when {
              tier >= 4 -> 3.75
              tier == 3 -> 2.5
              tier == 2 -> 1.5
              else -> 1.0
            }
        "emerald" ->
            when {
              tier >= 4 -> 3.0
              tier == 3 -> 2.0
              tier == 2 -> 1.5
              else -> 1.0
            }
        "iron",
        "gold" ->
            when {
              forgeLevel >= 4 -> 3.0
              forgeLevel == 3 -> 2.0
              forgeLevel == 2 -> 2.0
              forgeLevel == 1 -> 1.5
              else -> 1.0
            }
        else -> 1.0
      }
  return base * startLevel.coerceAtLeast(0.1)
}

internal fun defaultGeneratorCap(type: String): Int =
    when (type.lowercase(Locale.ROOT)) {
      "iron" -> 48
      "gold" -> 16
      "diamond" -> 4
      "emerald" -> 2
      else -> -1
    }

internal fun generatorAmount(level: Double, roll: Double): Int {
  require(level.isFinite() && level in 0.0..64.0 && roll.isFinite() && roll >= 0 && roll < 1)
  val whole = level.toInt()
  return whole + if (roll < level - whole) 1 else 0
}

internal fun gameStartMaterials(enabled: Boolean, configured: List<String>): List<String> =
    if (!enabled) emptyList()
    else
        configured.ifEmpty {
          listOf(
              "WOODEN_SWORD",
              "LEATHER_HELMET",
              "LEATHER_CHESTPLATE",
              "LEATHER_LEGGINGS",
              "LEATHER_BOOTS",
          )
        }
