package io.oyasai.anybuilder.aircraftbuilder

import io.oyasai.anybuilder.aircraftbuilder.model.AircraftBuilderBaseData
import io.oyasai.anybuilder.aircraftbuilder.model.AircraftBuilderEntityData
import io.oyasai.anybuilder.aircraftbuilder.model.AircraftBuilderEntityList
import io.oyasai.anybuilder.carbuilder2.CarBuilder2Spawn
import io.oyasai.anybuilder.carbuilder2.pack.CarResourcePackManager
import io.oyasai.anybuilder.carbuilder2.pack.VanillaBlockTextures
import io.oyasai.anybuilder.carbuilder2.spawnPackItemDisplays
import io.oyasai.anybuilder.common.spawn.BuilderSpawnSupport
import io.oyasai.anybuilder.runtime.ArmorStandSpawner
import io.oyasai.getEntityLimitByPermission
import java.util.*
import org.bukkit.Location
import org.bukkit.block.data.BlockData
import org.bukkit.entity.BlockDisplay
import org.bukkit.entity.Display
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.util.Vector

object AircraftBuilderSpawn {
  private val oldSpawnCarData: MutableMap<UUID, AircraftBuilderEntityData> = LinkedHashMap()

  private fun filterBlocks(
      src: Map<Vector, Pair<BlockData, Vector>>,
      predicate: (BlockData) -> Boolean,
  ): MutableMap<Vector, Pair<BlockData, Vector>> {
    val out = LinkedHashMap<Vector, Pair<BlockData, Vector>>()
    for ((k, v) in src) {
      if (predicate(v.first)) out[k] = v
    }
    return out
  }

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

      val packSpec = CarResourcePackManager.getAircraftSpec(data.name)
      val displayMap = LinkedHashMap<Pair<Int, Vector>, MutableSet<Display>>()
      val packItemDisplays = LinkedHashSet<ItemDisplay>()
      val unbakedBlockDisplays = LinkedHashSet<BlockDisplay>()
      val initialFallbackBlockDisplays = LinkedHashSet<BlockDisplay>()

      if (packSpec == null) {
        val spawned =
            BuilderSpawnSupport.spawnBlockDisplay(
                loc,
                bodyArmorStandList,
                data.body,
                data.config.getBodySize(),
                data.boxSize,
                cullingWidth = cullWidth,
                cullingHeight = cullHeight,
            )
        for (bd in spawned) {
          if (VanillaBlockTextures.isSupported(bd.block.asString)) {
            initialFallbackBlockDisplays.add(bd)
          } else {
            unbakedBlockDisplays.add(bd)
          }
        }
        displayMap[Pair(0, Vector().zero())] = spawned.toMutableSet()
      } else {
        val bodySet = LinkedHashSet<Display>()
        val items =
            CarBuilder2Spawn.spawnPackItemDisplays(
                loc,
                packSpec.body,
                data.config.getBodySize(),
                data.boxSize,
                cullWidth,
                cullHeight,
                LinkedHashMap(),
            )
        packItemDisplays.addAll(items)
        bodySet.addAll(items)

        val unbaked = filterBlocks(data.body) { !VanillaBlockTextures.isSupported(it.asString) }
        if (unbaked.isNotEmpty()) {
          val specials =
              BuilderSpawnSupport.spawnBlockDisplay(
                  loc,
                  bodyArmorStandList,
                  unbaked,
                  data.config.getBodySize(),
                  data.boxSize,
                  cullingWidth = cullWidth,
                  cullingHeight = cullHeight,
                  visibleByDefault = true,
              )
          unbakedBlockDisplays.addAll(specials)
          bodySet.addAll(specials)
        }
        displayMap[Pair(0, Vector().zero())] = bodySet
      }

      val cEntity =
          AircraftBuilderEntityData(
              spawnedSeats.seatMounts,
              bodyArmorStandList,
              displayMap,
              AircraftBuilderItem.getACNormalVehicle(item.itemMeta),
              owner?.uniqueId,
              spawnPlayer,
              data,
              yaw,
              item,
              displayAnchorRef = displayAnchor,
              seatHitboxesRef = spawnedSeats.hitboxesBySeatUuid,
              seatMountByHitboxRef = spawnedSeats.seatMountByHitboxUuid,
              packSpec = packSpec,
              packItemDisplays = packItemDisplays,
              unbakedBlockDisplays = unbakedBlockDisplays,
              initialFallbackBlockDisplays = initialFallbackBlockDisplays,
              cullingWidth = cullWidth,
              cullingHeight = cullHeight,
          )
      AircraftBuilderEntityList.addEntity(cEntity)
      BuilderSpawnSupport.rememberTrialSpawn(owner, spawnPlayer, oldSpawnCarData, cEntity)
      return true
    }
  }
}
