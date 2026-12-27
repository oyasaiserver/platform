package icu.oyasai.games.pvp

import java.util.logging.Level
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.Material
import org.bukkit.Sound
import org.bukkit.block.Sign
import org.bukkit.block.sign.Side
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.AbstractArrow
import org.bukkit.entity.Player
import org.bukkit.entity.Projectile
import org.bukkit.entity.TNTPrimed
import org.bukkit.event.Event
import org.bukkit.event.block.Action
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.entity.ProjectileHitEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerRespawnEvent
import org.bukkit.inventory.EquipmentSlot

internal fun PvpModule.handleQuit(e: PlayerQuitEvent) {
  val member = players[e.player.uniqueId]
  runCatching { leave(e.player) }
      .onFailure {
        plugin.logger.log(Level.SEVERE, "PvP quit recovery failed; journal retained", it)
      }
  if (member != null && players.remove(e.player.uniqueId) != null) {
    val arena = member.arena
    arena.members.remove(e.player.uniqueId)
    if (arena.phase in setOf("waiting", "countdown") || e.player.uniqueId !in arena.played) {
      runCatching { economy?.refund(member.charge) }
          .onFailure {
            plugin.logger.log(Level.SEVERE, "PvP quit refund failed; journal retained", it)
          }
    }
    runCatching {
      val destination =
          arena.config
              .text("tp.exit", "old")
              .takeUnless { it == "old" }
              ?.let { arena.config.spawns[it]?.location() }
      if (destination != null && store.pending(e.player)) {
        val file = store.file(e.player)
        val y = YamlConfiguration().also { it.load(file) }
        y.set("location", destination)
        saveYaml(file, y)
      }
    }
    val wasFighter = arena.rules.fighters[e.player.uniqueId.toString()] != null
    arena.rules.fighters[e.player.uniqueId.toString()]?.active = false
    isolated(arena) {
      if (arena.phase == "countdown" && !canStart(arena)) arena.phase = "waiting"
      if (arena.phase == "running" && wasFighter) arena.rules.winners()?.let { finish(arena, it) }
    }
  }
}

private fun PvpModule.damageBlockReason(p: Participant, attacker: Player?): String? {
  val c = p.arena.config
  val victim = p.player
  val a = attacker?.let { players[it.uniqueId] }
  return when {
    !p.fighting || p.pendingDeath -> "invalid"
    System.currentTimeMillis() < p.protectedUntil -> "protected"
    c.regions.any { it.contains(victim.location) && "NODAMAGE" in it.flags } -> "nodamage"
    attacker != null &&
        c.spawns
            .filterKeys { isSpawnKeyFor(it, if (c.goal.teams) "${p.team}_fight" else "fight") }
            .values
            .any {
              it.near(
                  Point(
                      victim.world.name,
                      victim.location.x,
                      victim.location.y,
                      victim.location.z,
                  ),
                  c.int("protection.spawn"),
              )
            } -> "spawn"
    attacker != null &&
        (a?.arena !== p.arena ||
            !a.fighting ||
            c.goal.teams && a.team == p.team && !c.bool("perms.teamkill")) -> "team"
    else -> null
  }
}

internal fun PvpModule.handleDamage(e: EntityDamageEvent) {
  val victim = e.entity as? Player ?: return
  val p = players[victim.uniqueId]
  val attacker =
      (e as? EntityDamageByEntityEvent)?.damager.let {
        when (it) {
          is Player -> it
          is Projectile -> it.shooter as? Player
          is TNTPrimed -> it.source as? Player
          else -> null
        }
      }
  val a = attacker?.let { players[it.uniqueId] }
  if (p == null) {
    if (a != null) e.isCancelled = true
    return
  }
  val c = p.arena.config
  val blockReason = damageBlockReason(p, attacker)
  if (blockReason != null) {
    e.isCancelled = true
    if (attacker != null && attacker !== victim) {
      when (blockReason) {
        "protected" -> attacker.sendActionBar(Component.text("相手は無敵時間中です"))
        "spawn" -> attacker.sendActionBar(Component.text("スポーン保護中です"))
        "nodamage" -> attacker.sendActionBar(Component.text("この場所では攻撃できません"))
      }
    }
    return
  }
  if (attacker != null) {
    // Attacking an opponent ends the attacker's own teleport/respawn protection.
    if (a != null && a !== p && a.protectedUntil > 0L) a.protectedUntil = 0L
    p.lastAttacker = attacker
    p.lastHit = System.currentTimeMillis()
  }
  if (e.finalDamage >= victim.health && c.bool("player.preventDeath", true)) {
    if (
        victim.inventory.itemInMainHand.type == Material.TOTEM_OF_UNDYING ||
            victim.inventory.itemInOffHand.type == Material.TOTEM_OF_UNDYING
    )
        return
    e.isCancelled = true
    val damager = (e as? EntityDamageByEntityEvent)?.damager
    if (damager is AbstractArrow) {
      if (attacker != null && attacker !== victim) {
        attacker.playSound(attacker.location, Sound.ENTITY_ARROW_HIT_PLAYER, 0.6f, 0.5f)
      }
      if (damager.pierceLevel == 0) damager.remove()
    }
    isolated(p.arena) { death(p, recentAttacker(p, attacker)) }
  }
}

