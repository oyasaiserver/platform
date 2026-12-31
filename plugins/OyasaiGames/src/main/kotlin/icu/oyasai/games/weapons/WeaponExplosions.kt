package icu.oyasai.games.weapons

import icu.oyasai.games.weapons.WeaponEffects.Blast
import java.util.UUID
import kotlin.math.abs
import kotlin.random.Random
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.entity.FallingBlock
import org.bukkit.entity.Item
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.entity.TNTPrimed
import org.bukkit.inventory.ItemStack
import org.bukkit.util.Vector

internal fun WeaponEffects.impact(
    w: WeaponDefinition,
    player: Player?,
    location: Location,
    hit: Boolean = true,
    flight: Int = 0,
    owner: UUID? = player?.uniqueId,
) {
  if (w.b("Particles.Enable")) particles(w.s("Particles.Particle_Impact_Anything"), location)
  if (w.b("Hit_Events.Enable")) sounds(w.s("Hit_Events.Sounds_Impact"), location)
  if (w.b("Lightning.Enable") && (hit || w.b("Lightning.On_Impact_With_Anything")))
      lightning(w, location)
  if (w.b("Airstrikes.Enable") && hit) airstrike(w, player, location)
  if (
      w.b("Explosions.Enable") &&
          (hit || w.b("Explosions.On_Impact_With_Anything")) &&
          flight >= w.i("Explosions.Projectile_Activation_Time")
  ) {
    schedule(w.i("Explosions.Explosion_Delay").toLong()) {
      explode(w, player, location, owner = owner)
    }
  }
}

internal fun WeaponEffects.impactDevice(w: WeaponDefinition, owner: UUID, location: Location) =
    impact(w, Bukkit.getPlayer(owner), location, owner = owner)

internal fun WeaponEffects.thrown(w: WeaponDefinition, player: Player, item: Item) {
  entities.add(item)
  when {
    w.s("Shooting.Projectile_Type").equals("flare", true) ->
        schedule(w.i("Airstrikes.Flare_Activation_Delay").toLong()) {
          val at = item.location
          item.remove()
          entities.remove(item)
          airstrike(w, player, at)
        }
    w.b("Cluster_Bombs.Enable") ->
        split(w, player, item, w.config.getInt("Cluster_Bombs.Number_Of_Splits", 1))
    else ->
        schedule(w.i("Explosions.Explosion_Delay").toLong()) {
          val at = item.location
          item.remove()
          entities.remove(item)
          explode(w, player, at)
        }
  }
}

private fun WeaponEffects.split(
    w: WeaponDefinition,
    player: Player?,
    item: Item,
    remaining: Int,
) {
  schedule(w.i("Cluster_Bombs.Delay_Before_Split").toLong()) {
    if (!item.isValid) return@schedule
    val at = item.location
    item.remove()
    entities.remove(item)
    particles(w.s("Cluster_Bombs.Particle_Release"), at)
    sounds(w.s("Cluster_Bombs.Sounds_Release"), at)
    val material = WeaponMaterials.resolve(w.s("Cluster_Bombs.Bomblet_Type")) ?: return@schedule
    repeat(w.i("Cluster_Bombs.Number_Of_Bomblets")) {
      val bomblet = at.world.dropItem(at, ItemStack(material))
      bomblet.pickupDelay = Int.MAX_VALUE
      bomblet.velocity = scatter(w.d("Cluster_Bombs.Speed_Of_Bomblets"))
      entities.add(bomblet)
      if (remaining > 1) split(w, player, bomblet, remaining - 1)
      else detonateLater(w, player, bomblet)
    }
  }
}

private fun WeaponEffects.explode(
    w: WeaponDefinition,
    player: Player?,
    at: Location,
    cluster: Boolean = true,
    owner: UUID? = player?.uniqueId,
) {
  // The public guide applies Lightning to grenade detonation, including released bomblets.
  if (grenadeDetonationLightning(w.s("Shooting.Projectile_Type"), w.b("Lightning.Enable")))
      lightning(w, at)
  if (!w.b("Explosions.Enable")) return
  val tnt = at.world.spawn(at, TNTPrimed::class.java)
  tnt.source = player
  tnt.yield = w.config.getDouble("Explosions.Explosion_Radius", 4.0).toFloat()
  tnt.fuseTicks = 0
  blasts[tnt.uniqueId] = Blast(w, player, owner)
  entities.add(tnt)
  sounds(w.s("Explosions.Sounds_Explode"), at)
  if (w.b("Shrapnel.Enable")) shrapnel(w, at)
  if (cluster && w.b("Cluster_Bombs.Enable")) {
    val material = WeaponMaterials.resolve(w.s("Cluster_Bombs.Bomblet_Type")) ?: return
    val item = at.world.dropItem(at, ItemStack(material))
    item.pickupDelay = Int.MAX_VALUE
    entities.add(item)
    split(w, player, item, w.config.getInt("Cluster_Bombs.Number_Of_Splits", 1))
  }
  schedule(2) {
    if (tnt.isValid) tnt.remove()
    blasts.remove(tnt.uniqueId)
    entities.remove(tnt)
  }
}

