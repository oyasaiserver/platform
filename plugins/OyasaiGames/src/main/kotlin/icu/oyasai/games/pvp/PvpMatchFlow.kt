package icu.oyasai.games.pvp

import java.time.Duration
import net.kyori.adventure.text.Component
import net.kyori.adventure.title.Title
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.Sound
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.Player

internal fun PvpModule.ready(p: Participant) {
  check(p.inLounge)
  check(p.kit != null) { "先にクラスを選んでください" }
  if (p.arena.phase == "running") {
    check(p.arena.rules.fighters[p.player.uniqueId.toString()]?.active != false) {
      "この試合ではすでに脱落しています"
    }
    val spawn =
        if (p.arena.after) p.arena.config.spawns["after"] ?: error("AfterMatch spawn is missing")
        else p.arena.config.spawn(p.team, "fight")
    check(p.player.teleport(spawn.location())) { "テレポートできませんでした" }
    p.ready = true
    p.pendingDeath = false
    equip(p)
    resetHealth(p)
    enterMatch(p)
    if (p.arena.after) p.arena.rules.fighters[p.player.uniqueId.toString()]?.lives = 1
    p.player.sendMessage("準備完了です。")
  } else {
    p.ready = true
    p.player.sendMessage("準備完了です。")
    tryCountdown(p.arena)
  }
}

internal fun PvpModule.enterMatch(p: Participant) {
  val id = p.player.uniqueId.toString()
  val existing = p.arena.rules.fighters[id]
  if (existing == null) p.arena.rules.add(id, p.team)
  else check(existing.active) { "この試合ではすでに脱落しています" }
  p.arena.played.add(p.player.uniqueId)
  economy?.consume(p.charge)
  scoreboard(p.arena)
}

internal fun PvpModule.canStart(arena: ArenaMatch): Boolean {
  val members = arena.members.values.filter { !it.spectator }
  val c = arena.config
  return readyToStart(
      c.goal.teams,
      members.map { it.team to it.ready },
      members.all { it.kit != null },
      c.int("ready.minPlayers", 2),
      autoReadyJoin(c.has("BattlefieldJoin"), c.has("StandardLounge"), c.has("QuickLounge")),
      c.bool("ready.checkEachPlayer"),
      c.bool("ready.checkEachTeam", true),
      c.number("ready.neededRatio", 0.5),
  )
}

internal fun PvpModule.tryCountdown(arena: ArenaMatch) {
  if (arena.phase == "waiting" && canStart(arena)) {
    arena.phase = "countdown"
    arena.countdown = arena.config.int("time.startCountDown", 10)
    announce(
        arena,
        "start",
        arena.config
            .text("msg.starting", "${arena.config.name} starting")
            .replace("%1%", arena.config.name),
    )
  }
}

internal fun PvpModule.tick(arena: ArenaMatch) {
  when (arena.phase) {
    "waiting" -> tryCountdown(arena)
    "countdown" -> {
      if (!canStart(arena)) {
        arena.phase = "waiting"
        broadcast(arena, "人数または準備状態が足りなくなったため、カウントダウンを中止しました。")
        return
      }
      val remaining = arena.countdown--
      if (remaining <= 0) start(arena)
      else {
        broadcast(arena, "開始まで $remaining 秒")
        if (remaining <= 5) {
          arena.members.values.forEach {
            it.player.playSound(it.player.location, Sound.BLOCK_NOTE_BLOCK_HAT, 0.7f, 1.0f)
          }
        }
      }
    }
    "running" -> {
      arena.elapsed++
      if (arena.config.has("AfterMatch") && !arena.after) {
        val afterTime = parseAfterMatchTime(arena.config.text("modules.aftermatch.aftermatch"))
        if (afterTime != null && arena.elapsed >= afterTime) {
          arena.after = true
          val location =
              arena.config.spawns["after"]?.location() ?: error("AfterMatch spawn is missing")
          broadcast(arena, "サドンデス開始！全員の残りライフが 1 になりました！")
          arena.members.values
              .filter { it.fighting }
              .forEach { p ->
                arena.rules.fighters[p.player.uniqueId.toString()]?.lives = 1
                check(p.player.teleport(location))
                resetHealth(p)
              }
        }
      }
      val duration = arena.config.int("general.timer.end")
      arena.rules.winners(duration > 0 && arena.elapsed >= duration)?.let { finish(arena, it) }
      scoreboard(arena)
    }
    "ending" -> if (arena.countdown-- <= 0) reset(arena)
  }
}

