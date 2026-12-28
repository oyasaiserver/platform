package io.oyasai.anybuilder.carbuilder2

import io.oyasai.anybuilder.carbuilder2.fallback.SimplifiedBoxEntry
import io.oyasai.anybuilder.carbuilder2.model.CarBuilder2BaseData
import io.oyasai.anybuilder.carbuilder2.model.CarBuilder2BaseDataType
import io.oyasai.anybuilder.carbuilder2.pack.BakedPartSpec
import io.oyasai.anybuilder.carbuilder2.pack.CarPackLayer
import io.oyasai.anybuilder.carbuilder2.pack.CarResourcePackBuilder
import io.oyasai.anybuilder.common.spawn.BuilderSpawnSupport
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.block.BlockFace
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.Directional
import org.bukkit.block.data.MultipleFacing
import org.bukkit.block.data.Rotatable
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.BlockDisplay
import org.bukkit.entity.Display.Brightness
import org.bukkit.entity.ItemDisplay
import org.bukkit.inventory.ItemStack
import org.bukkit.util.BoundingBox
import org.bukkit.util.Transformation
import org.bukkit.util.Vector
import org.joml.Quaternionf
import org.joml.Vector3f

private val ITEM_DISPLAY_CANCEL_ROTATION = Quaternionf().rotationY(PI.toFloat())

fun CarBuilder2Spawn.spawnPackItemDisplays(
    loc: Location,
    partSpec: BakedPartSpec,
    size: Double,
    box: BoundingBox?,
    cullingWidth: Float,
    cullingHeight: Float,
    layerOut: MutableMap<ItemDisplay, CarPackLayer>,
): MutableSet<ItemDisplay> {
  val list = LinkedHashSet<ItemDisplay>(partSpec.layers.size)
  val world = loc.world ?: return list
  val spawnLoc = loc.clone().add(0.0, BuilderSpawnSupport.ANCHOR_Y_OFFSET, 0.0)
  val fixWidth = size / (box?.maxX ?: 1.0)

  for (layerSpec in partSpec.layers) {
    val itemDisplay =
        world.spawn(spawnLoc, ItemDisplay::class.java) { it.isVisibleByDefault = false }
    val itemStack = ItemStack(Material.PAPER)
    val meta = itemStack.itemMeta
    meta.setItemModel(NamespacedKey(CarResourcePackBuilder.NAMESPACE, layerSpec.itemKeyPath))
    itemStack.itemMeta = meta
    itemDisplay.setItemStack(itemStack)
    itemDisplay.itemDisplayTransform = ItemDisplay.ItemDisplayTransform.NONE
    itemDisplay.brightness = Brightness(0, 15)
    itemDisplay.isPersistent = false

    val scale = (layerSpec.displayScaleFactor * fixWidth).toFloat()
    itemDisplay.transformation =
        Transformation(
            Vector3f(0f, 0f, 0f),
            Quaternionf(),
            Vector3f(scale, scale, scale),
            Quaternionf(ITEM_DISPLAY_CANCEL_ROTATION),
        )
    itemDisplay.interpolationDuration = 2
    itemDisplay.interpolationDelay = 0
    itemDisplay.teleportDuration = 2
    if (cullingWidth > 0.0f && cullingHeight > 0.0f) {
      itemDisplay.displayWidth = cullingWidth
      itemDisplay.displayHeight = cullingHeight
    }
    itemDisplay.setRotation(0.0f, 0.0f)
    itemDisplay.addScoreboardTag("machinev")
    layerOut[itemDisplay] = layerSpec.layer
    list.add(itemDisplay)
  }
  return list
}

fun CarBuilder2Spawn.spawnSimplifiedWheelDisplays(
    loc: Location,
    entries: List<SimplifiedBoxEntry>,
    offsetData: Map<Int, Vector>,
    cullingWidth: Float,
    cullingHeight: Float,
    visibleByDefault: Boolean = true,
): MutableMap<Pair<Int, Vector>, MutableSet<BlockDisplay>> {
  val map = LinkedHashMap<Pair<Int, Vector>, MutableSet<BlockDisplay>>(offsetData.size)
  val world = loc.world ?: return map
  val spawnLoc = loc.clone().add(0.0, BuilderSpawnSupport.ANCHOR_Y_OFFSET, 0.0)

  for ((idx, vec) in offsetData) {
    val set = LinkedHashSet<BlockDisplay>(entries.size)
    val flipX = vec.x < 0.0
    for (entry in entries) {
      val bd =
          world.spawn(spawnLoc, BlockDisplay::class.java) {
            it.isVisibleByDefault = visibleByDefault
          }
      bd.block = entry.blockData.clone()
      bd.brightness = Brightness(0, 15)
      bd.isPersistent = false
      val trans = entry.localTranslation.clone()
      if (flipX) {
        trans.x = -trans.x - entry.scale.x
      }
      bd.transformation =
          Transformation(
              trans.toVector3f(),
              // Rotate after scaling so a rectangular wheel strip keeps its aspect ratio.
              Quaternionf(entry.rotation),
              entry.scale.toVector3f(),
              Quaternionf(),
          )
      bd.interpolationDuration = 2
      bd.interpolationDelay = 0
      bd.teleportDuration = 2
      if (cullingWidth > 0.0f && cullingHeight > 0.0f) {
        bd.displayWidth = cullingWidth
        bd.displayHeight = cullingHeight
      }
      bd.setRotation(0.0f, 0.0f)
      bd.addScoreboardTag("machinev")

      set.add(bd)
    }
    map[idx to vec] = set
  }
  return map
}

