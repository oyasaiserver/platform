package icu.oyasai.games.weapons

import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.entity.Projectile
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.inventory.meta.Damageable

internal fun WeaponDevices.blockWithShield(event: EntityDamageByEntityEvent) {
  if (disabled(event.entity.world)) return
  val player = event.entity as? Player ?: return
  val item = player.inventory.itemInMainHand
  val w = catalog.identify(item) ?: return
  if (!w.b("Riot_Shield.Enable")) return
  if (
      event.cause !in
          setOf(
              EntityDamageEvent.DamageCause.ENTITY_ATTACK,
              EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK,
              EntityDamageEvent.DamageCause.PROJECTILE,
          )
  )
      return
  val projectile = event.damager is Projectile
  if (!projectile && event.damager !is LivingEntity) return
  val direction = player.location.direction
  val attack = event.damager.location.toVector().subtract(player.location.toVector())
  if (!DeviceInfo.blocksFromFront(direction.x, direction.z, attack.x, attack.z)) return
  event.isCancelled = true
  effects.sounds(w.s("Riot_Shield.Sounds_Blocked"), player.location)
  val meta = item.itemMeta as? Damageable ?: return
  meta.damage += (w.d("Riot_Shield.Durability_Loss_Per_Hit")).toInt()
  if (meta.damage >= item.type.maxDurability) {
    item.amount -= 1
    effects.sounds(w.s("Riot_Shield.Sounds_Break"), player.location)
  } else item.itemMeta = meta
  player.inventory.setItemInMainHand(item)
}
