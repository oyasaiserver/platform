package icu.oyasai.games.weapons

import icu.oyasai.games.weapons.WeaponDevices.Bomb
import java.util.UUID
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.entity.Entity
import org.bukkit.entity.Item
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType

private fun WeaponDevices.loadedBomb(id: UUID, state: Bomb): Item? {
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

internal fun WeaponDevices.useItemBomb(
    player: Player,
    item: ItemStack,
    w: WeaponDefinition,
    info: DeviceInfo,
    detonate: Boolean,
) {
  bombs.entries.removeIf { (id, state) ->
    Bukkit.getEntity(id) == null &&
        state.location.world.isChunkLoaded(
            state.location.blockX shr 4,
            state.location.blockZ shr 4,
        )
  }
  val owned = bombs.filterValues { it.owner == player.uniqueId && it.weapon == w.id }.toMap()
  if (detonate) owned.forEach { (id, state) -> detonateBomb(id, state, player, w, info) }
  else if (DeviceInfo.canDeploy(owned.size, 0, info.limit)) throwBomb(player, item, w, info)
}

private fun WeaponDevices.detonateBomb(
    id: UUID,
    state: Bomb,
    player: Player,
    w: WeaponDefinition,
    info: DeviceInfo,
) {
  val bomb = loadedBomb(id, state)
  if (bomb == null) {
    bombs.remove(id)
    return
  }
  if (
      disabled(bomb.world) ||
          bomb.persistentDataContainer.get(bombKey, PersistentDataType.BYTE) != 1.toByte()
  )
      return
  bomb.persistentDataContainer.set(bombKey, PersistentDataType.BYTE, 2)
  bomb.itemStack = ItemStack(WeaponMaterials.resolve(info.after) ?: Material.RED_TERRACOTTA)
  trigger(w, player.uniqueId, bomb.location)
  schedule(w.i("Explosions.Explosion_Delay").toLong()) {
    loadedBomb(id, state)?.remove()
    bombs.remove(id)
  }
}

private fun WeaponDevices.throwBomb(
    player: Player,
    item: ItemStack,
    w: WeaponDefinition,
    info: DeviceInfo,
) {
  val bomb =
      player.world.dropItem(
          player.eyeLocation,
          ItemStack(WeaponMaterials.resolve(info.before) ?: Material.WHITE_TERRACOTTA),
      )
  bombs[bomb.uniqueId] = Bomb(w.id, player.uniqueId, bomb.location.clone())
  mark(bomb, w, player)
  bomb.persistentDataContainer.set(bombKey, PersistentDataType.BYTE, 1)
  bomb.persistentDataContainer.set(
      sessionKey,
      PersistentDataType.STRING,
      sessions.getOrPut(player.uniqueId) { UUID.randomUUID().toString() },
  )
  bomb.isPersistent = true
  bomb.isUnlimitedLifetime = true
  bomb.pickupDelay = Int.MAX_VALUE
  bomb.velocity =
      player.eyeLocation.direction.multiply(
          info.speed * plugin.config.getDouble("weapons.compatibility.projectile-speed-scale", 0.1)
      )
  deployed(w, player, item)
}

/** Discards bombs from an earlier session of their owner as their chunk comes back. */
internal fun WeaponDevices.removeStaleBombs(entities: List<Entity>) {
  entities
      .filter { entity ->
        val owner =
            entity.persistentDataContainer.get(ownerKey, PersistentDataType.STRING)?.let {
              UUID.fromString(it)
            }
        entity.persistentDataContainer.has(bombKey) &&
            (entity.persistentDataContainer.get(sessionKey, PersistentDataType.STRING) !=
                sessions[owner] || entity.uniqueId !in bombs)
      }
      .forEach { it.remove() }
}