fun CarBuilder2Spawn.spawnAutoFlip(
    loc: Location,
    bodyArmorStandsList: MutableList<ArmorStand>,
    blockData: MutableMap<Vector, Pair<BlockData, Vector>>,
    offsetData: MutableMap<Int, Vector>,
    size: Double,
    box: BoundingBox?,
    cullingWidth: Float = 0.0f,
    cullingHeight: Float = 0.0f,
    useDetailViewRange: Boolean = false,
    visibleByDefault: Boolean = true,
): MutableMap<Pair<Int, Vector>, MutableSet<BlockDisplay>> {
  val map = mutableMapOf<Pair<Int, Vector>, MutableSet<BlockDisplay>>()

  for ((i, vec) in offsetData) {
    val blockDisplays =
        if (vec.x >= 0.0) {
          BuilderSpawnSupport.spawnBlockDisplay(
              loc,
              bodyArmorStandsList,
              blockData,
              size,
              box,
              cullingWidth = cullingWidth,
              cullingHeight = cullingHeight,
              useDetailViewRange = useDetailViewRange,
              visibleByDefault = visibleByDefault,
          )
        } else {
          val flippedBD = mutableMapOf<Vector, Pair<BlockData, Vector>>()
          for ((wVec, pairData) in blockData) {
            val scale = pairData.second.clone()
            val flippedPos = wVec.clone()
            flippedPos.x = -flippedPos.x - scale.x

            val flippedData = pairData.first.clone()
            if (flippedData is Directional) {
              flippedData.facing =
                  when (flippedData.facing) {
                    BlockFace.EAST -> BlockFace.WEST
                    BlockFace.WEST -> BlockFace.EAST
                    else -> flippedData.facing
                  }
            }
            if (flippedData is Rotatable) {
              flippedData.rotation =
                  when (flippedData.rotation) {
                    BlockFace.EAST -> BlockFace.WEST
                    BlockFace.WEST -> BlockFace.EAST
                    else -> flippedData.rotation
                  }
            }
            if (flippedData is MultipleFacing) {
              val hasWest = flippedData.hasFace(BlockFace.WEST)
              val hasEast = flippedData.hasFace(BlockFace.EAST)
              flippedData.setFace(BlockFace.WEST, hasEast)
              flippedData.setFace(BlockFace.EAST, hasWest)
            }
            flippedBD[flippedPos] = flippedData to scale
          }
          BuilderSpawnSupport.spawnBlockDisplay(
              loc,
              bodyArmorStandsList,
              flippedBD,
              size,
              box,
              cullingWidth = cullingWidth,
              cullingHeight = cullingHeight,
              useDetailViewRange = useDetailViewRange,
              visibleByDefault = visibleByDefault,
          )
        }
    map[i to vec] = blockDisplays
  }
  return map
}

/**
 * Computes yaw-invariant frustum culling bounds `(displayWidth, displayHeight)` relative to the
 * ground-aligned display anchor (`loc.y + ANCHOR_Y_OFFSET`).
 */
