package icu.oyasai.games.weapons

import icu.oyasai.games.weapons.WeaponCombat.Bullet
import kotlin.math.max
import kotlin.random.Random
import org.bukkit.NamespacedKey
import org.bukkit.entity.*
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.bukkit.util.Vector

internal fun WeaponCombat.shoot(player: Player, w: WeaponDefinition) {
  thrown.removeAll { !it.isValid }
  effects.shoot(w, player)
  if (w.b("Shooting.Reset_Fall_Distance")) player.fallDistance = 0f
  if (!(player.isSneaking && w.b("Sneak.Enable") && w.b("Sneak.No_Recoil"))) {
    val observed = WeaponObservedOverrides.forWeapon(w.id)
    val dash = observed?.recoil(player.eyeLocation.direction)
    if (dash != null) player.velocity = dash
    else {
      val recoil =
          player.eyeLocation.direction.multiply(
              -w.d("Shooting.Recoil_Amount") *
                  plugin.config.getDouble("weapons.compatibility.recoil-scale", 0.1)
          )
      if (w.b("Abilities.No_Vertical_Recoil")) recoil.y = 0.0
      player.velocity = player.velocity.add(recoil)
    }
  }
  val spread =
      when {
        zoomed.containsKey(player.uniqueId) -> w.d("Scope.Zoom_Bullet_Spread")
        player.isSneaking && w.b("Sneak.Enable") -> w.d("Sneak.Bullet_Spread")
        else -> w.d("Shooting.Bullet_Spread")
      }
  repeat(max(0, w.i("Shooting.Projectile_Amount"))) {
    val direction =
        player.eyeLocation.direction
            .add(
                Vector(
                    (Random.nextDouble() - .5) *
                        spread *
                        plugin.config.getDouble("weapons.compatibility.spread-scale", 0.1),
                    (Random.nextDouble() - .5) *
                        spread *
                        plugin.config.getDouble("weapons.compatibility.spread-scale", 0.1),
                    (Random.nextDouble() - .5) *
                        spread *
                        plugin.config.getDouble("weapons.compatibility.spread-scale", 0.1),
                )
            )
            .normalize()
    val kind = w.s("Shooting.Projectile_Type").lowercase()
    if (kind == "energy") {
      energy(player, w, direction)
      return@repeat
    }
    if (kind == "grenade" || kind == "flare") {
      val material = WeaponMaterials.resolve(w.s("Shooting.Projectile_Subtype")) ?: return@repeat
      val item = player.world.dropItem(player.eyeLocation, ItemStack(material))
      item.pickupDelay = Int.MAX_VALUE
      item.velocity =
          direction.multiply(
              w.d("Shooting.Projectile_Speed") *
                  plugin.config.getDouble("weapons.compatibility.projectile-speed-scale", 0.1)
          )
      thrown.add(item)
      effects.sounds(w.s("Shooting.Sounds_Projectile"), item.location)
      effects.thrown(w, player, item)
      return@repeat
    }
    val type: Class<out Projectile> =
        when (kind) {
          "egg" -> Egg::class.java
          "fireball" -> SmallFireball::class.java
          else -> Snowball::class.java
        }
    val projectile = player.world.spawn(player.eyeLocation, type)
    projectile.shooter = player
    projectile.velocity =
        direction
            .clone()
            .multiply(
                w.d("Shooting.Projectile_Speed") *
                    plugin.config.getDouble("weapons.compatibility.projectile-speed-scale", 0.1)
            )
    if (projectile is Snowball || projectile is Egg) projectile.setGravity(true)
    if (projectile is Fireball) {
      projectile.direction = direction
      projectile.yield = 0f
      projectile.setIsIncendiary(false)
    }
    if (w.b("Shooting.Projectile_Flames")) projectile.fireTicks = 1200
    projectile.persistentDataContainer.set(
        NamespacedKey(plugin, "weapon_projectile"),
        PersistentDataType.BYTE,
        1,
    )
    bullets[projectile.uniqueId] = Bullet(w, player, now())
    effects.sounds(w.s("Shooting.Sounds_Projectile"), projectile.location)
    val removal = w.s("Shooting.Removal_Or_Drag_Delay").split('-')
    if (removal.size == 2)
        schedule((removal[0].toLongOrNull() ?: 0)) {
          if (projectile.isValid) {
            if (removal[1].equals("true", true)) {
              bullets.remove(projectile.uniqueId)
              projectile.remove()
            } else projectile.velocity = projectile.velocity.multiply(.1)
          }
        }
    schedule(1200) {
      bullets.remove(projectile.uniqueId)
      if (projectile.isValid) projectile.remove()
    }
  }
}

