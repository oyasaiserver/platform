package io.oyasai.anybuilder.carbuilder2

import io.oyasai.anybuilder.carbuilder2.model.CarBuilder2BaseData
import io.oyasai.anybuilder.carbuilder2.model.CarBuilder2BaseDataType
import io.oyasai.anybuilder.carbuilder2.model.CarBuilder2EntityData
import io.oyasai.anybuilder.carbuilder2.model.CarBuilder2EntityList
import io.oyasai.anybuilder.carbuilder2.model.CarBuilder2EntityType
import io.oyasai.anybuilder.carbuilder2.pack.BakedCarSpec
import io.oyasai.anybuilder.carbuilder2.pack.CarPackLayer
import io.oyasai.anybuilder.carbuilder2.pack.CarResourcePackManager
import io.oyasai.anybuilder.carbuilder2.pack.VanillaBlockTextures
import io.oyasai.anybuilder.common.spawn.BuilderSpawnSupport
import io.oyasai.anybuilder.runtime.ArmorStandSpawner
import io.oyasai.getEntityLimitByPermission
import java.util.*
import kotlin.math.*
import org.bukkit.Location
import org.bukkit.block.data.BlockData
import org.bukkit.entity.BlockDisplay
import org.bukkit.entity.Display
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.util.Vector

object CarBuilder2Spawn {
  private val oldSpawnCarData: MutableMap<UUID, CarBuilder2EntityData> = mutableMapOf()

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
    val packSpec: BakedCarSpec? = CarResourcePackManager.getCarSpec(data.name)

    val displayMap =
        mutableMapOf<
            CarBuilder2EntityType,
            MutableMap<Pair<Int, Vector>, MutableSet<Display>>,
        >()
    val packItemDisplays = LinkedHashSet<ItemDisplay>()
    val packItemLayers = LinkedHashMap<ItemDisplay, CarPackLayer>()
    val unbakedBlockDisplays = LinkedHashSet<BlockDisplay>()
    val initialFallbackBlockDisplays = LinkedHashSet<BlockDisplay>()

