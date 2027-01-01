package icu.oyasai.games.weapons

import icu.oyasai.games.resolveSound
import org.bukkit.Color
import org.bukkit.FireworkEffect
import org.bukkit.Location
import org.bukkit.NamespacedKey
import org.bukkit.Particle
import org.bukkit.Registry
import org.bukkit.entity.Firework
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.potion.PotionEffect

internal fun WeaponEffects.sounds(value: String, location: Location) {
  for (entry in value.split(',').filter { it.isNotBlank() }) {
    val parsed = WeaponEffectValues.sound(entry)
    if (parsed == null) {
      warn(entry)
      continue
    }
    val name = WeaponEffectValues.soundAliases[parsed.name] ?: parsed.name
    val sound = resolveSound(name)
    if (sound == null) {
      warn(entry)
      continue
    }
    val at = location.clone()
    schedule(parsed.delay) { at.world.playSound(at, sound, parsed.volume, parsed.pitch) }
  }
}

internal fun WeaponEffects.particles(value: String, location: Location) {
  for (entry in value.split(',').filter { it.isNotBlank() }) {
    val parts = entry.trim().lowercase().split('-')
    when (parts[0]) {
      "smoke" -> location.world.spawnParticle(Particle.SMOKE, location, 8, .15, .15, .15, 0.0)
      "flames" -> location.world.spawnParticle(Particle.FLAME, location, 8, .15, .15, .15, 0.0)
      "explosion" -> location.world.spawnParticle(Particle.EXPLOSION, location, 1)
      "lightning" -> location.world.strikeLightningEffect(location)
      "block_break" -> {
        val material = parts.getOrNull(1)?.let(WeaponMaterials::resolve)
        if (material != null && material.isBlock)
            location.world.spawnParticle(
                Particle.BLOCK,
                location,
                20,
                .2,
                .2,
                .2,
                material.createBlockData(),
            )
        else warn(entry)
      }
      else -> warn(entry)
    }
  }
}

internal fun WeaponEffects.potions(value: String, target: LivingEntity) {
  for (entry in value.split(',').filter { it.isNotBlank() }) {
    val potion = WeaponEffectValues.potion(entry)
    val type = potion?.let { Registry.EFFECT.get(NamespacedKey.minecraft(it.name)) }
    if (potion == null || type == null) {
      warn(entry)
      continue
    }
    target.addPotionEffect(PotionEffect(type, potion.duration, potion.amplifier))
  }
}

internal fun WeaponEffects.activation(
    w: WeaponDefinition,
    action: String,
    shooter: Player,
    victim: LivingEntity? = null,
) {
  if (action in w.s("Potion_Effects.Activation").lowercase().split(',').map { it.trim() }) {
    potions(w.s("Potion_Effects.Potion_Effect_Shooter"), shooter)
    victim?.let { potions(w.s("Potion_Effects.Potion_Effect_Victim"), it) }
  }
}

internal fun WeaponEffects.messages(
    w: WeaponDefinition,
    section: String,
    shooter: Player?,
    victim: LivingEntity?,
) {
  fun expand(value: String) =
      color(value)
          .replace("<shooter>", shooter?.name.orEmpty())
          .replace("<victim>", victim?.name ?: "")
  w.s("$section.Message_Shooter")
      .takeIf { it.isNotBlank() }
      ?.let { shooter?.sendMessage(expand(it)) }
  if (victim is Player)
      w.s("$section.Message_Victim")
          .takeIf { it.isNotBlank() }
          ?.let { victim.sendMessage(expand(it)) }
  shooter?.let { sounds(w.s("$section.Sounds_Shooter"), it.location) }
  victim?.let { sounds(w.s("$section.Sounds_Victim"), it.location) }
}

internal fun WeaponEffects.special(
    w: WeaponDefinition,
    section: String,
    action: String,
    particle: String,
    shooter: Player,
    victim: LivingEntity,
    location: Location,
) {
  messages(w, section, shooter, victim)
  activation(w, action, shooter, victim)
  if (w.b("Particles.Enable")) particles(w.s("Particles.Particle_$particle"), location)
  if (w.b("Fireworks.Enable")) fireworks(w.s("Fireworks.Firework_$particle"), location)
}

internal fun WeaponEffects.fireworks(value: String, at: Location) {
  for (entry in value.split(',').filter { it.isNotBlank() }) {
    val p = entry.split('-')
    val effect =
        runCatching {
              require(p.size == 6)
              FireworkEffect.builder()
                  .with(FireworkEffect.Type.valueOf(p[0].uppercase()))
                  .trail(p[1].lowercase().toBooleanStrict())
                  .flicker(p[2].lowercase().toBooleanStrict())
                  .withColor(Color.fromRGB(p[3].toInt(), p[4].toInt(), p[5].toInt()))
                  .build()
            }
            .getOrNull()
    if (effect == null) {
      warn(entry)
      continue
    }
    val rocket = at.world.spawn(at, Firework::class.java)
    rocket.fireworkMeta = rocket.fireworkMeta.apply { addEffect(effect) }
    entities.add(rocket)
    rocket.detonate()
    schedule(2) {
      rocket.remove()
      entities.remove(rocket)
    }
  }
}
