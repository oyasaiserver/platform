package icu.oyasai.games.weapons

import icu.oyasai.games.FakeEntity
import icu.oyasai.games.FakeItemStack
import icu.oyasai.games.FakePlayer
import icu.oyasai.games.FakeServer
import icu.oyasai.games.legacyText
import java.lang.reflect.Proxy
import kotlin.test.*
import net.kyori.adventure.text.Component
import org.bukkit.ExplosionResult
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.block.data.BlockData
import org.bukkit.damage.DamageSource
import org.bukkit.entity.*
import org.bukkit.event.entity.*
import org.bukkit.inventory.ItemStack
import org.bukkit.potion.PotionEffect
import org.bukkit.util.Vector
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated

@Isolated
class WeaponEffectsFlowTest {
  private class Scene(val server: FakeServer, val fixture: WeaponFixture) {
    val effects = fixture.effects
    val shooter: FakePlayer = server.player("Alice")
    val victim: FakePlayer = server.player("Bob", x = 5.0)
    val at: Location = server.at(5.0, 64.0, 5.0)
    val explosions
      get() = server.spawned<TNTPrimed>()
  }

  private fun run(test: Scene.() -> Unit) {
    FakeServer().use { Scene(this, WeaponFixture(this)).test() }
  }

  private fun gun(vararg values: Pair<String, Any>) = weapon("Gun", Material.BOOK, *values)

  private val damageSource =
      Proxy.newProxyInstance(
          DamageSource::class.java.classLoader,
          arrayOf(DamageSource::class.java),
      ) { _, _, _ ->
        null
      } as DamageSource

  @Suppress("DEPRECATION")
  private fun blast(tnt: FakeEntity, target: Entity, damage: Double = 8.0) =
      EntityDamageByEntityEvent(
          tnt.cast(),
          target,
          EntityDamageEvent.DamageCause.ENTITY_EXPLOSION,
          damageSource,
          damage,
      )

  @Test
  fun `effect event handlers keep their events priorities and cancellation filters`() {
    assertEquals(
        """
        appliedBlast EntityDamageByEntityEvent MONITOR false
        damage EntityDamageByEntityEvent HIGHEST true
        death EntityDeathEvent NORMAL false
        explosion EntityExplodeEvent HIGHEST true
        landing EntityChangeBlockEvent NORMAL false
        """
            .trimIndent()
            .lines(),
        handlers(WeaponEffects::class.java),
    )
  }

  @Test
  fun `impact explodes after the delay with the configured yield and clears the TNT`() = run {
    val w =
        gun(
            "Explosions.Enable" to true,
            "Explosions.Explosion_Delay" to 7,
            "Explosions.Explosion_Radius" to 2.5,
            "Explosions.Projectile_Activation_Time" to 3,
            "Explosions.Sounds_Explode" to "EXPLODE-1-1-2",
        )
    effects.impact(w, shooter.player, at, hit = true, flight = 2)
    effects.impact(w, shooter.player, at, hit = false, flight = 9)
    server.tick(20)
    assertTrue(explosions.isEmpty(), "armed too late or did not hit")
    effects.impact(w, shooter.player, at, hit = true, flight = 3)
    server.tick(6)
    assertTrue(explosions.isEmpty())
    server.tick()
    val tnt = explosions.single()
    assertEquals(at, tnt.location)
    assertEquals(2.5f, tnt.state["yield"])
    assertEquals(0, tnt.state["fuseTicks"])
    assertEquals(shooter.player, tnt.state["source"])
    assertTrue(tnt.valid)
    server.tick(2)
    assertFalse(tnt.valid)
    assertEquals(listOf("entity.generic.explode"), fixture.sounds())
    assertEquals(0, server.pendingTasks)
  }

  @Test
  fun `shrapnel flies without dropping and is removed after ten seconds`() = run {
    effects.impact(
        gun(
            "Explosions.Enable" to true,
            "Shrapnel.Enable" to true,
            "Shrapnel.Block_Type" to "51",
            "Shrapnel.Amount" to 6,
            "Shrapnel.Speed" to 10,
        ),
        shooter.player,
        at,
    )
    val pieces = server.alive<FallingBlock>()
    assertEquals(6, pieces.size)
    for (piece in pieces) {
      assertEquals(false, piece.state["dropItem"])
      assertEquals(false, piece.state["hurtEntities"])
      val velocity = piece.state["velocity"] as Vector
      assertTrue(velocity.x in -1.0..1.0 && velocity.y in 0.0..1.0 && velocity.z in -1.0..1.0)
      val landing =
          EntityChangeBlockEvent(
              piece.cast(),
              server.block(5, 64, 5).cast(),
              piece.state["blockData"] as BlockData,
          )
      effects.landing(landing)
      assertTrue(landing.isCancelled)
    }
    server.tick(199)
    assertEquals(6, server.alive<FallingBlock>().size)
    server.tick()
    assertEquals(0, server.alive<FallingBlock>().size)
  }