fun CarBuilder2Spawn.computeCullingBounds(cbd: CarBuilder2BaseData): Pair<Float, Float> {
  var maxRadius = 1.0
  var maxTopY = 1.5
  val bodyOffset = cbd.config.getOffsetBody()
  val pivotY = BuilderSpawnSupport.DISPLAY_PIVOT_Y_OFFSET.toDouble()

  fun includePart(
      data: Map<Vector, Pair<BlockData, Vector>>,
      type: CarBuilder2BaseDataType,
      offsets: Collection<Vector>,
  ) {
    if (data.isEmpty() || offsets.isEmpty()) return
    val fixWidth = cbd.config.getSize(type) / (cbd.boxSize[type]?.maxX ?: 1.0)
    var minX = Double.POSITIVE_INFINITY
    var minY = Double.POSITIVE_INFINITY
    var minZ = Double.POSITIVE_INFINITY
    var maxX = Double.NEGATIVE_INFINITY
    var maxY = Double.NEGATIVE_INFINITY
    var maxZ = Double.NEGATIVE_INFINITY
    for ((vec, pair) in data) {
      val x0 = vec.x * fixWidth
      val y0 = vec.y * fixWidth
      val z0 = vec.z * fixWidth
      val x1 = x0 + pair.second.x * fixWidth
      val y1 = y0 + pair.second.y * fixWidth
      val z1 = z0 + pair.second.z * fixWidth
      minX = min(minX, x0)
      minY = min(minY, y0)
      minZ = min(minZ, z0)
      maxX = max(maxX, x1)
      maxY = max(maxY, y1)
      maxZ = max(maxZ, z1)
    }
    for (offset in offsets) {
      val ox = bodyOffset.x + offset.x
      val oy = bodyOffset.y + offset.y + pivotY
      val oz = bodyOffset.z + offset.z
      val rx = max(kotlin.math.abs(minX + ox), kotlin.math.abs(maxX + ox))
      val rz = max(kotlin.math.abs(minZ + oz), kotlin.math.abs(maxZ + oz))
      maxRadius = max(maxRadius, hypot(rx, rz))
      maxTopY = max(maxTopY, maxY + oy)
    }
  }

  includePart(cbd.body, CarBuilder2BaseDataType.Body, listOf(Vector(0.0, 0.0, 0.0)))
  includePart(
      cbd.wheel,
      CarBuilder2BaseDataType.Wheel,
      cbd.config.getOffset(CarBuilder2BaseDataType.Wheel).values,
  )
  includePart(
      cbd.wheel2,
      CarBuilder2BaseDataType.Wheel2,
      cbd.config.getOffset(CarBuilder2BaseDataType.Wheel2).values,
  )
  includePart(
      cbd.headLight,
      CarBuilder2BaseDataType.HeadLight,
      cbd.config.getOffset(CarBuilder2BaseDataType.HeadLight).values,
  )

  val width = (maxRadius * 2.0 + 0.5).toFloat()
  val height = max(1.5, maxTopY + 0.5).toFloat()
  return width to height
}

fun CarBuilder2Spawn.getCarSize(cbd: CarBuilder2BaseData): Vector {
  var maxX = 0.0
  var minX = 0.0
  var maxY = 0.0
  var minY = 0.0
  var maxZ = 0.0
  var minZ = 0.0

  val fixWidth =
      cbd.config.getSize(CarBuilder2BaseDataType.Body) /
          (cbd.boxSize[CarBuilder2BaseDataType.Body]?.maxX ?: 1.0)
  val bodyOffset = cbd.config.getOffsetBody()

  for ((vec, pair) in cbd.body) {
    val bodyVec = vec.clone().multiply(fixWidth)
    val bodyScale = pair.second.clone().multiply(fixWidth)

    if (bodyVec.x + bodyOffset.x > 0.0) {
      maxX = max(bodyVec.x + bodyScale.x + bodyOffset.x, maxX)
    } else {
      minX = min(bodyVec.x + bodyOffset.x, minX)
    }

    if (bodyVec.y + bodyOffset.y > 0.0) {
      maxY = max(bodyVec.y + bodyScale.y + bodyOffset.y, maxY)
    } else {
      minY = min(bodyVec.y + bodyOffset.y, minY)
    }

    if (bodyVec.z + bodyOffset.z > 0.0) {
      maxZ = max(bodyVec.z + bodyScale.z + bodyOffset.z, maxZ)
    } else {
      minZ = min(bodyVec.z + bodyOffset.z, minZ)
    }
  }

  fun applyWheelRange(
      wheelData: Map<Vector, Pair<BlockData, Vector>>,
      type: CarBuilder2BaseDataType,
  ) {
    var maxXW = 0.0
    var minXW = 0.0
    var maxYW = 0.0
    var minYW = 0.0
    var maxZW = 0.0
    var minZW = 0.0

    for ((vec, pair) in wheelData) {
      val wheelVec = vec.clone().multiply(fixWidth)
      val wheelScale = pair.second.clone().multiply(fixWidth)

      if (wheelVec.x > 0.0) {
        maxXW = max(wheelVec.x + wheelScale.x, maxXW)
      } else {
        minXW = min(wheelVec.x, minXW)
      }

      if (wheelVec.y > 0.0) {
        maxYW = max(wheelVec.y + wheelScale.y, maxYW)
      } else {
        minYW = min(wheelVec.y, minYW)
      }

      if (wheelVec.z > 0.0) {
        maxZW = max(wheelVec.z + wheelScale.z, maxZW)
      } else {
        minZW = min(wheelVec.z, minZW)
      }
    }

    for (offset in cbd.config.getOffset(type).values) {
      maxX = max(maxXW + offset.x, maxX)
      minX = min(minXW + offset.x, minX)
      maxY = max(maxYW + offset.y, maxY)
      minY = min(minYW + offset.y, minY)
      maxZ = max(maxZW + offset.z, maxZ)
      minZ = min(minZW + offset.z, minZ)
    }
  }

  applyWheelRange(cbd.wheel, CarBuilder2BaseDataType.Wheel)
  applyWheelRange(cbd.wheel2, CarBuilder2BaseDataType.Wheel2)

  return Vector(maxX, maxY, maxZ)
}
