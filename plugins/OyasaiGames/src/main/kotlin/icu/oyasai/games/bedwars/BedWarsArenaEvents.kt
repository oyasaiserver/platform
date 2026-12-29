package icu.oyasai.games.bedwars

import icu.oyasai.games.OyasaiGamesPlugin
import java.util.UUID
import org.bukkit.*
import org.bukkit.block.data.type.Bed
import org.bukkit.entity.*
import org.bukkit.event.block.*
import org.bukkit.event.entity.*
import org.bukkit.event.player.*
import org.bukkit.inventory.*
import org.bukkit.persistence.PersistentDataType

internal fun key(block: org.bukkit.block.Block) = "${block.x},${block.y},${block.z}"

internal fun removeBed(match: BwMatch, team: BwTeam) {
  val block = team.bed.location().block
  val data = block.blockData as? Bed ?: error("Configured target is not a bed")
  val other =
      block.getRelative(if (data.part == Bed.Part.FOOT) data.facing else data.facing.oppositeFace)
  match.terrain.beforeChange(block)
  match.terrain.beforeChange(other)
  block.setType(Material.AIR, false)
  other.setType(Material.AIR, false)
}

internal class BedWarsArenaEvents(
    private val plugin: OyasaiGamesPlugin,
    private val matches: Map<String, BwMatch>,
    private val members: Map<UUID, BwMember>,
    private val currentFiles: () -> BedWarsFiles,
    private val currentStats: () -> BedWarsStats,
    private val entityKey: NamespacedKey,
    private val guarded: (BwMatch, () -> Unit) -> Unit,
    private val reward: (UUID, String, String) -> Unit,
) {
  private val files
    get() = currentFiles()

  private val stats
    get() = currentStats()

  fun protectedArea(match: BwMatch, location: Location): Boolean {
    val generatorRadius = files.sba.getDouble("automatic-protection.spawner-diameter", 5.0) / 2
    val teamRadius = files.sba.getDouble("automatic-protection.team-spawn-diameter", 3.0) / 2
    val storeRadius = files.sba.getDouble("automatic-protection.store-diameter", 3.0) / 2
    return match.config.generators.any {
      it.point.location().distanceSquared(location) <= generatorRadius * generatorRadius
    } ||
        match.config.teams.any {
          it.spawn.location().distanceSquared(location) <= teamRadius * teamRadius
        } ||
        match.config.stores.any {
          it.point.location().distanceSquared(location) <= storeRadius * storeRadius
        }
  }

  fun placeSpecial(player: Player, location: Location, material: Material): Boolean {
    val p = members[player.uniqueId] ?: return false
    if (
        !combatReady(p) ||
            !p.match.config.contains(location) ||
            protectedArea(p.match, location) ||
            (material != Material.AIR && !location.block.type.isAir)
    )
        return false
    if (material == Material.AIR && key(location.block) !in p.match.placed) return false
    p.match.terrain.beforeChange(location.block)
    location.block.setType(material, false)
    p.match.placed.add(key(location.block))
    return true
  }

  fun place(event: BlockPlaceEvent) {
    val p = members[event.player.uniqueId]
    val match = p?.match ?: arenaAt(event.block.location) ?: return
    if (
        p == null ||
            !combatReady(p) ||
            !match.config.contains(event.block.location) ||
            protectedArea(match, event.block.location)
    ) {
      event.isCancelled = true
      return
    }
    guarded(match) { match.terrain.beforeReplaced(event.blockReplacedState) }
    if (match.phase != BwPhase.RUNNING) event.isCancelled = true
  }

  fun placed(event: BlockPlaceEvent) {
    val p = members[event.player.uniqueId] ?: return
    if (!combatReady(p)) return
    val block = event.block
    if (block.type.isAir) return
    p.match.placed.add(key(block))
    if (block.type == Material.SPONGE) {
      val world = block.world
      val matchId = p.match.id
      var soaked = false
      for (dx in -3..3) for (dy in -3..3) for (dz in -3..3) {
        val target = world.getBlockAt(block.x + dx, block.y + dy, block.z + dz)
        if (target.type == Material.WATER && p.match.config.contains(target.location)) {
          p.match.terrain.beforeChange(target)
          target.setType(Material.AIR, false)
          p.match.placed.remove(key(target))
          soaked = true
        }
      }
      if (soaked) {
        world.playSound(block.location, Sound.ENTITY_PLAYER_SPLASH, 0.8f, 1.2f)
        world.spawnParticle(
            Particle.CLOUD,
            block.location.add(0.5, 0.5, 0.5),
            12,
            1.2,
            0.8,
            1.2,
            0.05,
        )
      }
      Bukkit.getScheduler()
          .runTaskLater(
              plugin,
              Runnable {
                if (
                    p.match.id == matchId &&
                        p.match.phase == BwPhase.RUNNING &&
                        block.type == Material.SPONGE
                ) {
                  block.setType(Material.AIR, false)
                  p.match.placed.remove(key(block))
                }
              },
              10L,
          )
    }
  }

  fun breakBlock(event: BlockBreakEvent) {
    val p = members[event.player.uniqueId]
    val match = p?.match ?: arenaAt(event.block.location) ?: return
    if (p == null || !combatReady(p) || !match.config.contains(event.block.location)) {
      event.isCancelled = true
      return
    }
    val bed =
        if (event.block.blockData is Bed) {
          match.config.teams.firstOrNull { t ->
            if (!match.rules.bed(t.name)) return@firstOrNull false
            val original = t.bed.location().block
            original == event.block ||
                (original.blockData as? Bed)?.let { data ->
                  original.getRelative(
                      if (data.part == Bed.Part.FOOT) data.facing else data.facing.oppositeFace
                  ) == event.block
                } == true
          }
        } else null
    if (bed != null) {
      event.isCancelled = true
      guarded(match) {
        if (match.rules.destroyBed(bed.name, p.team)) {
          removeBed(match, bed)
          val eventId = "${match.id}:bed:${bed.name}"
          stats.record(
              p.player.uniqueId,
              eventId,
              mapOf(
                  BedWarsStat.BEDS to 1,
                  BedWarsStat.SCORE to files.config.getInt("statistics.scores.bed-destroy", 30),
              ),
              p.player.name,
          )
          reward(p.player.uniqueId, eventId, "bed-destroy")
          val breakerColor = teamColor(match, p.team)
          val bedColor = teamColor(match, bed.name)
          broadcast(
              match,
              "$bedColor${bed.name} §eのベッドが $breakerColor${p.player.name} §eによって破壊されました！",
          )
          match.members.values.forEach { member ->
            if (member.team == bed.name) {
              sendTitle(member.player, "§c§lベッド破壊！", "§fもうリスポーンできません！", 2500L)
              member.player.playSound(member.player.location, Sound.ENTITY_WITHER_DEATH, 1f, 1f)
            } else {
              member.player.playSound(
                  member.player.location,
                  Sound.ENTITY_ENDER_DRAGON_GROWL,
                  0.8f,
                  1.0f,
              )
            }
          }
        } else if (bed.name == p.team) {
          p.player.sendMessage("§c自分のチームのベッドは破壊できません！")
        }
      }
      return
    }
    if (
        key(event.block) !in match.placed &&
            event.block.type in setOf(Material.CHEST, Material.TRAPPED_CHEST, Material.ENDER_CHEST)
    ) {
      event.isCancelled = true
      return
    }
    val listed = event.block.type.name in files.config.getStringList("breakable.blocks")
    val allowedMap =
        files.config.getBoolean("breakable.enabled") &&
            if (files.config.getBoolean("breakable.asblacklist")) !listed else listed
    if (
        key(event.block) !in match.placed && !allowedMap ||
            protectedArea(match, event.block.location)
    ) {
      event.isCancelled = true
      return
    }
    guarded(match) {
      match.terrain.beforeChange(event.block)
      match.placed.remove(key(event.block))
    }
    if (match.phase != BwPhase.RUNNING) event.isCancelled = true
  }

  fun arenaAt(location: Location) =
      matches.values.firstOrNull {
        it.config.contains(location) &&
            (it.phase != BwPhase.WAITING ||
                files.config.getBoolean("preventArenaFromGriefing", true))
      }

  fun explode(event: EntityExplodeEvent) {
    val entityMatchId =
        event.entity.persistentDataContainer.get(entityKey, PersistentDataType.STRING)
    val match = arenaAt(event.location)
    if (match == null) {
      if (entityMatchId != null) {
        event.isCancelled = true
        event.blockList().clear()
      } else {
        event.blockList().removeIf { arenaAt(it.location) != null }
      }
      return
    }
    if (match.phase != BwPhase.RUNNING || entityMatchId != match.id) {
      event.isCancelled = true
      return
    }
    val exceptions = files.config.getStringList("destroy-placed-blocks-by-explosion-except").toSet()
    val isFireball = event.entity is Fireball
    val origin = event.location
    val world = origin.world
    event.blockList().removeIf {
      val name = it.type.name
      val blastProof =
          name == "OBSIDIAN" ||
              name == "WATER" ||
              name == "GLASS" ||
              name.endsWith("_STAINED_GLASS") ||
              (isFireball && name == "END_STONE")
      val shielded =
          world != null &&
              isShieldedByGlass(origin.x, origin.y, origin.z, it.x, it.y, it.z) { bx, by, bz ->
                val matName = world.getBlockAt(bx, by, bz).type.name
                matName == "GLASS" || matName.endsWith("_STAINED_GLASS")
              }
      !match.config.contains(it.location) ||
          !files.config.getBoolean("destroy-placed-blocks-by-explosion", true) ||
          key(it) !in match.placed ||
          name in exceptions ||
          blastProof ||
          shielded ||
          protectedArea(match, it.location)
    }
    event.yield = 0f
    guarded(match) {
      event.blockList().forEach {
        match.terrain.beforeChange(it)
        match.placed.remove(key(it))
      }
    }
    if (match.phase != BwPhase.RUNNING) event.isCancelled = true
  }

  fun blockExplosion(event: BlockExplodeEvent) {
    if (arenaAt(event.block.location) != null) {
      event.isCancelled = true
    } else {
      event.blockList().removeIf { arenaAt(it.location) != null }
    }
  }

  fun armorStand(event: PlayerArmorStandManipulateEvent) {
    if (event.player.uniqueId in members || arenaAt(event.rightClicked.location) != null)
        event.isCancelled = true
  }

  fun hanging(event: org.bukkit.event.hanging.HangingBreakEvent) {
    if (arenaAt(event.entity.location) != null) event.isCancelled = true
  }

  fun fade(event: BlockFadeEvent) {
    if (arenaAt(event.block.location) != null) event.isCancelled = true
  }

  fun spread(event: BlockSpreadEvent) {
    if (arenaAt(event.block.location) != null) event.isCancelled = true
  }

  fun bucketEmpty(event: PlayerBucketEmptyEvent) {
    val p = members[event.player.uniqueId]
    if (p == null) {
      if (arenaAt(event.block.location) != null) event.isCancelled = true
      return
    }
    if (
        !combatReady(p) ||
            !p.match.config.contains(event.block.location) ||
            protectedArea(p.match, event.block.location)
    )
        event.isCancelled = true
    else {
      guarded(p.match) {
        p.match.terrain.beforeChange(event.block)
        p.match.placed.add(key(event.block))
      }
      if (event.bucket == Material.WATER_BUCKET) {
        val hand = event.hand
        Bukkit.getScheduler()
            .runTask(
                plugin,
                Runnable {
                  if (members[p.player.uniqueId] !== p) return@Runnable
                  val item =
                      if (hand == EquipmentSlot.HAND) p.player.inventory.itemInMainHand
                      else p.player.inventory.itemInOffHand
                  if (item.type == Material.BUCKET) {
                    if (hand == EquipmentSlot.HAND) p.player.inventory.setItemInMainHand(null)
                    else p.player.inventory.setItemInOffHand(null)
                  }
                },
            )
      }
    }
  }

  fun bucketFill(event: PlayerBucketFillEvent) {
    val p = members[event.player.uniqueId]
    if (p == null) {
      if (arenaAt(event.block.location) != null) event.isCancelled = true
      return
    }
    if (!combatReady(p) || key(event.block) !in p.match.placed) event.isCancelled = true
    else guarded(p.match) { p.match.terrain.beforeChange(event.block) }
  }

  fun flow(event: BlockFromToEvent) {
    val match = arenaAt(event.toBlock.location) ?: arenaAt(event.block.location) ?: return
    if (
        !match.config.contains(event.toBlock.location) ||
            protectedArea(match, event.toBlock.location) ||
            event.toBlock.blockData is Bed
    ) {
      event.isCancelled = true
      return
    }
    guarded(match) {
      match.terrain.beforeChange(event.toBlock)
      match.placed.add(key(event.toBlock))
    }
  }

  fun piston(event: BlockPistonExtendEvent) {
    if (arenaAt(event.block.location) != null || event.blocks.any { arenaAt(it.location) != null })
        event.isCancelled = true
  }

  fun pistonBack(event: BlockPistonRetractEvent) {
    if (arenaAt(event.block.location) != null || event.blocks.any { arenaAt(it.location) != null })
        event.isCancelled = true
  }

  fun burn(event: BlockBurnEvent) {
    if (arenaAt(event.block.location) != null) event.isCancelled = true
  }

  fun ignite(event: BlockIgniteEvent) {
    if (arenaAt(event.block.location) != null) event.isCancelled = true
  }

  fun grow(event: BlockGrowEvent) {
    if (arenaAt(event.block.location) != null) event.isCancelled = true
  }

  fun form(event: BlockFormEvent) {
    if (arenaAt(event.block.location) != null) event.isCancelled = true
  }

  fun entityBlock(event: EntityChangeBlockEvent) {
    if (arenaAt(event.block.location) != null) event.isCancelled = true
  }
}