  @Test
  fun `cluster bombs split repeatedly and only the last generation explodes`() = run {
    val w =
        gun(
            "Explosions.Enable" to true,
            "Cluster_Bombs.Enable" to true,
            "Cluster_Bombs.Bomblet_Type" to "159",
            "Cluster_Bombs.Number_Of_Splits" to 2,
            "Cluster_Bombs.Number_Of_Bomblets" to 3,
            "Cluster_Bombs.Delay_Before_Split" to 5,
            "Cluster_Bombs.Delay_Before_Detonation" to 8,
            "Cluster_Bombs.Speed_Of_Bomblets" to 4,
        )
    val grenade = server.entity(at, Item::class.java)
    effects.thrown(w, shooter.player, grenade.cast())
    server.tick(5)
    assertFalse(grenade.valid)
    assertEquals(3, server.alive<Item>().size)
    assertEquals(Int.MAX_VALUE, server.alive<Item>()[0].state["pickupDelay"])
    server.tick(5)
    assertEquals(9, server.alive<Item>().size)
    server.tick(7)
    assertEquals(0, explosions.size)
    server.tick()
    assertEquals(9, explosions.size)
    assertEquals(0, server.alive<Item>().size)
    server.tick(2)
    assertEquals(0, server.pendingTasks)
  }

  @Test
  fun `grenades explode where they lie and lightning follows grenade detonation`() = run {
    val w =
        gun(
            "Shooting.Projectile_Type" to "grenade",
            "Explosions.Enable" to true,
            "Explosions.Explosion_Delay" to 6,
            "Lightning.Enable" to true,
            "Lightning.No_Damage" to true,
        )
    val grenade = server.entity(at, Item::class.java)
    effects.thrown(w, shooter.player, grenade.cast())
    grenade.location = server.at(9.0, 64.0, 9.0)
    server.tick(6)
    assertFalse(grenade.valid)
    assertEquals(server.at(9.0, 64.0, 9.0), explosions.single().location)
    assertEquals(1, server.world.called("strikeLightningEffect").size)
    assertEquals(0, server.world.called("strikeLightning").size)
  }

  @Test
  fun `flares call repeated grid airstrikes whose blocks explode on landing or timeout`() = run {
    val w =
        gun(
            "Shooting.Projectile_Type" to "flare",
            "Explosions.Enable" to true,
            "Airstrikes.Flare_Activation_Delay" to 4,
            "Airstrikes.Message_Call_Airstrike" to "&eincoming <shooter>",
            "Airstrikes.Block_Type" to "46",
            "Airstrikes.Area" to 3,
            "Airstrikes.Distance_Between_Bombs" to 1,
            "Airstrikes.Height_Dropped" to 60,
            "Airstrikes.Multiple_Strikes.Enable" to true,
            "Airstrikes.Multiple_Strikes.Number_Of_Strikes" to 2,
            "Airstrikes.Multiple_Strikes.Delay_Between_Strikes" to 10,
        )
    val flare = server.entity(at, Item::class.java)
    effects.thrown(w, shooter.player, flare.cast())
    server.tick(3)
    assertTrue(server.alive<FallingBlock>().isEmpty())
    server.tick()
    assertFalse(flare.valid)
    assertEquals(listOf("§eincoming Alice"), shooter.messages)
    val first = server.alive<FallingBlock>()
    assertEquals(
        listOf(3.0, 5.0, 7.0).flatMap { x -> listOf(3.0, 5.0, 7.0).map { z -> x to z } },
        first.map { it.location.x to it.location.z },
    )
    assertEquals(setOf(124.0), first.map { it.location.y }.toSet())
    server.tick(10)
    assertEquals(18, server.alive<FallingBlock>().size)
    first[0].state["onGround"] = true
    server.tick()
    assertFalse(first[0].valid)
    assertEquals(1, explosions.size)
    server.tick(220)
    assertEquals(18, explosions.size)
    assertTrue(server.alive<FallingBlock>().isEmpty())
    assertEquals(0, server.pendingTasks)
  }

