package io.oyasai.anybuilder.aircraftbuilder

import io.oyasai.anybuilder.aircraftbuilder.model.AircraftBuilderBaseData
import io.oyasai.anybuilder.aircraftbuilder.model.AircraftBuilderEntityData
import io.oyasai.anybuilder.aircraftbuilder.model.AircraftBuilderEntityList
import io.oyasai.anybuilder.common.spawn.BuilderSpawnSupport
import io.oyasai.anybuilder.runtime.ArmorStandSpawner
import io.oyasai.getEntityLimitByPermission
import java.util.*
import org.bukkit.Location
import org.bukkit.entity.BlockDisplay
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.util.Vector

object AircraftBuilderSpawn {
  private val oldSpawnCarData: MutableMap<UUID, AircraftBuilderEntityData> = LinkedHashMap()

  fun spawn(
      loc: Location,
      item: ItemStack,
      owner: Player?,
      spawnPlayer: Player?,
      data: AircraftBuilderBaseData,
      yaw: Float = loc.yaw,
  ): Boolean {
    val limitSender = spawnPlayer ?: owner ?: return false
    val entityLimit = limitSender.getEntityLimitByPermission()
    if (data.totalEntity() > entityLimit && !(spawnPlayer?.isOp ?: false)) {
      limitSender.sendMessage(
          "[AircraftBuilder] エンティティ数が${entityLimit}を超えています (${data.totalEntity()})"
      )
      return false
    } else {
      BuilderSpawnSupport.beginTrialSpawn(owner, spawnPlayer, oldSpawnCarData)

      val seatList = data.config.getSeatList()
      val finalSeatList = if (seatList.isEmpty()) listOf(0 to Vector(0.0, 0.0, 0.0)) else seatList
      val spawnedSeats = BuilderSpawnSupport.spawnSeat(loc, finalSeatList, yaw, indexedName = false)
      val bodyArmorStandList =
          BuilderSpawnSupport.spawnBodyArmorStands(
              loc,
              0,
              yaw,
              createFirst = { ArmorStandSpawner.spawn(loc, 0.6, 1.2) },
          )
      val displayAnchor = BuilderSpawnSupport.spawnDisplayAnchor(loc, yaw)

      val fixWidth = data.config.getBodySize() / (data.boxSize.maxX.takeIf { it > 0.0 } ?: 1.0)
      val maxExtent = maxOf(data.boxSize.maxX, data.boxSize.maxY, data.boxSize.maxZ, 1.0) * fixWidth
      val cullWidth = (maxExtent * 2.0 + 1.0).toFloat()
      val cullHeight = (maxExtent + 2.0).toFloat()
      val blockDisplayMap = LinkedHashMap<Pair<Int, Vector>, MutableSet<BlockDisplay>>()
      blockDisplayMap[Pair(0, Vector().zero())] =
          BuilderSpawnSupport.spawnBlockDisplay(
              loc,
              bodyArmorStandList,
              data.body,
              data.config.getBodySize(),
              data.boxSize,
              cullingWidth = cullWidth,
              cullingHeight = cullHeight,
          )

      val cEntity =
          AircraftBuilderEntityData(
              spawnedSeats.seatMounts,
              bodyArmorStandList,
              blockDisplayMap,
              AircraftBuilderItem.getACNormalVehicle(item.itemMeta),
              owner?.uniqueId,
              spawnPlayer,
              data,
              yaw,
              item,
              displayAnchorRef = displayAnchor,
              seatHitboxesRef = spawnedSeats.hitboxesBySeatUuid,
              seatMountByHitboxRef = spawnedSeats.seatMountByHitboxUuid,
          )
      AircraftBuilderEntityList.addEntity(cEntity)
      BuilderSpawnSupport.rememberTrialSpawn(owner, spawnPlayer, oldSpawnCarData, cEntity)
      return true
    }
  }
}
