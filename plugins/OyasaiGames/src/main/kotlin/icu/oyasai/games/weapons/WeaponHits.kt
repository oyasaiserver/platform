package icu.oyasai.games.weapons

import kotlin.random.Random
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import org.bukkit.Location
import org.bukkit.entity.Ageable
import org.bukkit.entity.EntityType
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player

internal data class WeaponHit(val damage: Double, val apply: () -> Unit)

internal fun WeaponEffects.planHit(
    w: WeaponDefinition,
    player: Player,
    victim: LivingEntity,
    location: Location,
    flight: Int = 0,
    headshot: Boolean = false,
    melee: Boolean = false,
): WeaponHit {
  val actions = mutableListOf<() -> Unit>()
  if (!melee && headshot && w.b("Headshot.Enable")) {
    actions.add { special(w, "Headshot", "head", "Headshot", player, victim, location) }
  }
  val behind =
      victim.location.direction.dot(
          player.location.toVector().subtract(victim.location.toVector())
      ) < 0
  if (behind && w.b("Backstab.Enable")) {
    actions.add { special(w, "Backstab", "back", "Backstab", player, victim, location) }
  }
  val critical = WeaponEffectValues.chance(w.d("Critical_Hits.Chance"), Random.nextDouble(100.0))
  if (w.b("Critical_Hits.Enable") && critical) {
    actions.add { special(w, "Critical_Hits", "crit", "Critical", player, victim, location) }
  }
  val damage = hitDamage(w, flight, headshot, behind, melee, critical, victim.type.name)
  actions.add {
    if (w.b("Abilities.Reset_Hit_Cooldown")) victim.noDamageTicks = 0
    if (w.config.contains("Abilities.Knockback"))
        knockback(victim, player.location, w.d("Abilities.Knockback"))
    if (w.b("Hit_Events.Enable")) messages(w, "Hit_Events", player, victim)
    activation(w, "hit", player, victim)
    if (w.b("Particles.Enable")) particles(w.s("Particles.Particle_Hit"), location)
    summon(w, player, victim, location)
    kills[victim.uniqueId] = w to player
    schedule(1) { kills.remove(victim.uniqueId) }
  }
  return WeaponHit(damage.coerceAtLeast(0.0)) { actions.forEach { it() } }
}

internal fun WeaponEffects.knockback(victim: LivingEntity, origin: Location, amount: Double) {
  val direction = victim.location.toVector().subtract(origin.toVector())
  if (direction.lengthSquared() > 0)
      direction
          .normalize()
          .multiply(amount * plugin.config.getDouble("weapons.compatibility.knockback-scale", 0.1))
  schedule(1) { if (victim.isValid) victim.velocity = direction }
}

internal fun WeaponEffects.summon(
    w: WeaponDefinition,
    player: Player?,
    victim: LivingEntity,
    at: Location,
) {
  if (
      !w.b("Spawn_Entity_On_Hit.Enable") ||
          !WeaponEffectValues.chance(w.d("Spawn_Entity_On_Hit.Chance"), Random.nextDouble(100.0))
  )
      return
  for (entry in w.s("Spawn_Entity_On_Hit.EntityType_Baby_Explode_Amount").split(',')) {
    val parts = entry.trim().split('-')
    val type =
        parts.getOrNull(0)?.let { runCatching { EntityType.valueOf(it.uppercase()) }.getOrNull() }
    val amount = parts.getOrNull(3)?.toIntOrNull()
    if (parts.size != 4 || type == null || amount == null || amount < 0) {
      warn(entry)
      continue
    }
    repeat(amount) {
      val mob = at.world.spawnEntity(at, type) as? LivingEntity ?: return@repeat
      entities.add(mob)
      w.s("Spawn_Entity_On_Hit.Mob_Name")
          .takeIf { it.isNotBlank() }
          ?.let {
            mob.customName(LegacyComponentSerializer.legacySection().deserialize(color(it)))
          }
      if (w.b("Spawn_Entity_On_Hit.Entity_Disable_Drops")) noDrops.add(mob.uniqueId)
      if (parts[1].equals("true", true) && mob is Ageable) mob.setBaby()
      val lifetime = w.i("Spawn_Entity_On_Hit.Timed_Death")
      if (lifetime > 0)
          schedule(lifetime.toLong()) {
            if (mob.isValid) mob.health = 0.0
            noDrops.remove(mob.uniqueId)
            entities.remove(mob)
          }
    }
  }
  messages(w, "Spawn_Entity_On_Hit", player, victim)
}

/**
 * Damage decisions shared by projectile and melee hits, before Bukkit armor/protection handling.
 */
internal fun hitDamage(
    w: WeaponDefinition,
    flight: Int,
    headshot: Boolean,
    behind: Boolean,
    melee: Boolean,
    critical: Boolean,
    victimType: String,
): Double {
  var damage = w.d("Shooting.Projectile_Damage")
  if (!melee && w.b("Damage_Based_On_Flight_Time.Enable"))
      damage +=
          WeaponEffectValues.flightBonus(
              flight,
              w.d("Damage_Based_On_Flight_Time.Bonus_Damage_Per_Tick"),
              w.config.getDouble("Damage_Based_On_Flight_Time.Maximum_Damage", Double.MAX_VALUE),
          )
  if (!melee && headshot && w.b("Headshot.Enable")) damage += w.d("Headshot.Bonus_Damage")
  if (behind && w.b("Backstab.Enable")) damage += w.d("Backstab.Bonus_Damage")
  if (critical && w.b("Critical_Hits.Enable")) damage += w.d("Critical_Hits.Bonus_Damage")
  return (damage * WeaponEffectValues.multiplier(w.s("Abilities.Super_Effective"), victimType))
      .coerceAtLeast(0.0)
}
