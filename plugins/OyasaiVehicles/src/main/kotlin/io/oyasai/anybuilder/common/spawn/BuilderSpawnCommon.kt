package io.oyasai.anybuilder.common.spawn

import io.oyasai.anybuilder.network.NmsMountBridge
import io.oyasai.anybuilder.runtime.VehicleEntityData
import java.util.*
import net.kyori.adventure.text.Component
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.block.data.BlockData
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.BlockDisplay
import org.bukkit.entity.Display.Brightness
import org.bukkit.entity.Entity
import org.bukkit.entity.EntityType
import org.bukkit.entity.Interaction
import org.bukkit.entity.Player
import org.bukkit.util.BoundingBox
import org.bukkit.util.Transformation
import org.bukkit.util.Vector
import org.joml.AxisAngle4f
import org.joml.Quaternionf
import org.joml.Vector3f

data class SpawnedSeats(
    val seatMounts: MutableMap<Pair<Int, Entity>, Vector>,
    val hitboxesBySeatUuid: MutableMap<UUID, Interaction>,
    val seatMountByHitboxUuid: MutableMap<UUID, Entity>,
)

object BuilderSpawnSupport {
  /** Height of a small ArmorStand's PASSENGER attachment point in Minecraft 26.3. */
  const val SMALL_ARMOR_STAND_PASSENGER_Y = 0.9875
  private const val SEAT_HITBOX_WIDTH = 0.45f
  private const val SEAT_HITBOX_HEIGHT = 0.9875f
  private val SEAT_MARKER_TRANSFORMATION =
      Transformation(
          Vector3f(-0.15625f, -0.3125f, -0.15625f),
          Quaternionf(),
          Vector3f(0.3125f, 0.3125f, 0.3125f),
          Quaternionf(),
      )

  fun spawnBodyArmorStands(
      loc: Location,
      count: Int,
      yaw: Float,
      createFirst: (Location) -> ArmorStand,
      createNext: (Location) -> ArmorStand = { location ->
        location.world?.spawnEntity(location, EntityType.ARMOR_STAND) as ArmorStand
      },
      customName: String = "machinev",
      visibleToClients: Boolean = false,
  ): MutableList<ArmorStand> {
    val list = mutableListOf<ArmorStand>()
    if (loc.world == null) return list

    for (index in 0..count) {
      val armorStand = if (index == 0) createFirst(loc) else createNext(loc)
      armorStand.isSmall = true
      armorStand.isInvisible = true
      armorStand.isSilent = true
      armorStand.setGravity(false)
      armorStand.setRotation(yaw, 0.0f)
      armorStand.customName(Component.text(customName))
      if (!visibleToClients) {
        armorStand.isVisibleByDefault = false
      }
      list.add(armorStand)
    }
    return list
  }

  fun spawnDisplayAnchor(
      loc: Location,
      yaw: Float,
      customName: String = "machinev",
  ): BlockDisplay? {
    val world = loc.world ?: return null
    val anchorLoc = loc.clone().add(0.0, SMALL_ARMOR_STAND_PASSENGER_Y, 0.0)
    val anchor = world.spawnEntity(anchorLoc, EntityType.BLOCK_DISPLAY) as BlockDisplay
    anchor.block = Material.AIR.createBlockData()
    anchor.setGravity(false)
    anchor.isPersistent = false
    anchor.teleportDuration = 1
    anchor.setRotation(yaw, 0.0f)
    anchor.customName(Component.text(customName))
    return anchor
  }

  fun mountPassengerTree(
      root: Entity,
      passengers: Collection<Entity>,
      maxChildrenPerNode: Int = NmsMountBridge.MAX_PASSENGERS_PER_NODE,
  ) {
    if (passengers.isEmpty()) return
    val byId = LinkedHashMap<Int, Entity>(passengers.size + 1)
    byId[root.entityId] = root
    val ids = IntArray(passengers.size)
    var idx = 0
    for (passenger in passengers) {
      byId[passenger.entityId] = passenger
      ids[idx++] = passenger.entityId
    }
    val edges = NmsMountBridge.buildPassengerTree(root.entityId, ids, maxChildrenPerNode)
    for ((parentId, childIds) in edges) {
      val parent = byId[parentId] ?: continue
      for (childId in childIds) {
        val child = byId[childId] ?: continue
        parent.addPassenger(child)
      }
    }
  }

