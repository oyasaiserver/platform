package icu.oyasai.games.weapons

import icu.oyasai.games.weapons.WeaponDevices.Remote
import io.papermc.paper.datacomponent.item.ResolvableProfile
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.persistence.PersistentDataType

internal fun WeaponDevices.isRemote(r: Remote): Boolean {
  val skull = r.location.block.state as? org.bukkit.block.Skull ?: return false
  return skull.persistentDataContainer.get(deviceKey, PersistentDataType.STRING) == r.weapon &&
      skull.persistentDataContainer.get(ownerKey, PersistentDataType.STRING) ==
          r.owner.toString() &&
      skull.persistentDataContainer.get(remoteKey, PersistentDataType.STRING) == r.nonce
}

internal fun WeaponDevices.triggeredHead(w: WeaponDefinition, r: Remote) {
  val skull = r.location.block.state as? org.bukkit.block.Skull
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
