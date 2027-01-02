package icu.oyasai.games.tntrun

import icu.oyasai.games.pvp.saveYaml
import icu.oyasai.games.wholeMoney
import java.io.File
import java.util.UUID
import org.bukkit.Bukkit
import org.bukkit.Color
import org.bukkit.FireworkEffect
import org.bukkit.GameMode
import org.bukkit.Particle
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.Entity
import org.bukkit.event.block.*
import org.bukkit.event.entity.*
import org.bukkit.event.inventory.*
import org.bukkit.event.player.*

internal fun TntrunModule.tick(a: RunMatch) {
  if (a.rules.phase == Phase.REGENERATING) {
    if (tick >= a.regenUntil) {
      a.terrain.restore()
      a.rules = RunRules(a.config.minimum, a.config.countdown, a.config.limit)
      a.id = UUID.randomUUID()
      a.places.clear()
      a.votes.clear()
    }
    if (tick % 20 == 0L) updateSigns()
    return
  }
  if (a.rules.phase == Phase.RUNNING) {
    // Collect all losses before deciding a winner. Same-tick final falls are a draw.
    val fallen =
        a.rules.active
            .mapNotNull { a.members[it] }
            .filter {
              !it.player.isOnline ||
                  it.player.isDead ||
                  it.player.world.name != a.config.world ||
                  !a.config.bounds.contains(it.player.location.toVector().cell()) ||
                  lostAt(it.player.location.y, a.config.loseY)
            }
    a.rules.remove(fallen.map { it.player.uniqueId })
    fallen.forEach { eliminate(it) }
    if (a.rules.active.size <= 1) {
      finish(a, a.rules.active.singleOrNull()?.let { a.members[it] })
      return
    }
    if (a.rules.timedOut) {
      finish(a, null)
      return
    }
    for (id in a.rules.active) {
      val player = a.members[id]!!.player
      val l = player.location
      a.terrain.step(l.x, l.y, l.z, tick)
      player.allowFlight =
          a.config.yaml.getBoolean("allowDoublejumps", true) &&
              data.jumps(id) > 0 &&
              (player as Entity).isOnGround
    }
    a.terrain.destroy(tick) { block ->
      sound(block.location, "blockbreak")
      if (global.getBoolean("special.FancyBlockBreak", true) && !block.type.isAir)
          block.world.spawnParticle(
              Particle.BLOCK,
              block.location.add(0.5, 0.5, 0.5),
              5,
              0.2,
              0.2,
              0.2,
              block.blockData,
          )
    }
  } else if (a.rules.active.isNotEmpty()) {
    a.members.values
        .filter { !it.spectator }
        .forEach {
          val p = it.player
          if (
              p.world.name != a.config.world ||
                  !a.config.bounds.contains(p.location.toVector().cell()) ||
                  lostAt(p.location.y, a.config.loseY)
          )
              teleport(p, a.config.location())
        }
  }
  if (tick % 20 == 0L) {
    val force = a.votes.size >= votesRequired(a.config.minimum, a.config.votePercent)
    if (
        a.rules.phase == Phase.COUNTDOWN &&
            global.getBoolean("anticamping.enabled", true) &&
            a.rules.remaining == maxOf(5, global.getInt("anticamping.teleporttime", 5))
    )
        a.members.values.forEach { teleport(it.player, a.config.location()) }
    if (a.rules.second(force)) start(a)
    display(a)
    updateSigns()
  }
}

internal fun TntrunModule.start(a: RunMatch) {
  a.terrain.begin()
  if (
      a.config.yaml.getBoolean("stats.enabled", true) &&
          a.rules.started >= a.config.yaml.getInt("stats.minPlayers")
  )
      data.played(a.id, a.rules.active.toSet())
  a.members.values.forEach { p ->
    p.player.inventory.clear()
    p.player.level = 0
    p.player.exp = 0f
    title(p.player, "start")
    sound(p.player.location, "arenastart")
  }
}

