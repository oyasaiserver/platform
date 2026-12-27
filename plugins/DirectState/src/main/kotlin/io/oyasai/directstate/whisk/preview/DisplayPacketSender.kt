package io.oyasai.directstate.whisk.preview

import com.mojang.math.Transformation
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import net.minecraft.core.component.DataComponents
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.NbtOps
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket
import net.minecraft.util.Brightness
import net.minecraft.world.entity.Display
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.entity.PositionPath
import net.minecraft.world.item.ItemDisplayContext
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.component.ResolvableProfile
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.phys.Vec3
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.block.BlockFace
import org.bukkit.craftbukkit.CraftWorld
import org.bukkit.craftbukkit.block.data.CraftBlockData
import org.bukkit.craftbukkit.entity.CraftPlayer
import org.bukkit.entity.Player
import org.joml.Quaternionf
import org.joml.Vector3f

// Display エンティティ（ブロック・プレイヤーヘッド）をパケットだけで出したり消したりする
internal object DisplayPacketSender {
  private val nextEntityId = AtomicInteger(1_900_000_000)

  fun spawnBlockDisplay(
      player: Player,
      world: World,
      x: Double,
      y: Double,
      z: Double,
      scaleX: Float,
      scaleY: Float,
      scaleZ: Float,
      state: BlockState,
      viewRange: Float,
      interpTicks: Int,
  ): Int {
    val level = (world as? CraftWorld)?.handle ?: return -1
    val display = Display.BlockDisplay(EntityTypes.BLOCK_DISPLAY, level)
    display.setBlockState(state)
    display.setTransformation(
        Transformation(Vector3f(), Quaternionf(), Vector3f(scaleX, scaleY, scaleZ), Quaternionf())
    )
    return sendSpawnPackets(
        player,
        display,
        EntityTypes.BLOCK_DISPLAY,
        x,
        y,
        z,
        viewRange,
        interpTicks,
    )
  }

  fun spawnHeadItemDisplay(
      player: Player,
      world: World,
      x: Double,
      y: Double,
      z: Double,
      yawDegrees: Float,
      headItem: ItemStack,
      viewRange: Float,
  ): Int {
    val level = (world as? CraftWorld)?.handle ?: return -1
    val display = Display.ItemDisplay(EntityTypes.ITEM_DISPLAY, level)
    display.setItemStack(headItem)
    display.setItemTransform(ItemDisplayContext.FIXED)
    val rotationY = Quaternionf().rotateY(Math.toRadians(-yawDegrees.toDouble()).toFloat())
    display.setTransformation(
        Transformation(Vector3f(), rotationY, Vector3f(1f, 1f, 1f), Quaternionf())
    )
    return sendSpawnPackets(
        player,
        display,
        EntityTypes.ITEM_DISPLAY,
        x,
        y,
        z,
        viewRange,
        interpTicks = 1,
    )
  }

  fun moveDisplay(player: Player, entityId: Int, x: Double, y: Double, z: Double) {
    val craftPlayer = player as? CraftPlayer ?: return
    val position = Vec3(x, y, z)
    craftPlayer.handle.connection.send(
        ClientboundEntityPositionSyncPacket(entityId, PositionPath.of(position), 0f, 0f, false),
    )
  }

  fun removeEntities(player: Player, entityIds: List<Int>) {
    if (!player.isOnline || entityIds.isEmpty()) return
    val craftPlayer = player as? CraftPlayer ?: return
    craftPlayer.handle.connection.send(ClientboundRemoveEntitiesPacket(*entityIds.toIntArray()))
  }

  fun toNmsBlockState(material: Material): BlockState? =
      try {
        (Bukkit.createBlockData(material) as? CraftBlockData)?.state
      } catch (_: LinkageError) {
        null
      }

  fun createPlayerHeadItem(blockEntityTag: CompoundTag): ItemStack? {
    val profileTag = blockEntityTag.get("profile") ?: return null
    return try {
      ResolvableProfile.CODEC.parse(NbtOps.INSTANCE, profileTag)
          .result()
          .map { profile ->
            ItemStack(Items.PLAYER_HEAD).apply {
              set(DataComponents.PROFILE, profile)
            }
          }
          .orElse(null)
    } catch (_: Throwable) {
      null
    }
  }

  fun faceToYawDegrees(face: BlockFace): Float =
      when (face) {
        BlockFace.SOUTH -> 0f
        BlockFace.SOUTH_SOUTH_WEST -> 22.5f
        BlockFace.SOUTH_WEST -> 45f
        BlockFace.WEST_SOUTH_WEST -> 67.5f
        BlockFace.WEST -> 90f
        BlockFace.WEST_NORTH_WEST -> 112.5f
        BlockFace.NORTH_WEST -> 135f
        BlockFace.NORTH_NORTH_WEST -> 157.5f
        BlockFace.NORTH -> 180f
        BlockFace.NORTH_NORTH_EAST -> 202.5f
        BlockFace.NORTH_EAST -> 225f
        BlockFace.EAST_NORTH_EAST -> 247.5f
        BlockFace.EAST -> 270f
        BlockFace.EAST_SOUTH_EAST -> 292.5f
        BlockFace.SOUTH_EAST -> 315f
        BlockFace.SOUTH_SOUTH_EAST -> 337.5f
        else -> 0f
      }

  private fun sendSpawnPackets(
      player: Player,
      display: Display,
      entityType: EntityType<*>,
      x: Double,
      y: Double,
      z: Double,
      viewRange: Float,
      interpTicks: Int,
  ): Int {
    val craftPlayer = player as? CraftPlayer ?: return -1
    val entityId = nextEntityId.incrementAndGet()
    val uuid = UUID.randomUUID()
    display.id = entityId
    display.uuid = uuid
    display.setPos(x, y, z)
    display.setViewRange(viewRange)
    display.setBrightnessOverride(Brightness.FULL_BRIGHT)
    if (interpTicks > 0) {
      display.entityData.set(Display.DATA_POS_ROT_INTERPOLATION_DURATION_ID, interpTicks)
    }

    val connection = craftPlayer.handle.connection
    connection.send(
        ClientboundAddEntityPacket(entityId, uuid, x, y, z, 0f, 0f, entityType, 0, Vec3.ZERO, 0.0)
    )
    val metadata = display.entityData.nonDefaultValues
    if (!metadata.isNullOrEmpty()) {
      connection.send(ClientboundSetEntityDataPacket(entityId, metadata))
    }
    return entityId
  }
}