internal fun PvpModule.handleProjectile(e: ProjectileHitEvent) {
  val victim = e.hitEntity as? Player ?: return
  val attacker = e.entity.shooter as? Player ?: return
  val p = players[victim.uniqueId] ?: return
  val a = players[attacker.uniqueId] ?: return
  val c = p.arena.config
  if (a.arena !== p.arena || !c.has("Projectiles") || damageBlockReason(p, attacker) != null) return
  val key =
      when (e.entity.type) {
        org.bukkit.entity.EntityType.SNOWBALL -> "snowball"
        org.bukkit.entity.EntityType.EGG -> "egg"
        org.bukkit.entity.EntityType.FISHING_BOBBER -> "fishHook"
        org.bukkit.entity.EntityType.ENDER_PEARL -> "enderPearl"
        else -> return
      }
  if (c.bool("modules.projectiles.$key")) {
    victim.damage(0.05, e.entity)
    victim.velocity = e.entity.velocity.multiply(0.3)
  }
}

internal fun PvpModule.handleActualDeath(e: PlayerDeathEvent) {
  val p = players[e.entity.uniqueId] ?: return
  e.drops.clear()
  e.droppedExp = 0
  e.keepInventory = true
  e.keepLevel = true
  isolated(p.arena) { death(p, recentAttacker(p, e.entity.killer)) }
}

internal fun PvpModule.handleRespawn(e: PlayerRespawnEvent) {
  val p = players[e.player.uniqueId]
  if (p != null) {
    val eliminated =
        p.spectator || p.arena.rules.fighters[e.player.uniqueId.toString()]?.active == false
    e.respawnLocation =
        (if (eliminated) p.arena.config.spawns["spectator"]
            else p.arena.config.spawn(p.team, if (p.fighting) "fight" else "lounge"))
            ?.location() ?: e.respawnLocation
  }
  Bukkit.getScheduler()
      .runTask(
          plugin,
          Runnable {
            // A leave or a new participation invalidates this respawn callback.
            if (players[e.player.uniqueId] !== p) return@Runnable
            if (p == null) recover(e.player)
            else
                isolated(p.arena) {
                  val eliminated =
                      p.arena.rules.fighters[e.player.uniqueId.toString()]?.active == false
                  if (eliminated) {
                    p.spectator = true
                    e.player.gameMode = GameMode.SPECTATOR
                    e.player.inventory.clear()
                    p.arena.config.spawns["spectator"]?.let {
                      check(e.player.teleport(it.location()))
                    }
                  } else if (p.fighting) {
                    equip(p, true)
                    resetHealth(p)
                  } else if (p.inLounge) {
                    if (p.kit != null) equip(p)
                    resetHealth(p)
                  } else leave(e.player)
                }
          },
      )
}

internal fun PvpModule.handleMove(e: PlayerMoveEvent) {
  if (e.from.blockX == e.to.blockX && e.from.blockY == e.to.blockY && e.from.blockZ == e.to.blockZ)
      return
  val p = players[e.player.uniqueId] ?: return
  if (!p.fighting || p.pendingDeath) return
  if (
      p.arena.config.bool("general.leavedeath") &&
          p.arena.config.regions.any { it.type == "BATTLE" } &&
          p.arena.config.regions.none { it.type == "BATTLE" && it.contains(e.to) }
  ) {
    isolated(p.arena) { death(p, recentAttacker(p, null)) }
    return
  }
  if (p.arena.config.regions.any { it.contains(e.to) && "LOSE" in it.flags }) {
    isolated(p.arena) { death(p, recentAttacker(p, null), true) }
  } else if (p.arena.config.regions.any { it.contains(e.to) && "DEATH" in it.flags })
      isolated(p.arena) { death(p, recentAttacker(p, e.player.killer)) }
}

internal fun PvpModule.handleInteract(e: PlayerInteractEvent) {
  val p = players[e.player.uniqueId] ?: return
  val block = e.clickedBlock ?: return
  if (p.inLounge && block.type.name == p.arena.config.text("ready.block", "IRON_BLOCK")) {
    e.isCancelled = true
    if (e.hand == EquipmentSlot.HAND || e.action == Action.PHYSICAL) {
      runCatching { ready(p) }.onFailure { e.player.sendMessage(it.message ?: "準備できません") }
    }
    return
  }
  if (
      e.action != Action.PHYSICAL &&
          (p.inLounge || p.fighting && p.arena.config.bool("uses.ingameClassSwitch"))
  ) {
    val sign = block.state as? Sign
    if (sign != null) {
      val kit =
          (0..3)
              .map {
                PlainTextComponentSerializer.plainText()
                    .serialize(sign.getSide(Side.FRONT).line(it))
              }
              .firstNotNullOfOrNull {
                resolveName(it.trim().removeSurrounding("[", "]"), p.arena.config.classes)
              }
      if (kit != null) {
        e.isCancelled = true
        if (e.hand == EquipmentSlot.HAND) {
          runCatching { chooseClass(p, kit) }
              .onFailure { e.player.sendMessage(it.message ?: "選択できません") }
        }
        return
      }
    }
  }
  if (e.useInteractedBlock() == Event.Result.DENY && e.useItemInHand() == Event.Result.DENY) return
  if (
      !p.fighting ||
          (block.state is org.bukkit.block.Container &&
              (protected(block.location, "INVENTORY") ||
                  p.arena.config.regions.none { it.contains(block.location) }))
  )
      e.isCancelled = true
}
