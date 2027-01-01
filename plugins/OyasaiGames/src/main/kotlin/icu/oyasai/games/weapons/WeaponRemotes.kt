package icu.oyasai.games.weapons

import icu.oyasai.games.weapons.WeaponDevices.Remote
import io.papermc.paper.datacomponent.item.ResolvableProfile
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.Material
import org.bukkit.block.Skull
import org.bukkit.entity.Player
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.persistence.PersistentDataType

private fun WeaponDevices.isRemote(r: Remote): Boolean {
  val skull = r.location.block.state as? Skull ?: return false
  return skull.persistentDataContainer.get(deviceKey, PersistentDataType.STRING) == r.weapon &&
      skull.persistentDataContainer.get(ownerKey, PersistentDataType.STRING) ==
          r.owner.toString() &&
      skull.persistentDataContainer.get(remoteKey, PersistentDataType.STRING) == r.nonce
}

private fun WeaponDevices.triggeredHead(w: WeaponDefinition, r: Remote) {
  val skull = r.location.block.state as? Skull
  if (skull != null) {
    val offline = Bukkit.getOfflinePlayer(info(w).after)
    skull.setProfile(
        ResolvableProfile.resolvableProfile(Bukkit.createProfile(offline.uniqueId, offline.name))
    )
    skull.persistentDataContainer.set(deviceKey, PersistentDataType.STRING, w.id)
    skull.update()
  }
  schedule(w.i("Explosions.Explosion_Delay").toLong()) {
    if (isRemote(r)) r.location.block.type = Material.AIR
  }
}

internal fun WeaponDevices.placeRemote(event: BlockPlaceEvent, w: WeaponDefinition) {
  val info = info(w)
  val owner = event.player.uniqueId
  val key = owner to w.id
  val active =
      remotes.count { it.owner == owner && it.weapon == w.id } +
          dormant.count { it["owner"] == owner.toString() && it["weapon"] == w.id }
  if (!DeviceInfo.canDeploy(active, pendingRemote[key] ?: 0, info.limit)) {
    event.isCancelled = true
    return
  }
  pendingRemote[key] = (pendingRemote[key] ?: 0) + 1
  val controller = event.itemInHand.clone().apply { amount = 1 }
  // Keep journal creation after all protection listeners have accepted this block.
  schedule(1) {
    pendingRemote[key] = (pendingRemote[key] ?: 1) - 1
    if (!event.isCancelled && event.block.type == w.material) {
      event.block.type = Material.PLAYER_HEAD
      val remote = Remote(w.id, owner, event.block.location)
      val skull = event.block.state as Skull
      skull.persistentDataContainer.set(deviceKey, PersistentDataType.STRING, w.id)
      skull.persistentDataContainer.set(ownerKey, PersistentDataType.STRING, owner.toString())
      skull.persistentDataContainer.set(remoteKey, PersistentDataType.STRING, remote.nonce)
      skull.update()
      remotes += remote
      save()
      if (!w.b("Extras.One_Time_Use") && event.player.gameMode != GameMode.CREATIVE) {
        event.player.inventory.addItem(controller).values.forEach {
          event.player.world.dropItemNaturally(event.player.location, it)
        }
      }
      effects.sounds(w.s("Explosive_Devices.Sounds_Deploy"), event.block.location)
    }
  }
}

internal fun WeaponDevices.detonateRemotes(player: Player, w: WeaponDefinition) {
  remotes
      .filter { it.owner == player.uniqueId && it.weapon == w.id }
      .toList()
      .forEach { r ->
        if (!isRemote(r)) remotes.remove(r)
        else if (trigger(w, r.owner, r.location)) {
          triggeredHead(w, r)
          remotes.remove(r)
        }
      }
  save()
}

/** Owners disarm their device; anyone else sets it off. */
internal fun WeaponDevices.breakRemote(event: BlockBreakEvent) {
  val r = remotes.firstOrNull { it.location == event.block.location } ?: return
  val w = catalog.definitions[r.weapon.lowercase()] ?: return
  if (!isRemote(r)) {
    remotes.remove(r)
    save()
    return
  }
  if (r.owner == event.player.uniqueId) {
    event.isDropItems = false
    schedule(1) {
      if (!event.isCancelled) {
        remotes.remove(r)
        save()
        event.player.sendMessage(color(w.s("Explosive_Devices.Message_Disarm")))
      }
    }
  } else {
    event.isCancelled = true
    if (trigger(w, r.owner, r.location, event.player)) {
      triggeredHead(w, r)
      remotes.remove(r)
      save()
    }
  }
}
