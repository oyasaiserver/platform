package io.oyasai.anybuilder.carbuilder2

import io.oyasai.anybuilder.carbuilder2.model.CarBuilder2BaseData
import io.oyasai.anybuilder.carbuilder2.model.CarBuilder2BaseDataType
import io.oyasai.anybuilder.carbuilder2.model.CarBuilder2EntityData
import io.oyasai.anybuilder.carbuilder2.model.CarBuilder2EntityList
import io.oyasai.anybuilder.carbuilder2.model.CarBuilder2EntityType
import io.oyasai.anybuilder.common.spawn.BuilderSpawnSupport
import io.oyasai.anybuilder.runtime.ArmorStandSpawner
import io.oyasai.getEntityLimitByPermission
import java.util.*
import kotlin.math.*
import org.bukkit.Location
import org.bukkit.entity.Display
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.util.Vector

object CarBuilder2Spawn {
  private val oldSpawnCarData: MutableMap<UUID, CarBuilder2EntityData> = mutableMapOf()

  fun spawn(
      loc: Location,
      item: ItemStack,
      owner: Player?,
      spawnPlayer: Player?,
      data: CarBuilder2BaseData,
      yaw: Float = loc.yaw,
  ): Boolean {
    val totalEntity = data.totalEntity()
    val limitSender = spawnPlayer ?: owner ?: return false
    val entityLimit = limitSender.getEntityLimitByPermission()
    if (totalEntity > entityLimit && !(spawnPlayer?.isOp ?: false)) {
      limitSender.sendMessage("[CarBuilder2] エンティティ数${entityLimit}を超えています ($totalEntity)")
      return false
    }

    val seatList = data.config.getSeatList()
    if (seatList.isEmpty()) {
      seatList[0] = Vector(0.0, 0.0, 0.0)
    }

    BuilderSpawnSupport.beginTrialSpawn(owner, spawnPlayer, oldSpawnCarData)

    val spawnedSeats =
        BuilderSpawnSupport.spawnSeat(
            loc,
            seatList.entries.map { it.key to it.value },
            yaw,
            indexedName = false,
        )

    val size = getCarSize(data)
    val x = size.x
    val y = size.y
    val maxSize = sqrt(x * x + size.z * size.z)
    val bodyArmorStandList =
        BuilderSpawnSupport.spawnBodyArmorStands(
            loc,
            0,
            yaw,
            createFirst = { ArmorStandSpawner.spawn(loc, x, y) },
        )
    val displayAnchor = BuilderSpawnSupport.spawnDisplayAnchor(loc, yaw)

    val (cullWidth, cullHeight) = computeCullingBounds(data)
    // Keep layout and axle geometry even when no display is needed.
    val displayMap =
        mutableMapOf<CarBuilder2EntityType, MutableMap<Pair<Int, Vector>, MutableSet<Display>>>()
    for (type in CarBuilder2EntityType.entries) {
      val offsets =
          if (type == CarBuilder2EntityType.Body) mapOf(0 to Vector())
          else data.config.getOffset(CarBuilder2BaseDataType.valueOf(type.name))
      displayMap[type] =
          offsets.entries.associateTo(linkedMapOf()) { (idx, vec) ->
            (idx to vec) to linkedSetOf<Display>()
          }
    }

    val meta = item.itemMeta
    val carMode = CarBuilder2Item.getCarMode(meta)

    val vehicle =
        when (carMode) {
          "Normal",
          "Normal_Race" ->
              CarBuilder2Item.getCarNormalVehicle(meta, maxSize, carMode == "Normal_Race")
          "Pro",
          "Pro+" -> CarBuilder2Item.getCarProVehicle(meta, maxSize, true, carMode == "Pro+")
          "Real" -> CarBuilder2Item.getCarRealVehicle(meta, maxSize)
          else -> return false
        }

    val cEntity =
        CarBuilder2EntityData(
            spawnedSeats.seatMounts,
            bodyArmorStandList,
            displayMap,
            vehicle,
            owner?.uniqueId,
            spawnPlayer,
            data,
            carMode == "Real",
            yaw,
            item,
            displayAnchorRef = displayAnchor,
            seatHitboxesRef = spawnedSeats.hitboxesBySeatUuid,
            seatMountByHitboxRef = spawnedSeats.seatMountByHitboxUuid,
            cullingWidth = cullWidth,
            cullingHeight = cullHeight,
        )

    CarBuilder2EntityList.addEntity(cEntity)
    BuilderSpawnSupport.rememberTrialSpawn(owner, spawnPlayer, oldSpawnCarData, cEntity)
    return true
  }
}
