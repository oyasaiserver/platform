package io.oyasai.milepoint

import io.oyasai.anybuilder.aircraftbuilder.AircraftBuilderGUI
import io.oyasai.anybuilder.carbuilder2.CarBuilder2GUI
import io.oyasai.anybuilder.carbuilder2.CarBuilder2SmokeGUI
import io.oyasai.race.TimeAttackCommand
import io.oyasai.toolbox.CustomYaml
import io.oyasai.toolbox.Tools
import java.util.*
import org.bukkit.Location
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.Entity
import org.bukkit.entity.EntityType
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.scheduler.BukkitRunnable

data class MileagePointData(
    val playerUUID: UUID,
    val file: CustomYaml,
    var mile: Int,
    var mileage: Double,
)

object MileagePoint : Listener {
  private const val FIRST_BONUS = 1000
  val dataList: MutableMap<UUID, MileagePointData> = LinkedHashMap()

  @EventHandler fun joinPlayer(event: PlayerJoinEvent) = loadPlayerData(event.player)

  @EventHandler fun quitPlayer(event: PlayerQuitEvent) = saveAndRemovePlayerData(event.player)

  private fun loadPlayerData(player: Player) {
    val uuid = player.uniqueId
    val plugin = requireNotNull(Tools.pl) { "Plugin is not initialized" }
    val file = CustomYaml("MileagePoint/${uuid}.yml", plugin)
    val point = file.getInt("NowPoint", 0)
    val mileage = file.getDouble("Mileage", 0.0)
    val firstBonus = file.getBoolean("FirstBonus", false)

    CarBuilder2SmokeGUI.joinPlayerColorList(file, uuid)
    dataList[uuid] = MileagePointData(uuid, file, point, mileage)

    if (!firstBonus) {
      changePoint(uuid, FIRST_BONUS)
      file.set("NowPoint", dataList.getValue(uuid).mile)
      file.set("FirstBonus", true)
      file.save()
    }
  }

  private fun saveAndRemovePlayerData(player: Player) {
    val uuid = player.uniqueId
    TimeAttackCommand.clearPlayerData(player)
    CarBuilder2GUI.clearPlayerState(uuid)
    AircraftBuilderGUI.clearPlayerState(uuid)
    dataList[uuid]?.let { data ->
      MileageTracker.settlePlayer(player)
      CarBuilder2SmokeGUI.quitPlayerColorList(uuid)
      data.file.set("NowPoint", data.mile)
      data.file.set("Mileage", data.mileage)
      data.file.save()
      dataList.remove(uuid)
    }
  }

  fun enableFix(playerList: MutableList<Player>) {
    playerList.filter { it.isOnline }.forEach { loadPlayerData(it) }
  }

  fun disableFix(playerList: MutableList<Player>) {
    playerList.forEach { saveAndRemovePlayerData(it) }
  }

  fun checkPoint(uuid: UUID, checkPoint: Int): Boolean =
      dataList[uuid]?.let { it.mile >= checkPoint } ?: false

  fun getUserPoint(uuid: UUID): Int = dataList[uuid]?.mile ?: -1

  fun payment(uuid: UUID, point: Int): Boolean {
    if (point < 0) return false
    if (!checkPoint(uuid, point)) return false
    dataList[uuid]?.let {
      it.mile -= point
      return true
    }
    return false
  }

  fun changePoint(uuid: UUID, point: Int): Int =
      dataList[uuid]?.let {
        it.mile += point
        it.mile
      } ?: -1
}

object MileageTracker {
  private const val MAX_DISTANCE_PER_TICK = 16.0
  private val oldVecMap: MutableMap<Entity, Location> = mutableMapOf()
  private val mileage: MutableMap<Entity, Double> = mutableMapOf()
  private val mileagePercentMap: MutableMap<Pair<Entity, Entity?>, Double> = mutableMapOf()

  data class VehicleData(
      val seats: MutableSet<Pair<Int, Entity>>,
      val addMileagePercent: Double,
  )

  private val activeVehicles: MutableMap<ArmorStand, VehicleData> = mutableMapOf()

  private var isTaskRunning = false

