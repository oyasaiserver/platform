package icu.oyasai.games.weapons

import java.util.UUID
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.block.Block
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Minecart
import org.bukkit.entity.Vehicle
import org.bukkit.event.entity.EntityPlaceEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType

internal fun WeaponDevices.poll() {
  if (!open) return
  // ponytail: scans loaded minecarts; index by chunk if deployed mine counts become large.
  Bukkit.getWorlds().forEach { world ->
    world.getEntitiesByClass(Minecart::class.java).forEach { cart ->
      val (w, owner) = mine(cart) ?: return@forEach
      val victim =
          cart.getNearbyEntities(0.6, 0.8, 0.6).filterIsInstance<LivingEntity>().firstOrNull {
            it.uniqueId != owner
          }
      if (victim != null && trigger(w, owner, cart.location, victim)) removeMine(cart)
    }
  }
  schedule(2) { poll() }
}

internal fun WeaponDevices.removeMine(cart: Vehicle) {
  cart.passengers.forEach { it.remove() }
  cart.remove()
}

internal fun WeaponDevices.placeMine(
    event: PlayerInteractEvent,
    block: Block,
    item: ItemStack,
    w: WeaponDefinition,
    info: DeviceInfo,
) {
  val player = event.player
  event.isCancelled = true
  val location = block.getRelative(event.blockFace).location.add(0.5, 0.1, 0.5)
  val cart = location.world.spawn(location, Minecart::class.java)
  // Region plugins receive the same cancellable placement hook as ordinary minecarts.
  val place = EntityPlaceEvent(cart, player, block, event.blockFace, EquipmentSlot.HAND)
  Bukkit.getPluginManager().callEvent(place)
  if (place.isCancelled) {
    cart.remove()
    return
  }
  mark(cart, w, player)
  val fuse =
      location.world.dropItem(
          location,
          ItemStack(WeaponMaterials.resolve(info.before) ?: Material.TNT),
      )
  fuse.pickupDelay = Int.MAX_VALUE
  fuse.isUnlimitedLifetime = true
  fuse.isPersistent = true
  fuse.isInvulnerable = true
  cart.addPassenger(fuse)
  event.isCancelled = true
  deployed(w, player, item)
}

/** The weapon and owner stored on a deployed mine, or null for any other vehicle. */
internal fun WeaponDevices.mine(vehicle: Vehicle): Pair<WeaponDefinition, UUID>? {
  val w =
      vehicle.persistentDataContainer.get(deviceKey, PersistentDataType.STRING)?.let {
        catalog.definitions[it.lowercase()]
      } ?: return null
  val owner =
      vehicle.persistentDataContainer.get(ownerKey, PersistentDataType.STRING)?.let {
        UUID.fromString(it)
      } ?: return null
  return w to owner
}