internal fun TntrunModule.eliminate(p: RunMember) {
  if (p.spectator) return
  p.spectator = true
  val a = p.match
  a.places.getOrPut(a.rules.active.size + 1) { mutableListOf() }.add(p.player.name)
  p.player.closeInventory()
  p.player.inventory.clear()
  p.player.gameMode = GameMode.SPECTATOR
  teleport(p.player, a.config.location(true))
  p.player.sendMessage("脱落しました。/tntrun leave で退出できます。")
}

internal fun TntrunModule.finish(a: RunMatch, winner: RunMember?) {
  if (a.rules.phase != Phase.RUNNING) return
  a.rules.end() // Stop removals and settlement entry immediately.
  a.regenUntil = tick + a.config.regeneration
  if (winner != null) {
    val c = a.config.yaml
    val eligible = a.rules.started >= c.getInt("reward.minPlayers")
    val result =
        YamlConfiguration().also {
          it.set("match", a.id.toString())
          it.set("winner", winner.player.uniqueId.toString())
          it.set("money", if (eligible) c.wholeMoney("reward.money") else 0L)
          it.set("xp", if (eligible) c.getInt("reward.xp") else 0)
          it.set(
              "stats",
              c.getBoolean("stats.enabled", true) &&
                  a.rules.started >= c.getInt("stats.minPlayers"),
          )
        }
    val file = File(folder, "results/${a.id}.yml")
    saveYaml(file, result)
    deliverResult(file, folder, data, bank)
    title(winner.player, "win")
    for (member in a.members.values) {
      Bukkit.getPluginManager()
          .callEvent(
              icu.oyasai.games.api.event.OyasaiGamesTelemetryEvent(
                  domain = "game",
                  action = "match_end",
                  actorUuid = member.player.uniqueId,
                  actorName = member.player.name,
                  entityKey = a.id.toString(),
                  numVal = if (member.player.uniqueId == winner.player.uniqueId) 1.0 else 0.0,
                  payload =
                      mapOf(
                          "game" to "tntrun",
                          "arena" to a.config.name,
                          "victory" to (member.player.uniqueId == winner.player.uniqueId),
                          "players" to a.rules.started,
                      ),
                  activityBit = 128,
              )
          )
    }
    if (global.getBoolean("fireworksonwin", false)) {
      val firework =
          winner.player.world.spawn(
              winner.player.location,
              org.bukkit.entity.Firework::class.java,
          )
      firework.addScoreboardTag("oyasaigames.tntrun.firework")
      firework.fireworkMeta =
          firework.fireworkMeta.also {
            it.addEffect(
                FireworkEffect.builder()
                    .withColor(Color.LIME)
                    .with(FireworkEffect.Type.BALL)
                    .build()
            )
            it.power = 1
          }
    }
    val podium =
        (listOf("1. ${winner.player.name}") +
                a.places
                    .filterKeys { it <= c.getInt("displayfinalpositions", 3) }
                    .toSortedMap()
                    .map { "${it.key}. ${it.value.joinToString(", ")}" })
            .joinToString(" / ")
    val message = "TNTRun ${a.config.name}: $podium"
    val audience =
        if (global.getInt("broadcastwinlevel", 2) >= 2) Bukkit.getOnlinePlayers()
        else a.members.values.map { it.player }
    if (global.getInt("broadcastwinlevel", 2) > 0) audience.forEach { it.sendMessage(message) }
    // Mark command effects before dispatch: a crash can omit a message, never repeat it.
    result.set("delivered", true)
    result.set("xp-applied", true)
    result.set("announced", true)
    saveYaml(file, result)
    global
        .getStringList("commandsonwin")
        .filter { it.isNotBlank() && it != "null" }
        .forEach {
          Bukkit.dispatchCommand(
              Bukkit.getConsoleSender(),
              it.replace("{PLAYER}", winner.player.name),
          )
        }
  }
  a.members.values.toList().forEach { safelyLeave(it) }
  a.rules.active.clear()
  a.bar?.removeAll()
}