  private fun ensureTaskRunning() {
    if (isTaskRunning) return
    val plugin = requireNotNull(Tools.pl) { "Plugin is not initialized" }
    isTaskRunning = true
    object : BukkitRunnable() {
          override fun run() {
            if (activeVehicles.isEmpty()) {
              isTaskRunning = false
              this.cancel()
              return
            }

            val deadVehicles = mutableListOf<ArmorStand>()

            for ((mainArmorStand, data) in activeVehicles) {
              if (mainArmorStand.isDead) {
                data.seats.forEach { (_, seatArmorStand) ->
                  val pair =
                      mileagePercentMap.keys.firstOrNull {
                        it.first.uniqueId == seatArmorStand.uniqueId
                      }
                  pair?.second?.let { player -> vehicleExitTask(player, pair) }
                }
                deadVehicles.add(mainArmorStand)
                continue
              }

              val currentVec = mainArmorStand.location
              val playerList = mutableMapOf<Pair<Int, Entity>, Entity?>()

              for (seatArmorStands in data.seats) {
                val player =
                    seatArmorStands.second.passengers.firstOrNull { it.type == EntityType.PLAYER }
                playerList[seatArmorStands] = player
              }

              task(currentVec, playerList, data.addMileagePercent)
            }

            deadVehicles.forEach { activeVehicles.remove(it) }
          }
        }
        .runTaskTimer(plugin, 1L, 1L)
  }

  private fun task(
      newVec: Location,
      list: Map<Pair<Int, Entity>, Entity?>,
      addMileageP: Double,
  ) {
    for ((bodyArmorStands, player) in list) {
      if (player != null && player is Player) {
        val currentMileage = mileage.getOrDefault(player, 0.0)
        val lastVec = oldVecMap.getOrDefault(player, newVec)

        val distance = if (lastVec.world == newVec.world) lastVec.distance(newVec) else 0.0
        mileage[player] = currentMileage + if (distance <= MAX_DISTANCE_PER_TICK) distance else 0.0
        oldVecMap[player] = newVec

        if (mileagePercentMap.keys.none { it.second == player }) {
          val percent = if (bodyArmorStands.first == 0) 1.0 + addMileageP else addMileageP
          mileagePercentMap[Pair(bodyArmorStands.second, player)] = percent
        }
      } else {
        val pair =
            mileagePercentMap.keys.find { it.first.uniqueId == bodyArmorStands.second.uniqueId }
        if (pair != null) {
          val exitedPlayer = pair.second
          if (exitedPlayer != null) {
            vehicleExitTask(exitedPlayer, pair)
          }
        }
      }
    }
  }

  private fun vehicleExitTask(player: Entity, pairKey: Pair<Entity, Entity?>) {
    val percent = mileagePercentMap.remove(pairKey) ?: return
    val mileage0 = mileage.remove(player) ?: return
    oldVecMap.remove(player)

    if (player is Player) {
      if (player.isOnline) {
        player.sendMessage(Tools.color("&9乗車距離&7: &b${mileage0.toInt()}m"))
      }

      val addMileagePoint = (mileage0 / 250.0 * percent).toInt()
      val data = MileagePoint.dataList[player.uniqueId]
      if (data != null) {
        if (addMileagePoint > 0) {
          data.mile += addMileagePoint
          if (player.isOnline) {
            player.sendMessage(
                Tools.color(
                    "&9獲得マイルPoint&7: &b${addMileagePoint}p &a/ &9現在のマイルPoint&7: &b${data.mile}p"
                )
            )
          }
        }
        data.mileage += mileage0
      }
      org.bukkit.Bukkit.getPluginManager()
          .callEvent(
              io.oyasai.vehicles.api.event.OyasaiVehiclesTelemetryEvent(
                  domain = "car",
                  action = "drive_end",
                  actorUuid = player.uniqueId,
                  actorName = player.name,
                  location = player.location,
                  numVal = mileage0,
                  payload = mapOf("mileagePoint" to addMileagePoint),
                  activityBit = 512,
              )
          )
    }
  }

  internal fun settlePlayer(player: Player) {
    mileagePercentMap.keys.filter { it.second == player }.forEach { vehicleExitTask(player, it) }
  }

  fun start(
      mainArmorStand: ArmorStand,
      seatArmorStand: MutableSet<Pair<Int, Entity>>,
      addMileagePercent: Double,
  ) {
    activeVehicles[mainArmorStand] = VehicleData(seatArmorStand, addMileagePercent)
    ensureTaskRunning()
  }

  fun removeSeat(mainArmorStand: ArmorStand, removeSeat: Pair<Int, Entity>) {
    activeVehicles[mainArmorStand]?.seats?.remove(removeSeat)
  }
}
