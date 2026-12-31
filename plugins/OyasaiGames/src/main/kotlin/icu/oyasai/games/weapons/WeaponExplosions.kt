package icu.oyasai.games.weapons

import icu.oyasai.games.weapons.WeaponEffects.Blast
import java.util.UUID
import kotlin.math.abs
import kotlin.random.Random
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.entity.FallingBlock
import org.bukkit.entity.Item
import org.bukkit.entity.Player
import org.bukkit.entity.TNTPrimed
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
  if (w.b("Lightning.Enable") && (hit || w.b("Lightning.On_Impact_With_Anything"))) {
    if (w.b("Lightning.No_Damage")) location.world.strikeLightningEffect(location)
    else location.world.strikeLightning(location)
  }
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

internal fun WeaponEffects.split(w: WeaponDefinition, player: Player?, item: Item, remaining: Int) {
  schedule(w.i("Cluster_Bombs.Delay_Before_Split").toLong()) {
    if (!item.isValid) return@schedule
    val at = item.location
    item.remove()
    entities.remove(item)
    particles(w.s("Cluster_Bombs.Particle_Release"), at)
    sounds(w.s("Cluster_Bombs.Sounds_Release"), at)
    val material = WeaponMaterials.resolve(w.s("Cluster_Bombs.Bomblet_Type")) ?: return@schedule
    repeat(w.i("Cluster_Bombs.Number_Of_Bomblets")) {
      val bomblet = at.world.dropItem(at, org.bukkit.inventory.ItemStack(material))
      bomblet.pickupDelay = Int.MAX_VALUE
      bomblet.velocity =
          Vector(Random.nextDouble(-1.0, 1.0), Random.nextDouble(), Random.nextDouble(-1.0, 1.0))
              .multiply(
                  w.d("Cluster_Bombs.Speed_Of_Bomblets") *
                      plugin.config.getDouble("weapons.compatibility.projectile-speed-scale", 0.1)
              )
      entities.add(bomblet)
      if (remaining > 1) split(w, player, bomblet, remaining - 1)
      else {
        val variation = w.i("Cluster_Bombs.Detonation_Delay_Variation").coerceAtLeast(0)
        val delay =
            (w.i("Cluster_Bombs.Delay_Before_Detonation") +
                    Random.nextInt(-variation, variation + 1))
                .coerceAtLeast(0)
        schedule(delay.toLong()) {
          val there = bomblet.location
          bomblet.remove()
          entities.remove(bomblet)
          explode(w, player, there, false)
        }
      }
    }
  }
}

internal fun WeaponEffects.explode(
    w: WeaponDefinition,
    player: Player?,
    at: Location,
    cluster: Boolean = true,
    owner: UUID? = player?.uniqueId,
) {
  // The public guide applies Lightning to grenade detonation, including released bomblets.
  if (grenadeDetonationLightning(w.s("Shooting.Projectile_Type"), w.b("Lightning.Enable"))) {
    if (w.b("Lightning.No_Damage")) at.world.strikeLightningEffect(at)
    else at.world.strikeLightning(at)
  }
  if (!w.b("Explosions.Enable")) return
  val tnt = at.world.spawn(at, TNTPrimed::class.java)
  tnt.source = player
  tnt.yield = w.config.getDouble("Explosions.Explosion_Radius", 4.0).toFloat()
  tnt.fuseTicks = 0
  blasts[tnt.uniqueId] = Blast(w, player, owner)
  entities.add(tnt)
  sounds(w.s("Explosions.Sounds_Explode"), at)
  if (w.b("Shrapnel.Enable")) {
    val material = WeaponMaterials.resolve(w.s("Shrapnel.Block_Type"))
    if (material != null && material.isBlock)
        repeat(w.i("Shrapnel.Amount")) {
          val block = at.world.spawnFallingBlock(at, material.createBlockData())
          block.dropItem = false
          block.setHurtEntities(false)
          block.velocity =
              Vector(
                      Random.nextDouble(-1.0, 1.0),
                      Random.nextDouble(),
                      Random.nextDouble(-1.0, 1.0),
                  )
                  .multiply(
                      w.d("Shrapnel.Speed") *
                          plugin.config.getDouble(
                              "weapons.compatibility.projectile-speed-scale",
                              0.1,
                          )
                  )
          entities.add(block)
          schedule(200) {
            block.remove()
            entities.remove(block)
          }
        }
  }
  if (cluster && w.b("Cluster_Bombs.Enable")) {
    val material = WeaponMaterials.resolve(w.s("Cluster_Bombs.Bomblet_Type")) ?: return
    val item = at.world.dropItem(at, org.bukkit.inventory.ItemStack(material))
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

internal fun WeaponEffects.airstrike(w: WeaponDefinition, player: Player?, at: Location) {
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
        fun variation(key: String): Double {
          val amount = abs(w.d("Airstrikes.$key"))
          return if (amount == 0.0) 0.0 else Random.nextDouble(-amount, amount)
        }
        val spacing = w.d("Airstrikes.Distance_Between_Bombs") + 1.0
        val location =
            at.clone()
                .add(
                    (x - (area - 1) / 2.0) * spacing + variation("Horizontal_Variation"),
                    w.d("Airstrikes.Height_Dropped") + variation("Vertical_Variation"),
                    (z - (area - 1) / 2.0) * spacing + variation("Horizontal_Variation"),
                )
        val block = at.world.spawnFallingBlock(location, material.createBlockData())
        block.dropItem = false
        block.setHurtEntities(false)
        entities.add(block)
        fallingBomb(w, player, block, 0)
      }
    }
  }
}

internal fun WeaponEffects.fallingBomb(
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
