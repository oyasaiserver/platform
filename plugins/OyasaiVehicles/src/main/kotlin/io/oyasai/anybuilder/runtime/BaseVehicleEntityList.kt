package io.oyasai.anybuilder.runtime

import io.oyasai.toolbox.Tools
import java.io.File
import java.util.*
import org.bukkit.Bukkit
import org.bukkit.boss.BossBar
import org.bukkit.entity.Player

abstract class BaseVehicleEntityList<T : VehicleEntityData> {
  protected abstract val cache: MutableSet<T>

  // 車体と座席の構成は生成時に確定し、撤去時まで変わらない。
  private val byStand = mutableMapOf<UUID, T>()
  private val seats = mutableMapOf<UUID, Int>()

  fun addEntity(data: T) {
    if (!cache.add(data)) return
    for (stand in data.bodyArmorStands) byStand[stand.uniqueId] = data
    for ((index, stand) in data.seatArmorStands.keys) {
      byStand[stand.uniqueId] = data
      seats[stand.uniqueId] = index
    }
    data.displayAnchor?.let { byStand[it.uniqueId] = data }
    for ((hitbox, mount) in data.seatMountByHitbox) {
      byStand[hitbox] = data
      seats[mount.uniqueId]?.let { seats[hitbox] = it }
    }
    data.displayList.forEach { EntityRuntime.displayEntityIds.add(it.entityId) }
  }

  fun removeEntity(data: T) {
    if (!cache.remove(data)) return
    for (stand in data.bodyArmorStands) byStand.remove(stand.uniqueId)
    for ((_, stand) in data.seatArmorStands.keys) {
      byStand.remove(stand.uniqueId)
      seats.remove(stand.uniqueId)
    }
    data.displayAnchor?.let { byStand.remove(it.uniqueId) }
    for (hitbox in data.seatMountByHitbox.keys) {
      byStand.remove(hitbox)
      seats.remove(hitbox)
    }
    data.displayList.forEach { EntityRuntime.displayEntityIds.remove(it.entityId) }
  }

  fun checkArmorStandUUID(uuid: UUID): Boolean = uuid in byStand

  fun checkDrivingSeat(uuid: UUID): T? = if (seats[uuid] == 0) byStand[uuid] else null

  fun checkSeatArmorStand(uuid: UUID): Boolean = uuid in seats

  fun resolveSeatEntity(uuid: UUID): org.bukkit.entity.Entity? {
    val data = byStand[uuid] ?: return null
    return data.seatMountByHitbox[uuid]
        ?: data.seatArmorStands.keys.firstOrNull { it.second.uniqueId == uuid }?.second
  }

  fun getData(uuid: UUID): T? = byStand[uuid]

  fun allExit() {
    cache
        .filter { !it.exit }
        .forEach { data ->
          data.exit = true
          data.exitTask()
        }
  }

  fun breakUserVehicles(userUuid: UUID): Int {
    var count = 0
    cache
        .filter { it.summoner?.uniqueId == userUuid && !it.exit }
        .forEach { data ->
          data.exit = true
          data.exitTask()
          count++
        }
    return count
  }

  fun countOwnedVehicles(uuid: UUID): Int = cache.count { !it.exit && it.owner == uuid }

  fun getControlPlayer(data: T): Player? {
    val driverSeat = data.seatArmorStands.keys.firstOrNull { it.first == 0 }?.second ?: return null
    return driverSeat.passengers.firstOrNull { it is Player } as? Player
  }

  fun updateBarPlayer(player: Player?, bossBar: BossBar) {
    if (player != null) {
      if (!bossBar.players.contains(player)) {
        bossBar.addPlayer(player)
      }
    } else {
      bossBar.removeAll()
    }
  }
}

abstract class BaseVehicleCache<T : VehicleBaseData>(
    private val folderName: String,
    private val logPrefix: String,
) {
  protected val cache: SortedMap<String, T> = TreeMap()

  protected abstract fun createBaseData(name: String): T

  fun reloadCache() {
    Bukkit.getLogger().info("[$logPrefix] Load ${folderName}...")
    val plugin = requireNotNull(Tools.pl) { "Plugin is not initialized" }
    Thread(
            {
              val loadedCache: SortedMap<String, T> = TreeMap()
              val dir = File(plugin.dataFolder, folderName)
              if (dir.isDirectory) {
                dir.listFiles()
                    ?.filter { it.isDirectory }
                    ?.forEach { file ->
                      val data = createBaseData(file.name)
                      if (!data.isEmpty()) loadedCache[file.name] = data
                    }
              }
              Bukkit.getScheduler()
                  .runTask(
                      plugin,
                      Runnable {
                        cache.clear()
                        cache.putAll(loadedCache)
                        Bukkit.getLogger().info("[$logPrefix] Load $folderName completion!")
                      },
                  )
            },
            "$logPrefix-reloadCache",
        )
        .start()
  }

  fun getBaseData(name: String): T? = cache[name]

  fun delBaseData(name: String): Boolean = cache.remove(name) != null

  fun addBaseData(baseData: T) {
    cache[baseData.name] = baseData
  }

  fun getNameList(): List<String> = cache.keys.toList()
}
