package icu.oyasai.games.weapons

import icu.oyasai.games.OyasaiGamesPlugin
import java.util.UUID
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import org.bukkit.*
import org.bukkit.entity.*
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.*

internal class WeaponEffects(
    internal val plugin: OyasaiGamesPlugin,
    internal val schedule: (Long, () -> Unit) -> Unit,
) : Listener {
  internal data class Blast(val weapon: WeaponDefinition, val shooter: Player?, val owner: UUID?)

  internal val blasts = mutableMapOf<UUID, Blast>()
  internal val entities = mutableSetOf<Entity>()
  internal val noDrops = mutableSetOf<UUID>()
  private val warned = mutableSetOf<String>()
  private val blastEffects = mutableMapOf<EntityDamageByEntityEvent, () -> Unit>()
  internal val kills = mutableMapOf<UUID, Pair<WeaponDefinition, Player>>()

  internal fun warn(value: String) {
    if (warned.add(value)) plugin.logger.warning("weapons: unsupported or invalid effect: $value")
  }

  fun reload(w: WeaponDefinition, player: Player) = activation(w, "reload", player)

  fun shoot(w: WeaponDefinition, player: Player) {
    sounds(w.s("Shooting.Sounds_Shoot"), player.location)
    if (w.b("Particles.Enable")) particles(w.s("Particles.Particle_Player_Shoot"), player.location)
    activation(w, "shoot", player)
    for (command in w.config.getStringList("Extras.Run_Command")) {
      val expanded = command.replace("<shooter>", player.name)
      if (expanded.startsWith('@'))
          Bukkit.dispatchCommand(Bukkit.getConsoleSender(), expanded.substring(1))
      else player.performCommand(expanded)
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun explosion(event: EntityExplodeEvent) {
    val blast = blasts[event.entity.uniqueId] ?: return
    if (blast.weapon.b("Explosions.Explosion_No_Grief")) event.blockList().clear()
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun damage(event: EntityDamageByEntityEvent) {
    if (event.damager is Firework && event.damager in entities) {
      event.isCancelled = true
      return
    }
    val blast = blasts[event.damager.uniqueId] ?: return
    val w = blast.weapon
    val victim = event.entity as? LivingEntity
    if (victim == null) {
      if (w.b("Explosions.Explosion_No_Grief")) event.isCancelled = true
      return
    }
    if (victim.uniqueId == blast.owner && w.b("Explosions.Enable_Owner_Immunity")) {
      event.isCancelled = true
      return
    }
    if (w.b("Explosions.Explosion_No_Damage")) event.damage = 0.0
    else
        event.damage =
            event.damage * w.config.getDouble("Explosions.Damage_Multiplier", 100.0) / 100.0 *
                WeaponEffectValues.multiplier(w.s("Abilities.Super_Effective"), victim.type.name)
    val origin = event.damager.location.clone()
    blastEffects[event] = {
      potions(w.s("Explosions.Explosion_Potion_Effect"), victim)
      if (w.i("Explosions.Ignite_Victims") > 0) victim.fireTicks = w.i("Explosions.Ignite_Victims")
      if (w.config.contains("Explosions.Knockback"))
          knockback(victim, origin, w.d("Explosions.Knockback"))
      messages(w, "Explosions", blast.shooter, victim)
      summon(w, blast.shooter, victim, victim.location)
      blast.shooter?.let { kills[victim.uniqueId] = w to it }
      schedule(1) { kills.remove(victim.uniqueId) }
    }
  }

  @EventHandler(priority = EventPriority.MONITOR)
  fun appliedBlast(event: EntityDamageByEntityEvent) {
    val apply = blastEffects.remove(event) ?: return
    if (!event.isCancelled) apply()
  }

  @EventHandler
  fun landing(event: EntityChangeBlockEvent) {
    if (event.entity is FallingBlock && event.entity in entities) event.isCancelled = true
  }

  @EventHandler
  fun death(event: EntityDeathEvent) {
    entities.remove(event.entity)
    if (noDrops.remove(event.entity.uniqueId)) {
      event.drops.clear()
      event.droppedExp = 0
    }
    if (event is PlayerDeathEvent) {
      val (w, shooter) = kills.remove(event.entity.uniqueId) ?: return
      w.s("Custom_Death_Message.Normal")
          .takeIf { it.isNotBlank() }
          ?.let {
            event.deathMessage(
                LegacyComponentSerializer.legacySection()
                    .deserialize(
                        color(it)
                            .replace("<shooter>", shooter.name)
                            .replace("<victim>", event.entity.name)
                    )
            )
          }
    }
  }

  fun close() {
    entities.toList().forEach(Entity::remove)
    entities.clear()
    blasts.clear()
    noDrops.clear()
    kills.clear()
    blastEffects.clear()
  }
}