  fun spawnBlockDisplay(
      loc: Location,
      bodyArmorStandsList: MutableList<ArmorStand>,
      data: MutableMap<Vector, Pair<BlockData, Vector>>,
      size: Double,
      box: BoundingBox?,
  ): MutableSet<BlockDisplay> {
    val list = LinkedHashSet<BlockDisplay>()
    val world = loc.world ?: return list
    val spawnLoc = loc.clone().add(0.0, SMALL_ARMOR_STAND_PASSENGER_Y, 0.0)
    val fixWidth = size / (box?.maxX ?: 1.0)

    for ((vec, pair) in data) {
      val blockDisplay = world.spawnEntity(spawnLoc, EntityType.BLOCK_DISPLAY) as BlockDisplay
      blockDisplay.setBlock(pair.first)
      blockDisplay.brightness = Brightness(0, 15)
      blockDisplay.isPersistent = false
      blockDisplay.transformation =
          Transformation(
              vec.clone().multiply(fixWidth).toVector3f(),
              AxisAngle4f(),
              pair.second.clone().multiply(fixWidth).toVector3f(),
              AxisAngle4f(),
          )
      blockDisplay.interpolationDuration = 2
      blockDisplay.interpolationDelay = 0
      blockDisplay.setRotation(0.0f, 0.0f)
      blockDisplay.customName(Component.text("machinev"))
      list.add(blockDisplay)
    }
    return list
  }

  fun spawnSeat(
      loc: Location,
      seatPairs: Iterable<Pair<Int, Vector>>,
      yaw: Float,
      indexedName: Boolean,
  ): SpawnedSeats {
    val seatMounts = LinkedHashMap<Pair<Int, Entity>, Vector>()
    val hitboxesBySeatUuid = LinkedHashMap<UUID, Interaction>()
    val seatMountByHitboxUuid = LinkedHashMap<UUID, Entity>()
    val world =
        loc.world ?: return SpawnedSeats(seatMounts, hitboxesBySeatUuid, seatMountByHitboxUuid)
    for ((i, vec) in seatPairs) {
      val rotatedVec = vec.clone().rotateAroundY(Math.toRadians(-yaw.toDouble()))
      val baseLoc = loc.clone().add(rotatedVec)
      val mountLoc = baseLoc.clone().add(0.0, SMALL_ARMOR_STAND_PASSENGER_Y, 0.0)
      val name = Component.text(if (indexedName) "machinev_seat_$i" else "machinev")

      val seatDisplay = world.spawnEntity(mountLoc, EntityType.BLOCK_DISPLAY) as BlockDisplay
      seatDisplay.setGravity(false)
      seatDisplay.isPersistent = false
      seatDisplay.teleportDuration = 1
      seatDisplay.setRotation(yaw, 0.0f)
      seatDisplay.displayWidth = 0.5f
      seatDisplay.displayHeight = 0.5f
      seatDisplay.transformation = SEAT_MARKER_TRANSFORMATION
      seatDisplay.block =
          (if (i == 0) Material.GREEN_WOOL else Material.BLACK_WOOL).createBlockData()
      seatDisplay.customName(name)

      val hitbox = world.spawnEntity(baseLoc, EntityType.INTERACTION) as Interaction
      hitbox.isPersistent = false
      hitbox.interactionWidth = SEAT_HITBOX_WIDTH
      hitbox.interactionHeight = SEAT_HITBOX_HEIGHT
      hitbox.isResponsive = true
      hitbox.customName(name)

      seatMounts[i to seatDisplay] = vec
      hitboxesBySeatUuid[seatDisplay.uniqueId] = hitbox
      seatMountByHitboxUuid[hitbox.uniqueId] = seatDisplay
    }
    return SpawnedSeats(seatMounts, hitboxesBySeatUuid, seatMountByHitboxUuid)
  }

  fun <T : VehicleEntityData> clearOldTrialSpawn(
      spawnPlayer: Player?,
      oldMap: MutableMap<UUID, T>,
  ) {
    if (spawnPlayer == null) return
    val oldData = oldMap.remove(spawnPlayer.uniqueId) ?: return
    if (!oldData.exit) {
      oldData.exit = true
      oldData.exitTask()
    }
  }

  fun <T : VehicleEntityData> beginTrialSpawn(
      owner: Player?,
      spawnPlayer: Player?,
      oldMap: MutableMap<UUID, T>,
  ) {
    if (owner == null) {
      clearOldTrialSpawn(spawnPlayer, oldMap)
    }
  }

  fun <T : VehicleEntityData> rememberTrialSpawn(
      owner: Player?,
      spawnPlayer: Player?,
      oldMap: MutableMap<UUID, T>,
      data: T,
  ) {
    if (owner == null && spawnPlayer != null) {
      oldMap[spawnPlayer.uniqueId] = data
    }
  }
}
