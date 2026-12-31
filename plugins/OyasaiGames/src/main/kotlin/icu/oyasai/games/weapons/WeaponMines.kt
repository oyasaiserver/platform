package icu.oyasai.games.weapons

import java.util.UUID
import org.bukkit.Bukkit
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Minecart
import org.bukkit.entity.Vehicle
import org.bukkit.persistence.PersistentDataType

internal fun WeaponDevices.poll() {
  if (!open) return
  // ponytail: scans loaded minecarts; index by chunk if deployed mine counts become large.
  Bukkit.getWorlds().forEach { world ->
    world.getEntitiesByClass(Minecart::class.java).forEach { cart ->
      val w =
          cart.persistentDataContainer.get(deviceKey, PersistentDataType.STRING)?.let {
            catalog.definitions[it.lowercase()]
          } ?: return@forEach
      val owner =
          cart.persistentDataContainer.get(ownerKey, PersistentDataType.STRING)?.let {
            UUID.fromString(it)
          } ?: return@forEach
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