private fun WeaponCombat.energy(player: Player, w: WeaponDefinition, direction: Vector) {
  val parts = w.s("Shooting.Projectile_Subtype").split('-')
  if (parts.size != 4) return
  val range = parts[0].toDoubleOrNull() ?: return
  val radius = parts[1].toDoubleOrNull() ?: return
  if (range <= 0) return
  val origin = player.eyeLocation
  val start = origin.toVector()
  var reachable = range
  if (!parts[2].equals("ALL", true)) {
    val allowance = parts[2].toIntOrNull() ?: 0
    var walls = 0
    var lastBlock: org.bukkit.block.Block? = null
    // A bounded centre-ray scan counts distinct solid blocks, not repeated samples of one block.
    var distance = 0.0
    while (distance <= range) {
      val block = origin.clone().add(direction.clone().multiply(distance)).block
      if (!block.isPassable && block != lastBlock) {
        walls++
        if (walls > allowance) {
          reachable = distance
          break
        }
      }
      lastBlock = block
      distance += .1
    }
  }
  val observed = WeaponObservedOverrides.forWeapon(w.id)
  val bounds = range + radius + if (observed?.blockEnergy == true) .5 else 0.0
  val candidates =
      player.world
          .getNearbyEntities(origin, bounds, bounds, bounds)
          .filter {
            (it is LivingEntity ||
                (it is Minecart &&
                    it.persistentDataContainer.has(NamespacedKey(plugin, "device_weapon")))) &&
                it != player &&
                !it.isDead
          }
          .mapNotNull { entity ->
            val box = entity.boundingBox
            val center = box.center.subtract(start)
            val intersection =
                if (observed?.blockEnergy == true) WeaponObservedOverrides::energyIntersection
                else ::energyIntersection
            intersection(
                    center,
                    Vector(box.widthX / 2, box.height / 2, box.widthZ / 2),
                    direction,
                    radius,
                    reachable,
                )
                ?.let { entity to it }
          }
          .sortedBy { it.second }
  if (candidates.isEmpty() || reachable < range)
      effects.impact(w, player, origin.clone().add(direction.clone().multiply(reachable)), false)
  val limit = parts[3].toIntOrNull() ?: 0
  for ((victim, distance) in if (limit > 0) candidates.take(limit) else candidates) {
    val point = origin.clone().add(direction.clone().multiply(distance))
    if (victim is LivingEntity)
        damage(w, player, victim, point, 0, point.y >= victim.eyeLocation.y - .25)
    else hitMine(victim, player)
    effects.impact(w, player, point)
  }
}

internal fun WeaponCombat.hitMine(entity: Entity, shooter: Player) {
  val vehicle = entity as? org.bukkit.entity.Vehicle ?: return
  if (vehicle.persistentDataContainer.has(NamespacedKey(plugin, "device_weapon"))) {
    plugin.server.pluginManager.callEvent(
        org.bukkit.event.vehicle.VehicleDamageEvent(
            vehicle,
            org.bukkit.damage.DamageSource.builder(org.bukkit.damage.DamageType.PLAYER_ATTACK)
                .withCausingEntity(shooter)
                .withDirectEntity(shooter)
                .build(),
            shooter,
            0.0,
        )
    )
  }
}