private fun PvpModule.start(arena: ArenaMatch) {
  val c = arena.config
  if (c.has("WorldEdit") && c.bool("modules.worldedit.autoload")) {
    check(
        Bukkit.getPluginManager().isPluginEnabled("WorldEdit") ||
            Bukkit.getPluginManager().isPluginEnabled("FastAsyncWorldEdit")
    ) {
      "WorldEdit is unavailable"
    }
    validateSchematics(folder, c)
  }
  val participants = arena.members.values.filter { !it.spectator }
  val spawnIndices = mutableMapOf<String, Int>()
  val plannedSpawns = participants.associateWith { p ->
    val index = spawnIndices.getOrDefault(p.team, 0)
    spawnIndices[p.team] = index + 1
    c.spawn(p.team, "fight", if (c.bool("general.quickspawn", true)) null else index).location()
  }
  saveYaml(arena.matchFile, YamlConfiguration().also { it.set("active", true) })
  arena.terrain.begin()
  arena.terrain.fillChests()
  arena.phase = "running"
  arena.elapsed = 0
  arena.after = false
  arena.winners = emptySet()
  arena.rules =
      MatchRules(
          c.goal,
          c.limit,
          if (c.goal.teams) c.bool("goal.teamdm.suicideScore") else c.bool("uses.suicidepunish"),
      )
  val startTitle =
      Title.title(
          Component.text("試合開始！"),
          Component.text(c.name),
          Title.Times.times(
              Duration.ofMillis(100),
              Duration.ofMillis(1200),
              Duration.ofMillis(300),
          ),
      )
  participants.forEach { p ->
    p.ready = true
    p.pendingDeath = false
    arena.rules.add(p.player.uniqueId.toString(), p.team)
    arena.played.add(p.player.uniqueId)
    economy?.consume(p.charge)
    check(p.player.teleport(plannedSpawns.getValue(p)))
    equip(p)
    resetHealth(p)
    p.player.showTitle(startTitle)
    p.player.playSound(p.player.location, Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 2.0f)
  }
  arena.initialPlayers = arena.rules.fighters.size
  scoreboard(arena)
}

internal fun PvpModule.recentAttacker(p: Participant, attacker: Player?): Player? =
    attacker ?: p.lastAttacker?.takeIf { System.currentTimeMillis() - p.lastHit < 10_000 }

internal fun PvpModule.death(
    p: Participant,
    attacker: Player?,
    eliminate: Boolean = false,
) {
  val arena = p.arena
  if (!p.fighting || p.pendingDeath) return
  p.pendingDeath = true
  arena.rules.death(p.player.uniqueId.toString(), attacker?.uniqueId?.toString())
  if (arena.after || eliminate) arena.rules.fighters[p.player.uniqueId.toString()]?.active = false
  increment(p.player.uniqueId, "deaths")
  val killer =
      attacker
          ?.let { players[it.uniqueId] }
          ?.takeIf {
            it.arena === arena && it !== p && (!arena.config.goal.teams || it.team != p.team)
          }
  if (killer != null) {
    increment(killer.player.uniqueId, "kills")
    reward(killer, "kill")
    if (killer.fighting) {
      PvpItems.list(arena.config.yaml.getList("player.itemsonkill") ?: emptyList<Any>()).forEach {
        killer.player.inventory.addItem(it)
      }
    }
  }
  reward(p, "death")
  broadcast(
      arena,
      "${p.player.name}: ${arena.rules.fighters.getValue(p.player.uniqueId.toString()).deaths} deaths",
  )
  scoreboard(arena)
  arena.rules.winners()?.let { finish(arena, it) }
  Bukkit.getScheduler()
      .runTask(
          plugin,
          Runnable {
            isolated(arena) {
              p.pendingDeath = false
              if (players[p.player.uniqueId] !== p) {
                recover(p.player)
                return@isolated
              }
              if (p.player.isDead) return@isolated
              val eliminated = arena.rules.fighters[p.player.uniqueId.toString()]?.active != true
              if (eliminated && arena.phase == "running") {
                p.spectator = true
                p.player.inventory.clear()
                p.player.gameMode = GameMode.SPECTATOR
                arena.config.spawns["spectator"]?.let { check(p.player.teleport(it.location())) }
              } else if (arena.phase == "running") {
                check(p.player.teleport(arena.config.spawn(p.team, "fight").location()))
                equip(p, true)
                resetHealth(p)
              } else resetHealth(p)
              arena.rules.winners()?.let { if (arena.phase == "running") finish(arena, it) }
            }
          },
      )
}
