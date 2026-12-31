package icu.oyasai.games.weapons

import java.util.UUID
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.entity.ItemFrame
import org.bukkit.entity.LivingEntity
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType

internal fun WeaponDevices.owned(item: ItemStack): UUID? =
    item.itemMeta?.persistentDataContainer?.get(ownerKey, PersistentDataType.STRING)?.let {
      runCatching { UUID.fromString(it) }.getOrNull()
    }

internal fun WeaponDevices.trap(
    item: ItemStack,
    location: Location,
    flag: Int,
    victim: LivingEntity? = null,
): Boolean {
  val w = catalog.identify(item) ?: return false
  if (!w.b("Explosive_Devices.Enable") || w.s("Explosive_Devices.Device_Type") != "trap")
      return false
  val owner = owned(item) ?: return false
  val info = info(w)
  if (!info.flags[flag] || victim?.uniqueId == owner || !trigger(w, owner, location, victim))
      return false
  if (!info.flags[3] && flag != 2) item.amount -= 1
  return true
}

internal fun WeaponDevices.canTriggerFrameTrap(frame: ItemFrame, item: ItemStack): Boolean {
  if (frame.isFixed) return false
  val trapOwner = owned(item)?.toString() ?: return false
  val frameOwner =
      frame.persistentDataContainer.keys
          .firstOrNull { it.key == "gakubuchi_owner" }
          ?.let { frame.persistentDataContainer.get(it, PersistentDataType.STRING) }
  return frameOwner == null || frameOwner == trapOwner
}

internal fun WeaponDevices.pressurePlate(block: org.bukkit.block.Block, victim: LivingEntity?) {
  block.world
      .getNearbyEntities(block.location, 4.0, 4.0, 4.0)
      .filterIsInstance<ItemFrame>()
      .forEach { frame ->
        val item = frame.item
        if (
            frame.location.distanceSquared(block.location) <= 16 &&
                canTriggerFrameTrap(frame, item) &&
                trap(item, block.location, 2, victim) &&
                !info(catalog.identify(item)!!).flags[3]
        ) {
          if (item.amount > 1) {
            item.amount -= 1
            frame.setItem(item)
          } else {
            frame.setItem(ItemStack(Material.AIR))
          }
        }
      }
}

internal fun WeaponDevices.armTrap(
    event: PlayerInteractEvent,
    item: ItemStack,
    w: WeaponDefinition,
) {
  val player = event.player
  val meta = item.itemMeta
  meta.persistentDataContainer.set(
      ownerKey,
      PersistentDataType.STRING,
      player.uniqueId.toString(),
  )
  item.itemMeta = meta
  player.inventory.setItemInMainHand(item)
  event.isCancelled = true
  effects.sounds(w.s("Explosive_Devices.Sounds_Deploy"), player.location)
}
