package icu.oyasai.games.bedwars

import icu.oyasai.games.OyasaiGamesPlugin
import java.util.UUID
import org.bukkit.*
import org.bukkit.entity.*
import org.bukkit.event.block.*
import org.bukkit.event.entity.*
import org.bukkit.event.player.*
import org.bukkit.inventory.*
import org.bukkit.persistence.PersistentDataType
import org.bukkit.potion.PotionEffectType

internal class BedWarsCombatEvents(
    private val plugin: OyasaiGamesPlugin,
    private val members: Map<UUID, BwMember>,
    private val currentFiles: () -> BedWarsFiles,
    private val worldObjects: BedWarsWorld,
    private val guarded: (BwMatch, () -> Unit) -> Unit,
    private val arenaAt: (Location) -> BwMatch?,
    private val onDeath: (BwMember, UUID?, Boolean) -> Unit,
) {
  private val files
    get() = currentFiles()

  private fun death(p: BwMember, killerId: UUID?, voidDeath: Boolean = false) =
      onDeath(p, killerId, voidDeath)

  fun damage(event: EntityDamageEvent) {
    val victim = event.entity as? Player
    val p = victim?.let { members[it.uniqueId] }
    val damager = (event as? EntityDamageByEntityEvent)?.damager
    val attackId =
        when (damager) {
          is Player -> damager.uniqueId
          is Fireball ->
              damager.persistentDataContainer
                  .get(worldObjects.ownerKey, PersistentDataType.STRING)
                  ?.let {
                    runCatching { UUID.fromString(it) }.getOrNull()
                  } ?: (damager.shooter as? Player)?.uniqueId
          is Projectile ->
              (damager.shooter as? Player)?.uniqueId
                  ?: damager.persistentDataContainer
                      .get(worldObjects.ownerKey, PersistentDataType.STRING)
                      ?.let {
                        runCatching { UUID.fromString(it) }.getOrNull()
                      }
          else ->
              damager
                  ?.persistentDataContainer
                  ?.get(worldObjects.ownerKey, PersistentDataType.STRING)
                  ?.let {
                    runCatching { UUID.fromString(it) }.getOrNull()
                  }
        }
    val attacker = attackId?.let { members[it] }
    if (p == null) {
      if (
          event.entity is Fireball &&
              event.entity.persistentDataContainer.has(
                  worldObjects.entityKey,
                  PersistentDataType.STRING,
              ) &&
              damager is Player &&
              attacker != null &&
              combatReady(attacker) &&
              event.entity.persistentDataContainer.get(
                  worldObjects.entityKey,
                  PersistentDataType.STRING,
              ) == attacker.match.id
      ) {
        event.entity.persistentDataContainer.set(
            worldObjects.ownerKey,
            PersistentDataType.STRING,
            attacker.player.uniqueId.toString(),
        )
        (event.entity as Fireball).shooter = attacker.player
        return
      }
      if (
          (event.entity is IronGolem || event.entity is Silverfish) &&
              event.entity.persistentDataContainer.has(
                  worldObjects.entityKey,
                  PersistentDataType.STRING,
              )
      ) {
        val mobMatchId =
            event.entity.persistentDataContainer.get(
                worldObjects.entityKey,
                PersistentDataType.STRING,
            )
        val ownerId =
            event.entity.persistentDataContainer
                .get(worldObjects.ownerKey, PersistentDataType.STRING)
                ?.let {
                  runCatching { UUID.fromString(it) }.getOrNull()
                }
        val ownerTeam =
            if (attacker != null && mobMatchId == attacker.match.id) {
              ownerId?.let { id ->
                members[id]
                    ?.takeIf { it.match === attacker.match }
                    ?.team
                    ?.takeIf {
                      it.isNotEmpty()
                    } ?: attacker.match.roster[id]
              }
            } else null
        if (
            attacker == null ||
                mobMatchId != attacker.match.id ||
                ownerTeam == null ||
                attacker.team == ownerTeam ||
                !combatReady(attacker)
        )
            event.isCancelled = true
      } else if (
          attacker != null ||
              event.entity.persistentDataContainer.has(
                  worldObjects.entityKey,
                  PersistentDataType.STRING,
              )
      )
          event.isCancelled = true
      return
    }
    val directPlayerAttack = damager is Player
    val damagerMatchId =
        damager?.persistentDataContainer?.get(worldObjects.entityKey, PersistentDataType.STRING)
    val attackerTeam =
        attacker?.takeIf { it.match === p.match }?.team?.takeIf { it.isNotEmpty() }
            ?: if (damagerMatchId == p.match.id) attackId?.let { p.match.roster[it] } else null
    if (
        !combatReady(p) ||
            p.protectedUntil > System.currentTimeMillis() ||
            damager != null &&
                (attackerTeam == null ||
                    (directPlayerAttack &&
                        (attacker == null ||
                            attacker.match !== p.match ||
                            !combatReady(attacker))) ||
                    attacker !== p &&
                        attackerTeam == p.team &&
                        !files.setting(p.match, "friendlyfire"))
    ) {
      event.isCancelled = true
      return
    }
    if (
        attacker === p &&
            (damager is Fireball &&
                !files.config.getBoolean("specials.throwable-fireball.damage-thrower", true) ||
                damager is TNTPrimed &&
                    !files.config.getBoolean("specials.auto-igniteable-tnt.damage-placer", true))
    ) {
      event.isCancelled = true
      return
    }
    if (
        attackId != null &&
            attackId != p.player.uniqueId &&
            attackerTeam != null &&
            attackerTeam != p.team
    ) {
      if (attacker != null) attacker.protectedUntil = 0L
      p.attacker = attackId
      p.attackedAt = System.currentTimeMillis()
      if (p.player.hasPotionEffect(PotionEffectType.INVISIBILITY)) {
        p.player.removePotionEffect(PotionEffectType.INVISIBILITY)
        updateInvisibilityArmor(p)
        p.player.sendMessage("§c攻撃を受けたため透明化が解除されました！")
      }
      if (attacker != null && damager is Arrow && event.finalDamage < victim.health) {
        val remainingHp =
            kotlin.math.ceil((victim.health - event.finalDamage).coerceAtLeast(0.0)).toInt()
        attacker.player.sendMessage(
            "${teamColor(p.match, p.team)}${victim.name} §eの残り体力: §c$remainingHp HP"
        )
        attacker.player.playSound(
            attacker.player.location,
            Sound.ENTITY_EXPERIENCE_ORB_PICKUP,
            0.8f,
            1.2f,
        )
      }
    }
    if (event.finalDamage >= victim.health || event.cause == EntityDamageEvent.DamageCause.VOID) {
      event.isCancelled = true
      val isVoid = event.cause == EntityDamageEvent.DamageCause.VOID
      val credited =
          attackId?.takeIf { id ->
            val teamOfId =
                members[id]?.takeIf { it.match === p.match }?.team?.takeIf { it.isNotEmpty() }
                    ?: p.match.roster[id]
            id != p.player.uniqueId && teamOfId != null && teamOfId != p.team
          } ?: p.attacker?.takeIf { System.currentTimeMillis() - p.attackedAt <= 10_000 }
      guarded(p.match) { death(p, credited, voidDeath = isVoid) }
    }
  }

  fun realDeath(event: PlayerDeathEvent) {
    val p = members[event.entity.uniqueId] ?: return
    event.drops.clear()
    event.droppedExp = 0
    event.keepInventory = true
    event.keepLevel = true
    event.deathMessage(null)
    guarded(p.match) { death(p, event.entity.killer?.uniqueId) }
  }

  fun food(event: FoodLevelChangeEvent) {
    if (event.entity.uniqueId in members && files.config.getBoolean("disable-hunger", true))
        event.isCancelled = true
  }

  fun durability(event: PlayerItemDamageEvent) {
    if (event.player.uniqueId in members && files.sba.getBoolean("disable-item-damage", true))
        event.isCancelled = true
  }

  fun move(event: PlayerMoveEvent) {
    val p = members[event.player.uniqueId] ?: return
    if (p.recovering || event is PlayerTeleportEvent) return
    if (p.match.phase == BwPhase.RUNNING && !p.match.config.contains(event.to)) {
      if (p.spectator || p.respawnAt > 0) {
        val specLoc = p.match.config.spec.location()
        if (
            shouldReturnToLobby(
                event.to.world?.name.orEmpty(),
                event.to.y,
                p.match.config.contains(specLoc),
                specLoc.world?.name.orEmpty(),
                specLoc.y,
                event.to.world?.minHeight ?: -64,
            )
        ) {
          event.to = specLoc
        }
      } else
          guarded(p.match) {
            death(
                p,
                p.attacker?.takeIf { System.currentTimeMillis() - p.attackedAt <= 10_000 },
                voidDeath = true,
            )
          }
    }
  }

  fun teleport(event: PlayerTeleportEvent) {
    val p = members[event.player.uniqueId]
    if (p == null) {
      if (
          event.cause == PlayerTeleportEvent.TeleportCause.ENDER_PEARL && arenaAt(event.to) != null
      ) {
        event.isCancelled = true
      }
      return
    }
    if (p.recovering || event.cause == PlayerTeleportEvent.TeleportCause.PLUGIN) return
    if (!combatReady(p) || !p.match.config.contains(event.to)) event.isCancelled = true
  }

  fun blockDropItem(event: BlockDropItemEvent) {
    val p = members[event.player.uniqueId] ?: return
    if (p.match.phase == BwPhase.RUNNING) {
      event.items.forEach { worldObjects.own(p.match, it) }
    }
  }

  fun consume(event: PlayerItemConsumeEvent) {
    val p = members[event.player.uniqueId] ?: return
    if (!combatReady(p)) {
      event.isCancelled = true
      return
    }
    if (event.item.type == Material.MILK_BUCKET) {
      event.isCancelled = true
      val hand = event.hand
      val handItem =
          if (hand == EquipmentSlot.HAND) p.player.inventory.itemInMainHand
          else p.player.inventory.itemInOffHand
      if (handItem.amount <= 1) {
        if (hand == EquipmentSlot.HAND) p.player.inventory.setItemInMainHand(null)
        else p.player.inventory.setItemInOffHand(null)
      } else {
        handItem.amount -= 1
      }
      p.trapImmuneUntil = p.match.elapsed + 30.0
      p.player.playSound(p.player.location, Sound.ENTITY_GENERIC_DRINK, 1f, 1f)
      p.player.sendMessage("§bマジックミルクを使用しました！30秒間トラップを無効化します。")
      return
    }
    if (event.item.type != Material.POTION) return
    Bukkit.getScheduler()
        .runTask(
            plugin,
            Runnable {
              if (members[p.player.uniqueId] !== p) return@Runnable
              p.player.inventory.storageContents.forEachIndexed { index, item ->
                if (item?.type == Material.GLASS_BOTTLE) p.player.inventory.setItem(index, null)
              }
              if (p.player.inventory.itemInOffHand.type == Material.GLASS_BOTTLE) {
                p.player.inventory.setItemInOffHand(null)
              }
            },
        )
  }

  fun bedEnter(event: PlayerBedEnterEvent) {
    if (event.player.uniqueId in members) event.isCancelled = true
  }

  fun launch(event: ProjectileLaunchEvent) {
    val player = (event.entity.shooter as? Player) ?: return
    val p = members[player.uniqueId] ?: return
    if (!combatReady(p)) {
      event.isCancelled = true
      return
    }
    worldObjects.own(p.match, event.entity, player)
  }

  fun egg(event: PlayerEggThrowEvent) {
    if (event.player.uniqueId in members) event.isHatching = false
  }

  fun mobDeath(event: EntityDeathEvent) {
    if (
        event.entity.persistentDataContainer.has(worldObjects.entityKey, PersistentDataType.STRING)
    ) {
      event.drops.clear()
      event.droppedExp = 0
    }
  }

  fun arrowPickup(event: PlayerPickupArrowEvent) {
    val tagged =
        event.arrow.persistentDataContainer.get(worldObjects.entityKey, PersistentDataType.STRING)
            ?: return
    val p = members[event.player.uniqueId]
    if (p == null || !combatReady(p) || p.match.id != tagged) event.isCancelled = true
  }

  fun splash(event: PotionSplashEvent) {
    val tagged =
        event.potion.persistentDataContainer.get(worldObjects.entityKey, PersistentDataType.STRING)
            ?: return
    event.affectedEntities.forEach { target ->
      if (members[target.uniqueId]?.match?.id != tagged) event.setIntensity(target, 0.0)
    }
  }
}