  @Test
  fun `closing removes every live effect entity and forgets pending blasts`() = run {
    val w =
        gun(
            "Explosions.Enable" to true,
            "Shrapnel.Enable" to true,
            "Shrapnel.Block_Type" to "51",
            "Shrapnel.Amount" to 2,
            "Cluster_Bombs.Enable" to true,
            "Cluster_Bombs.Bomblet_Type" to "159",
            "Cluster_Bombs.Delay_Before_Split" to 5,
            "Spawn_Entity_On_Hit.Enable" to true,
            "Spawn_Entity_On_Hit.Chance" to 100,
            "Spawn_Entity_On_Hit.EntityType_Baby_Explode_Amount" to "ZOMBIE-true-false-2",
        )
    effects.impact(w, shooter.player, at)
    effects.planHit(w, shooter.player, victim.player, at).apply()
    val tnt = explosions.single()
    val live = server.entities.filter { it.valid && it.proxy !is Player }
    assertEquals(6, live.size)
    effects.close()
    assertTrue(live.none { it.valid })
    val hit = blast(tnt, victim.player).also(effects::damage)
    assertEquals(8.0, hit.damage)
  }

  @Test
  fun `blast damage scales messages and ignites only after the event is accepted`() = run {
    val w =
        gun(
            "Explosions.Enable" to true,
            "Explosions.Damage_Multiplier" to 50,
            "Explosions.Ignite_Victims" to 40,
            "Explosions.Knockback" to 5,
            "Explosions.Message_Shooter" to "&ahit <victim>",
            "Explosions.Message_Victim" to "&cby <shooter>",
            "Explosions.Explosion_No_Grief" to true,
            "Explosions.Enable_Owner_Immunity" to true,
            "Custom_Death_Message.Normal" to "&7<shooter> blew up <victim>",
        )
    effects.impact(w, shooter.player, at)
    val tnt = explosions.single()
    val refused = blast(tnt, victim.player).also(effects::damage)
    assertEquals(4.0, refused.damage)
    refused.isCancelled = true
    effects.appliedBlast(refused)
    assertTrue(victim.messages.isEmpty())
    blast(tnt, victim.player).also(effects::damage).also(effects::appliedBlast)
    assertEquals(listOf("§cby Alice"), victim.messages)
    assertEquals(listOf("§ahit Bob"), shooter.messages)
    assertEquals(40, victim.entity.state["fireTicks"])
    assertTrue(blast(tnt, shooter.player).also(effects::damage).isCancelled)
    val scenery = server.entity(at, ItemFrame::class.java)
    assertTrue(blast(tnt, scenery.cast()).also(effects::damage).isCancelled)
    val explode =
        EntityExplodeEvent(
            tnt.cast(),
            at,
            mutableListOf(server.block(5, 64, 5).cast()),
            1f,
            ExplosionResult.DESTROY,
        )
    effects.explosion(explode)
    assertTrue(explode.blockList().isEmpty())
    val death = death(victim)
    effects.death(death)
    assertEquals("§7Alice blew up Bob", legacyText.serialize(death.deathMessage()!!))
    server.tick(1)
    assertEquals(.5, (victim.entity.state["velocity"] as Vector).length(), 1e-6)
    // A survivor's credit lapses a tick after the hit.
    blast(tnt, victim.player).also(effects::damage).also(effects::appliedBlast)
    server.tick(1)
    val later = death(victim).also(effects::death)
    assertEquals("died", legacyText.serialize(later.deathMessage()!!))
  }

  private fun death(who: FakePlayer) =
      PlayerDeathEvent(
          who.player,
          damageSource,
          mutableListOf<ItemStack>(FakeItemStack(Material.APPLE)),
          5,
          Component.text("died"),
          false,
      )