    if (packSpec == null) {
      // Pure Stage 1+2 BlockDisplay spawning (pack disabled or car not yet baked).
      // Still partition supported vs unsupported blocks so already-spawned cars can live-upgrade
      // to ItemDisplay as soon as a player loads the resource pack.
      val bodyDisplays =
          BuilderSpawnSupport.spawnBlockDisplay(
              loc,
              bodyArmorStandList,
              data.body,
              data.config.getSize(CarBuilder2BaseDataType.Body),
              data.boxSize[CarBuilder2BaseDataType.Body],
              cullingWidth = cullWidth,
              cullingHeight = cullHeight,
              useDetailViewRange = true,
          )
      for (bd in bodyDisplays) {
        if (VanillaBlockTextures.isSupported(bd.block.asString)) {
          initialFallbackBlockDisplays.add(bd)
        } else {
          unbakedBlockDisplays.add(bd)
        }
      }
      displayMap[CarBuilder2EntityType.Body] =
          mutableMapOf((0 to Vector()) to bodyDisplays.toMutableSet())

      for ((entityType, baseType, blocks) in
          listOf(
              Triple(CarBuilder2EntityType.Wheel, CarBuilder2BaseDataType.Wheel, data.wheel),
              Triple(CarBuilder2EntityType.Wheel2, CarBuilder2BaseDataType.Wheel2, data.wheel2),
              Triple(
                  CarBuilder2EntityType.HeadLight,
                  CarBuilder2BaseDataType.HeadLight,
                  data.headLight,
              ),
          )) {
        val rawMap =
            spawnAutoFlip(
                loc,
                bodyArmorStandList,
                blocks,
                data.config.getOffset(baseType),
                data.config.getSize(baseType),
                data.boxSize[baseType],
                cullingWidth = cullWidth,
                cullingHeight = cullHeight,
                useDetailViewRange = true,
            )
        val widened = LinkedHashMap<Pair<Int, Vector>, MutableSet<Display>>(rawMap.size)
        for ((k, v) in rawMap) {
          for (bd in v) {
            if (VanillaBlockTextures.isSupported(bd.block.asString)) {
              initialFallbackBlockDisplays.add(bd)
            } else {
              unbakedBlockDisplays.add(bd)
            }
          }
          widened[k] = v.toMutableSet()
        }
        displayMap[entityType] = widened
      }
    } else {
      // Hybrid Stage 3 spawning: spawn compact ItemDisplays (hidden by default, shown to
      // pack-loaded players) + any unbaked special BlockDisplays (visible to all). Full fallback
      // BlockDisplays are spawned lazily only if a pack-less / Bedrock viewer is present.
      val bodySet = LinkedHashSet<Display>()
      packSpec.partSpec(CarBuilder2BaseDataType.Body, flipped = false)?.let { partSpec ->
        val items =
            spawnPackItemDisplays(
                loc,
                partSpec,
                data.config.getSize(CarBuilder2BaseDataType.Body),
                data.boxSize[CarBuilder2BaseDataType.Body],
                cullWidth,
                cullHeight,
                packItemLayers,
            )
        packItemDisplays.addAll(items)
        bodySet.addAll(items)
      }
      val unbakedBody = filterBlocks(data.body) { !VanillaBlockTextures.isSupported(it.asString) }
      if (unbakedBody.isNotEmpty()) {
        val specials =
            BuilderSpawnSupport.spawnBlockDisplay(
                loc,
                bodyArmorStandList,
                unbakedBody,
                data.config.getSize(CarBuilder2BaseDataType.Body),
                data.boxSize[CarBuilder2BaseDataType.Body],
                cullingWidth = cullWidth,
                cullingHeight = cullHeight,
                useDetailViewRange = true,
                visibleByDefault = true,
            )
        unbakedBlockDisplays.addAll(specials)
        bodySet.addAll(specials)
      }
      displayMap[CarBuilder2EntityType.Body] = mutableMapOf((0 to Vector()) to bodySet)

      for ((entityType, baseType, blocks) in
          listOf(
              Triple(CarBuilder2EntityType.Wheel, CarBuilder2BaseDataType.Wheel, data.wheel),
              Triple(CarBuilder2EntityType.Wheel2, CarBuilder2BaseDataType.Wheel2, data.wheel2),
              Triple(
                  CarBuilder2EntityType.HeadLight,
                  CarBuilder2BaseDataType.HeadLight,
                  data.headLight,
              ),
          )) {
        val offsets = data.config.getOffset(baseType)
        val partSize = data.config.getSize(baseType)
        val partBox = data.boxSize[baseType]
        val typeMap = LinkedHashMap<Pair<Int, Vector>, MutableSet<Display>>(offsets.size)
        val unbakedBlocks = filterBlocks(blocks) { !VanillaBlockTextures.isSupported(it.asString) }
        val unbakedMap =
            if (unbakedBlocks.isNotEmpty()) {
              spawnAutoFlip(
                  loc,
                  bodyArmorStandList,
                  unbakedBlocks,
                  offsets,
                  partSize,
                  partBox,
                  cullingWidth = cullWidth,
                  cullingHeight = cullHeight,
                  useDetailViewRange = true,
                  visibleByDefault = true,
              )
            } else {
              emptyMap()
            }

        for ((idx, vec) in offsets) {
          val set = LinkedHashSet<Display>()
          val flipped = vec.x < 0.0
          packSpec.partSpec(baseType, flipped)?.let { partSpec ->
            val items =
                spawnPackItemDisplays(
                    loc,
                    partSpec,
                    partSize,
                    partBox,
                    cullWidth,
                    cullHeight,
                    packItemLayers,
                )
            packItemDisplays.addAll(items)
            set.addAll(items)
          }
          unbakedMap[idx to vec]?.let { specials ->
            unbakedBlockDisplays.addAll(specials)
            set.addAll(specials)
          }
          typeMap[idx to vec] = set
        }
        displayMap[entityType] = typeMap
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
            packSpec = packSpec,
            packItemDisplays = packItemDisplays,
            packItemLayers = packItemLayers,
            unbakedBlockDisplays = unbakedBlockDisplays,
            initialFallbackBlockDisplays = initialFallbackBlockDisplays,
            cullingWidth = cullWidth,
            cullingHeight = cullHeight,
        )

    CarBuilder2EntityList.addEntity(cEntity)
    BuilderSpawnSupport.rememberTrialSpawn(owner, spawnPlayer, oldSpawnCarData, cEntity)
    return true
  }
}