private fun WeaponEffects.airstrike(w: WeaponDefinition, player: Player?, at: Location) {
  particles(w.s("Airstrikes.Particle_Call_Airstrike"), at)
  w.s("Airstrikes.Message_Call_Airstrike")
      .takeIf { it.isNotBlank() }
      ?.let { player?.sendMessage(color(it).replace("<shooter>", player.name)) }
  sounds(w.s("Airstrikes.Sounds_Airstrike"), at)
  val strikes =
      if (w.b("Airstrikes.Multiple_Strikes.Enable"))
          w.config.getInt("Airstrikes.Multiple_Strikes.Number_Of_Strikes", 1)
      else 1
  val area = w.config.getInt("Airstrikes.Area", 1)
  val material = WeaponMaterials.resolve(w.s("Airstrikes.Block_Type")) ?: return
  repeat(strikes) { strike ->
    schedule((strike * w.i("Airstrikes.Multiple_Strikes.Delay_Between_Strikes")).toLong()) {
      for (x in 0 until area) for (z in 0 until area) {
        val block = fallingBlock(bombLocation(w, at, x, z, area), material)
        entities.add(block)
        fallingBomb(w, player, block, 0)
      }
    }
  }
}

private fun WeaponEffects.fallingBomb(
    w: WeaponDefinition,
    player: Player?,
    block: FallingBlock,
    age: Int,
) {
  schedule(1) {
    if (!block.isValid || block.isOnGround || age >= 200) {
      val at = block.location
      block.remove()
      entities.remove(block)
      explode(w, player, at, false)
    } else fallingBomb(w, player, block, age + 1)
  }
}

/** Grenades use lightning at detonation rather than the ordinary projectile collision gate. */
internal fun grenadeDetonationLightning(projectileType: String, enabled: Boolean): Boolean =
    enabled && projectileType.equals("grenade", true)

private fun lightning(w: WeaponDefinition, at: Location) {
  if (w.b("Lightning.No_Damage")) at.world.strikeLightningEffect(at)
  else at.world.strikeLightning(at)
}

/** A random upward direction for fragments, at the configured [speed]. */
private fun WeaponEffects.scatter(speed: Double): Vector =
    Vector(Random.nextDouble(-1.0, 1.0), Random.nextDouble(), Random.nextDouble(-1.0, 1.0))
        .multiply(
            speed * plugin.config.getDouble("weapons.compatibility.projectile-speed-scale", 0.1)
        )

private fun WeaponEffects.detonateLater(w: WeaponDefinition, player: Player?, bomblet: Item) {
  val variation = w.i("Cluster_Bombs.Detonation_Delay_Variation").coerceAtLeast(0)
  val delay =
      (w.i("Cluster_Bombs.Delay_Before_Detonation") + Random.nextInt(-variation, variation + 1))
          .coerceAtLeast(0)
  schedule(delay.toLong()) {
    val there = bomblet.location
    bomblet.remove()
    entities.remove(bomblet)
    explode(w, player, there, false)
  }
}

private fun WeaponEffects.shrapnel(w: WeaponDefinition, at: Location) {
  val material = WeaponMaterials.resolve(w.s("Shrapnel.Block_Type"))
  if (material == null || !material.isBlock) return
  repeat(w.i("Shrapnel.Amount")) {
    val block = fallingBlock(at, material)
    block.velocity = scatter(w.d("Shrapnel.Speed"))
    entities.add(block)
    schedule(200) {
      block.remove()
      entities.remove(block)
    }
  }
}

/** Spawns a falling block that neither drops an item nor hurts entities. */
private fun fallingBlock(at: Location, material: Material): FallingBlock {
  val block = at.world.spawnFallingBlock(at, material.createBlockData())
  block.dropItem = false
  block.setHurtEntities(false)
  return block
}

/** Where the bomb at grid position [x], [z] of an [area]-wide airstrike starts to fall. */
private fun bombLocation(w: WeaponDefinition, at: Location, x: Int, z: Int, area: Int): Location {
  fun variation(key: String): Double {
    val amount = abs(w.d("Airstrikes.$key"))
    return if (amount == 0.0) 0.0 else Random.nextDouble(-amount, amount)
  }
  val spacing = w.d("Airstrikes.Distance_Between_Bombs") + 1.0
  return at.clone()
      .add(
          (x - (area - 1) / 2.0) * spacing + variation("Horizontal_Variation"),
          w.d("Airstrikes.Height_Dropped") + variation("Vertical_Variation"),
          (z - (area - 1) / 2.0) * spacing + variation("Horizontal_Variation"),
      )
}

/** Runs once the damage event of a [blast] has been accepted. */
internal fun WeaponEffects.applyBlast(blast: Blast, victim: LivingEntity, origin: Location) {
  val w = blast.weapon
  potions(w.s("Explosions.Explosion_Potion_Effect"), victim)
  if (w.i("Explosions.Ignite_Victims") > 0) victim.fireTicks = w.i("Explosions.Ignite_Victims")
  if (w.config.contains("Explosions.Knockback"))
      knockback(victim, origin, w.d("Explosions.Knockback"))
  messages(w, "Explosions", blast.shooter, victim)
  summon(w, blast.shooter, victim, victim.location)
  blast.shooter?.let { kills[victim.uniqueId] = w to it }
  schedule(1) { kills.remove(victim.uniqueId) }
}