  @Test
  fun `summoned mobs lose drops and die on time`() = run {
    val w =
        gun(
            "Spawn_Entity_On_Hit.Enable" to true,
            "Spawn_Entity_On_Hit.Chance" to 100,
            "Spawn_Entity_On_Hit.EntityType_Baby_Explode_Amount" to "ZOMBIE-true-false-2,BAD-x",
            "Spawn_Entity_On_Hit.Mob_Name" to "&aFriend",
            "Spawn_Entity_On_Hit.Entity_Disable_Drops" to true,
            "Spawn_Entity_On_Hit.Timed_Death" to 30,
        )
    effects.planHit(w, shooter.player, victim.player, at).apply()
    val mobs = server.alive<Zombie>()
    assertEquals(2, mobs.size)
    assertEquals(1, mobs[0].called("setBaby").size)
    assertEquals("§aFriend", legacyText.serialize(mobs[0].state["customName"] as Component))
    val event =
        EntityDeathEvent(
            mobs[0].cast(),
            damageSource,
            mutableListOf<ItemStack>(FakeItemStack(Material.APPLE)),
            5,
        )
    effects.death(event)
    assertTrue(event.drops.isEmpty())
    assertEquals(0, event.droppedExp)
    server.tick(29)
    assertNull(mobs[1].state["health"])
    server.tick()
    assertEquals(0.0, mobs[1].state["health"])
  }

  @Test
  fun `hits announce headshot backstab and hit events in order`() = run {
    val sections = listOf("Headshot", "Backstab", "Critical_Hits", "Hit_Events")
    val w =
        gun(
            "Critical_Hits.Chance" to 100,
            "Shooting.Projectile_Damage" to 3,
            "Headshot.Bonus_Damage" to 4,
            "Potion_Effects.Activation" to "head,hit",
            "Potion_Effects.Potion_Effect_Victim" to "SLOW-20-2",
            *sections.map { "$it.Enable" to true }.toTypedArray(),
            *sections.map { "$it.Message_Shooter" to "$it <victim>" }.toTypedArray(),
        )
    victim.entity.location = server.at(5.0, 64.0, 0.0).setDirection(Vector(1.0, 0.0, 0.0))
    val hit = effects.planHit(w, shooter.player, victim.player, at, headshot = true)
    assertEquals(7.0, hit.damage)
    assertTrue(shooter.messages.isEmpty(), "planning has no side effects")
    hit.apply()
    assertEquals(sections.map { "$it Bob" }, shooter.messages)
    val potions = victim.entity.called("addPotionEffect").map { it.single() as PotionEffect }
    assertEquals(listOf(20 to 1, 20 to 1), potions.map { it.duration to it.amplifier })
    shooter.messages.clear()
    effects.planHit(w, shooter.player, victim.player, at, headshot = true, melee = true).apply()
    assertEquals(sections.drop(1).map { "$it Bob" }, shooter.messages)
  }

  @Test
  fun `shooting and reloading play sounds particles potions and commands`() = run {
    val w =
        gun(
            "Shooting.Sounds_Shoot" to "CLICK-1-1-0,FIZZ-0.5-2-3,NOPE-1-1-0",
            "Particles.Enable" to true,
            "Particles.Particle_Player_Shoot" to "smoke,flames,block_break-46",
            "Potion_Effects.Activation" to "shoot, reload",
            "Potion_Effects.Potion_Effect_Shooter" to "SPEED-30-1",
            "Extras.Run_Command" to listOf("spin <shooter>", "@say <shooter>"),
        )
    effects.shoot(w, shooter.player)
    assertEquals(listOf("ui.button.click"), fixture.sounds())
    server.tick(3)
    assertEquals(listOf("ui.button.click", "block.fire.extinguish"), fixture.sounds())
    assertEquals(listOf<Any?>(.5f, 2f), server.world.called("playSound")[1].drop(2))
    assertEquals(
        listOf(Particle.SMOKE, Particle.FLAME, Particle.BLOCK),
        server.world.called("spawnParticle").map { it[0] },
    )
    assertEquals(listOf(listOf<Any?>("spin Alice")), shooter.entity.called("performCommand"))
    assertEquals("say Alice", server.server.called("dispatchCommand").single()[1])
    effects.reload(w, shooter.player)
    assertEquals(2, shooter.entity.called("addPotionEffect").size)
  }

  @Test
  fun `fireworks burst at once never hurt and vanish after two ticks`() = run {
    val w =
        gun(
            "Backstab.Enable" to true,
            "Fireworks.Enable" to true,
            "Fireworks.Firework_Backstab" to "BALL-true-false-255-0-0,BALL-true",
        )
    victim.entity.location = server.at(5.0, 64.0, 0.0).setDirection(Vector(1.0, 0.0, 0.0))
    effects.planHit(w, shooter.player, victim.player, at).apply()
    val rocket = server.alive<Firework>().single()
    assertEquals(1, rocket.called("detonate").size)
    assertTrue(blast(rocket, victim.player).also(effects::damage).isCancelled)
    server.tick(2)
    assertFalse(rocket.valid)
  }
}
