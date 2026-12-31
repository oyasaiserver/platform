package icu.oyasai.games.weapons

import icu.oyasai.games.weapons.WeaponDevices.Bomb
import java.util.UUID
import org.bukkit.Bukkit
import org.bukkit.entity.Item
import org.bukkit.persistence.PersistentDataType

internal fun WeaponDevices.loadedBomb(id: UUID, state: Bomb): Item? {
  val existing = Bukkit.getEntity(id) as? Item
  if (existing != null) {
    state.location = existing.location.clone()
    return existing
  }
  state.location.chunk.load()
  return (Bukkit.getEntity(id) as? Item)?.takeIf {
    it.persistentDataContainer.get(deviceKey, PersistentDataType.STRING) == state.weapon
  }
}

internal fun WeaponDevices.removeBombs(owner: UUID? = null) {
  bombs
      .filterValues { owner == null || it.owner == owner }
      .toMap()
      .forEach { (id, state) ->
        loadedBomb(id, state)?.remove()
        bombs.remove(id)
      }
  Bukkit.getWorlds().forEach {
    it.getEntitiesByClass(Item::class.java)
        .filter { entity ->
          entity.persistentDataContainer.has(bombKey) &&
              (owner == null ||
                  entity.persistentDataContainer.get(ownerKey, PersistentDataType.STRING) ==
                      owner.toString())
        }
        .forEach { entity -> entity.remove() }
  }
}
