package icu.oyasai.games.weapons

import java.util.IdentityHashMap
import java.util.Locale
import java.util.UUID
import kotlin.math.max
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.NamespacedKey
import org.bukkit.Particle
import org.bukkit.entity.*
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockDamageEvent
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.entity.EntityExplodeEvent
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.entity.ProjectileHitEvent
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.player.*
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType

/** Only server ticks govern firing and reloading; wall-clock time never changes PvP rates. */
internal class WeaponCombat(
    internal val plugin: JavaPlugin,
    internal val catalog: WeaponCatalog,
    internal val effects: WeaponEffects,
    internal val schedule: (Long, () -> Unit) -> Unit,
) : Listener {
  internal data class Bullet(val weapon: WeaponDefinition, val player: Player, val born: Int)

  internal val bullets = mutableMapOf<UUID, Bullet>()
  internal val thrown = mutableListOf<Item>()
  internal val cooldown = mutableMapOf<String, Int>()
  internal val busy = mutableMapOf<UUID, Int>()
  internal val firingGeneration = mutableMapOf<UUID, Int>()
  internal val zoomed = mutableMapOf<UUID, Pair<PotionEffect?, PotionEffect?>>()
  internal val auto = mutableMapOf<String, Int>()
  internal val autoStarted = mutableSetOf<String>()
  private val inventoryDropping = mutableSetOf<UUID>()
  internal val leftAmmoKey = NamespacedKey(plugin, "weapon_left_ammo")
  private val attachmentKey = NamespacedKey(plugin, "weapon_attachment")
  internal val attachmentAmmoKey = NamespacedKey(plugin, "weapon_attachment_ammo")
  private val pendingDamage = mutableMapOf<UUID, WeaponHit>()
  private val pendingEvents = IdentityHashMap<EntityDamageByEntityEvent, WeaponHit>()

  internal fun weapon(player: Player): WeaponDefinition? {
    val item = player.inventory.itemInMainHand
    val main = catalog.identify(item) ?: return null
    val active = item.itemMeta.persistentDataContainer.get(attachmentKey, PersistentDataType.STRING)
    return if (active != null && main.s("Item_Information.Attachments.Info").equals(active, true))
        catalog.definitions[active.lowercase(Locale.ROOT)] ?: main
    else main
  }

  internal var generation = 0
  private var applyingDamage = false
  internal var closed = false
    private set

  internal fun now() = Bukkit.getCurrentTick()

  internal fun token(player: Player, w: WeaponDefinition, side: Boolean = false) =
      "${player.uniqueId}:${w.id}:${if (side) "left" else "right"}"

  @EventHandler(priority = EventPriority.HIGH)
  fun interact(event: PlayerInteractEvent) {
    if (
        closed ||
            event.hand != EquipmentSlot.HAND ||
            event.useItemInHand() == org.bukkit.event.Event.Result.DENY
    )
        return
    val player = event.player
    val main = catalog.identify(event.item) ?: return
    if (player.world.name in catalog.general.getStringList("Disabled_Worlds")) return
    val w = weapon(player) ?: return
    if (w.b("Explosive_Devices.Enable") || w.b("Riot_Shield.Enable")) return
    val right = event.action == Action.RIGHT_CLICK_AIR || event.action == Action.RIGHT_CLICK_BLOCK
    val left = event.action == Action.LEFT_CLICK_AIR || event.action == Action.LEFT_CLICK_BLOCK
    if (!right && !left) return
    if (right && w.b("Shooting.Cancel_Right_Click_Interactions")) {
      event.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY)
      event.setUseItemInHand(org.bukkit.event.Event.Result.DENY)
    }
    if (left && w.b("Shooting.Cancel_Left_Click_Block_Damage")) event.isCancelled = true
    if (w.b("Item_Information.Melee_Mode")) return
    val dual = w.b("Shooting.Dual_Wield")
    if (!dual && right != main.b("Shooting.Right_Click_To_Shoot")) {
      if (main.s("Item_Information.Attachments.Type").equals("main", true)) {
        toggleAttachment(player, main)
        return
      }
      if (w.b("Scope.Enable")) toggleScope(player, w)
      return
    }
    if (w.b("Fully_Automatic.Enable") && !w.b("Burstfire.Enable")) {
      val key = token(player, w, dual && left)
      val observed = WeaponObservedOverrides.forWeapon(w.id)
      auto[key] = now() + (observed?.inputHoldTicks ?: 5)
      if (autoStarted.add(key)) {
        val stamp = firingGeneration[player.uniqueId] ?: 0
        if (observed == null) automatic(player, w, dual && left, key, 0, stamp)
        else schedule(observed.firstShotDelay) { automatic(player, w, dual && left, key, 0, stamp) }
      }
    } else trigger(player, w, dual && left)
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  fun drop(event: PlayerDropItemEvent) {
    // Clicking outside an open inventory is a normal drop, not the Q reload gesture.
    if (
        event.player.uniqueId in inventoryDropping ||
            event.player.openInventory.type != org.bukkit.event.inventory.InventoryType.CRAFTING
    )
        return
    val main = catalog.identify(event.itemDrop.itemStack) ?: return
    val active =
        event.itemDrop.itemStack.itemMeta.persistentDataContainer.get(
            attachmentKey,
            PersistentDataType.STRING,
        )
    val w = if (active == null) main else catalog.definitions[active.lowercase(Locale.ROOT)] ?: main
    if (!w.b("Reload.Enable")) return
    event.isCancelled = true
    // Inventory restoration from a cancelled Q drop happens after the event returns.
    schedule(1) { if (!closed) reload(event.player, w) }
  }

  fun reload(player: Player) {
    weapon(player)?.let { reload(player, it) }
  }

  fun reload(player: Player, w: WeaponDefinition) = beginReload(player, w)

  internal fun damage(
      w: WeaponDefinition,
      player: Player,
      victim: LivingEntity,
      location: Location,
      flight: Int = 0,
      headshot: Boolean = false,
      melee: Boolean = false,
  ) {
    val originalPlan = effects.planHit(w, player, victim, location, flight, headshot, melee)
    val observed = WeaponObservedOverrides.forWeapon(w.id)
    val plan =
        if (observed != null && !melee) originalPlan.copy(damage = observed.projectileDamage)
        else originalPlan
    if (plan.damage <= 0) {
      // Zero-damage utility beams still need protection plugins to approve their hit effects.
      val check = createZeroDamageAttackCheck(player, victim)
      applyingDamage = true
      try {
        plugin.server.pluginManager.callEvent(check)
      } finally {
        applyingDamage = false
      }
      if (!check.isCancelled) plan.apply()
      return
    }
    val previousImmunity = victim.noDamageTicks
    val resetCooldown = w.b("Abilities.Reset_Hit_Cooldown")
    if (observed == null && resetCooldown) victim.noDamageTicks = 0
    var acceptedHit = false
    val accepted =
        WeaponHit(plan.damage) {
          acceptedHit = true
          plan.apply()
          if (w.b("Shooting.Projectile_Incendiary.Enable"))
              victim.fireTicks = w.i("Shooting.Projectile_Incendiary.Duration")
        }
    pendingDamage[victim.uniqueId] = accepted
    applyingDamage = true
    try {
      victim.damage(plan.damage, player)
    } finally {
      applyingDamage = false
      val pending = pendingDamage.remove(victim.uniqueId)
      if (observed != null) {
        victim.noDamageTicks =
            observed.immunityAfterHit(victim.noDamageTicks, resetCooldown, acceptedHit)
      } else if (pending != null) victim.noDamageTicks = previousImmunity
    }
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  fun projectileHit(event: ProjectileHitEvent) {
    val bullet = bullets.remove(event.entity.uniqueId) ?: return
    val victim = event.hitEntity as? LivingEntity
    event.hitEntity?.takeIf { it !is LivingEntity }?.let { hitMine(it, bullet.player) }
    val point = event.entity.location
    if (victim != null && victim != bullet.player) {
      damage(
          bullet.weapon,
          bullet.player,
          victim,
          point,
          now() - bullet.born,
          point.y >= victim.eyeLocation.y - .25,
      )
    }
    effects.impact(
        bullet.weapon,
        bullet.player,
        point,
        projectileImpactTriggers(bullet.weapon.s("Shooting.Projectile_Type"), victim != null),
        now() - bullet.born,
    )
    if (
        event.hitBlock != null &&
            bullet.weapon.b("Particles.Enable") &&
            bullet.weapon.b("Particles.Particle_Terrain")
    )
        point.world.spawnParticle(Particle.BLOCK, point, 20, event.hitBlock!!.blockData)
    event.isCancelled = true
    event.entity.remove()
  }

  @EventHandler(priority = EventPriority.LOWEST)
  fun projectileDamage(event: EntityDamageByEntityEvent) {
    if (bullets.containsKey(event.damager.uniqueId)) event.isCancelled = true
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  fun melee(event: EntityDamageByEntityEvent) {
    if (closed || applyingDamage || event.cause != EntityDamageEvent.DamageCause.ENTITY_ATTACK)
        return
    val player = event.damager as? Player ?: return
    val victim = event.entity as? LivingEntity ?: return
    val held = catalog.identify(player.inventory.itemInMainHand) ?: return
    val w =
        if (held.b("Item_Information.Melee_Mode")) held
        else
            catalog.definitions[
                    held.s("Item_Information.Melee_Attachment").lowercase(java.util.Locale.ROOT)]
                ?: return
    if (!w.b("Item_Information.Melee_Mode")) return
    val key = token(player, w)
    if (now() < (cooldown[key] ?: 0) || busy.containsKey(player.uniqueId) || !ready(player, w)) {
      event.isCancelled = true
      return
    }
    if (!consume(player, w, false)) {
      event.isCancelled = true
      return
    }
    cooldown[key] = now() + max(1, w.i("Shooting.Delay_Between_Shots"))
    effects.shoot(w, player)
    val plan = effects.planHit(w, player, victim, victim.location, melee = true)
    event.damage = plan.damage
    pendingEvents[event] =
        WeaponHit(plan.damage) {
          plan.apply()
          if (w.b("Abilities.Reset_Hit_Cooldown"))
              schedule(1) { if (victim.isValid) victim.noDamageTicks = 0 }
          effects.impact(w, player, victim.location)
        }
  }

  @EventHandler(priority = EventPriority.MONITOR)
  fun acceptedDamage(event: EntityDamageByEntityEvent) {
    val plan =
        pendingEvents.remove(event)
            ?: if (applyingDamage && event.damager is Player) pendingDamage[event.entity.uniqueId]
            else null
    if (!event.isCancelled && plan != null) {
      pendingDamage.remove(event.entity.uniqueId)
      plan.apply()
    }
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  fun fall(event: EntityDamageEvent) {
    val player = event.entity as? Player ?: return
    if (
        event.cause == EntityDamageEvent.DamageCause.FALL &&
            catalog.identify(player.inventory.itemInMainHand)?.b("Abilities.No_Fall_Damage") == true
    )
        event.isCancelled = true
  }

  @EventHandler
  fun egg(event: PlayerEggThrowEvent) {
    if (event.egg.persistentDataContainer.has(NamespacedKey(plugin, "weapon_projectile")))
        event.isHatching = false
  }

  @EventHandler(priority = EventPriority.LOWEST)
  fun explosion(event: EntityExplodeEvent) {
    if (bullets.containsKey(event.entity.uniqueId)) {
      event.isCancelled = true
      event.blockList().clear()
    }
  }

  private fun toggleAttachment(player: Player, main: WeaponDefinition) {
    val item = player.inventory.itemInMainHand
    val w = weapon(player) ?: return
    if (busy.containsKey(player.uniqueId) || now() < (cooldown[token(player, w)] ?: 0)) return
    val meta = item.itemMeta
    meta.persistentDataContainer.set(catalog.key, PersistentDataType.STRING, main.id)
    if (!meta.persistentDataContainer.has(catalog.ammoKey, PersistentDataType.INTEGER))
        meta.persistentDataContainer.set(
            catalog.ammoKey,
            PersistentDataType.INTEGER,
            rounds(item, main),
        )
    if (w.accessory) meta.persistentDataContainer.remove(attachmentKey)
    else
        meta.persistentDataContainer.set(
            attachmentKey,
            PersistentDataType.STRING,
            main.s("Item_Information.Attachments.Info"),
        )
    item.itemMeta = meta
    val next = weapon(player) ?: return
    unzoom(player)
    val delay = next.i("Item_Information.Attachments.Toggle_Delay")
    cooldown[token(player, main)] = now() + delay
    cooldown[token(player, next)] = now() + delay
    effects.sounds(next.s("Item_Information.Attachments.Sounds_Toggle"), player.location)
    if (next.b("Reload.Enable")) setRounds(item, next, rounds(item, next))
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  fun blockDamage(event: BlockDamageEvent) {
    if (catalog.identify(event.itemInHand)?.b("Shooting.Cancel_Left_Click_Block_Damage") == true)
        event.isCancelled = true
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  fun blockBreak(event: BlockBreakEvent) {
    if (
        catalog
            .identify(event.player.inventory.itemInMainHand)
            ?.b("Shooting.Cancel_Left_Click_Block_Damage") == true
    )
        event.isCancelled = true
  }

  @EventHandler(priority = EventPriority.HIGH)
  fun death(event: PlayerDeathEvent) {
    val keep = event.drops.filter { catalog.identify(it)?.b("Abilities.Death_No_Drop") == true }
    if (keep.isNotEmpty() && !event.keepInventory) {
      event.itemsToKeep.addAll(keep.map(ItemStack::clone))
      event.drops.removeAll(keep.toSet())
    }
    cancel(event.entity)
  }

  private fun toggleScope(player: Player, w: WeaponDefinition) {
    if (zoomed.containsKey(player.uniqueId)) unzoom(player)
    else {
      zoomed[player.uniqueId] =
          player.getPotionEffect(PotionEffectType.SLOWNESS) to
              player.getPotionEffect(PotionEffectType.NIGHT_VISION)
      player.addPotionEffect(
          PotionEffect(
              PotionEffectType.SLOWNESS,
              Int.MAX_VALUE,
              max(0, w.i("Scope.Zoom_Amount") - 1),
              false,
              false,
          )
      )
      if (w.b("Scope.Night_Vision"))
          player.addPotionEffect(
              PotionEffect(PotionEffectType.NIGHT_VISION, Int.MAX_VALUE, 0, false, false)
          )
      effects.sounds(w.s("Scope.Sounds_Toggle_Zoom"), player.location)
    }
  }

  internal fun unzoom(player: Player) {
    val previous = zoomed.remove(player.uniqueId) ?: return
    player.removePotionEffect(PotionEffectType.SLOWNESS)
    player.removePotionEffect(PotionEffectType.NIGHT_VISION)
    previous.first?.let { player.addPotionEffect(it) }
    previous.second?.let { player.addPotionEffect(it) }
  }

  internal fun cancelFiring(player: Player) {
    val id = player.uniqueId
    firingGeneration[id] = (firingGeneration[id] ?: 0) + 1
    val prefix = "$id:"
    auto.keys.removeAll { it.startsWith(prefix) }
    autoStarted.removeAll { it.startsWith(prefix) }
  }

  // Paper 26.3ではEntityDamageByEntityEventのDamageModifierなしコンストラクタが非推奨のため局所抑制
  @Suppress("DEPRECATION")
  private fun createZeroDamageAttackCheck(
      attacker: Entity,
      defender: Entity,
  ): EntityDamageByEntityEvent =
      EntityDamageByEntityEvent(
          attacker,
          defender,
          EntityDamageEvent.DamageCause.ENTITY_ATTACK,
          0.0,
      )

  private fun cancel(player: Player) {
    clearReloadMarks(player)
    cancelFiring(player)
    busy.remove(player.uniqueId)
    unzoom(player)
  }

  @EventHandler fun held(event: PlayerItemHeldEvent) = cancel(event.player)

  @EventHandler fun swap(event: PlayerSwapHandItemsEvent) = cancel(event.player)

  @EventHandler fun quit(event: PlayerQuitEvent) = cancel(event.player)

  @EventHandler
  fun inventory(event: InventoryClickEvent) {
    val player = event.whoClicked as? Player ?: return
    cancel(player)
    if (event.action.name.startsWith("DROP_")) {
      inventoryDropping.add(player.uniqueId)
      schedule(1) { inventoryDropping.remove(player.uniqueId) }
    }
  }

  fun close() {
    closed = true
    Bukkit.getOnlinePlayers().forEach {
      clearReloadMarks(it)
      unzoom(it)
    }
    bullets.keys.forEach { Bukkit.getEntity(it)?.remove() }
    thrown.forEach { if (it.isValid) it.remove() }
    bullets.clear()
    thrown.clear()
    busy.clear()
    firingGeneration.clear()
    auto.clear()
    autoStarted.clear()
    cooldown.clear()
  }
}
