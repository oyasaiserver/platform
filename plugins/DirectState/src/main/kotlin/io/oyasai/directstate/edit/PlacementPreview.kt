package io.oyasai.directstate.edit

import com.mojang.math.Transformation
import io.oyasai.directstate.Permissions
import io.oyasai.directstate.edit.replace.BlockReplacement
import io.oyasai.directstate.edit.replace.TypeReplacement
import io.oyasai.directstate.integration.PlacementStateAccess
import io.oyasai.directstate.settings.PlayerSettingsStore
import java.util.UUID
import kotlin.math.atan2
import net.minecraft.core.BlockPos
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket
import net.minecraft.util.Brightness
import net.minecraft.world.entity.Display
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.item.ItemDisplayContext
import net.minecraft.world.phys.Vec3
import org.bukkit.FluidCollisionMode
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.Server
import org.bukkit.attribute.Attribute
import org.bukkit.block.BlockFace
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.type.Skull
import org.bukkit.block.data.type.WallSkull
import org.bukkit.craftbukkit.CraftWorld
import org.bukkit.craftbukkit.block.data.CraftBlockData
import org.bukkit.craftbukkit.entity.CraftPlayer
import org.bukkit.craftbukkit.inventory.CraftItemStack
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.util.RayTraceResult
import org.bukkit.util.Vector
import org.joml.Quaternionf
import org.joml.Vector3f

/** DSR置換先、状態付きブロックアイテムの通常設置先、および空中設置(AirPlace)の設置先を、 クライアント専用の BlockDisplay でプレビュー表示する。 */
internal class PlacementPreview(
    private val server: Server,
    private val playerSettings: PlayerSettingsStore,
    private val tools: ToolItems,
    private val blockReplacement: BlockReplacement,
    private val pickBlockCopy: PickBlockCopy,
    private val airPlace: AirPlace? = null,
    private val rayTraceBlock: (Player, Location, Vector, Double) -> RayTraceResult? =
        { _, origin, direction, maxDistance ->
          origin.world?.rayTraceBlocks(
              origin,
              direction,
              maxDistance,
              FluidCollisionMode.NEVER,
              false,
          )
        },
) {
  private data class PreviewEntry(
      val pos: BlockPos,
      val anchorPos: BlockPos,
      val stateKey: String,
      val scale: Float,
      val data: BlockData,
      val item: ItemStack? = null,
  )

  private data class PlayerPreviewState(
      val worldId: UUID,
      val keys: List<Pair<BlockPos, String>>,
      val entityIds: List<Int>,
  )

  private val previews = HashMap<UUID, PlayerPreviewState>()

  fun tick() {
    val activeIds = HashSet<UUID>()
    for (player in server.onlinePlayers) {
      if (updatePlayer(player)) {
        activeIds += player.uniqueId
      }
    }
    val iterator = previews.entries.iterator()
    while (iterator.hasNext()) {
      val (playerId, state) = iterator.next()
      if (playerId !in activeIds) {
        server.getPlayer(playerId)?.let { sendRemove(it, state.entityIds) }
        iterator.remove()
      }
    }
  }

  fun remove(player: Player) {
    val state = previews.remove(player.uniqueId) ?: return
    sendRemove(player, state.entityIds)
  }

  fun clear() {
    for ((playerId, state) in previews) {
      server.getPlayer(playerId)?.let { sendRemove(it, state.entityIds) }
    }
    previews.clear()
  }

  private fun updatePlayer(player: Player): Boolean {
    val entries = computePreview(player)
    if (entries.isEmpty()) {
      remove(player)
      return false
    }

    val worldId = player.world.uid
    val keys = entries.map { it.pos to it.stateKey }
    val existing = previews[player.uniqueId]
    if (existing != null && existing.worldId == worldId && existing.keys == keys) {
      return true
    }

    if (existing != null) {
      sendRemove(player, existing.entityIds)
    }
    val entityIds = entries.mapNotNull { spawnDisplay(player, it) }
    if (entityIds.isEmpty()) {
      previews.remove(player.uniqueId)
      return false
    }
    previews[player.uniqueId] = PlayerPreviewState(worldId, keys, entityIds)
    return true
  }

  internal data class PreviewSnapshot(val x: Int, val y: Int, val z: Int, val data: BlockData)

  internal fun computePreviewEntries(player: Player): List<PreviewSnapshot> =
      computePreview(player).map { PreviewSnapshot(it.pos.x, it.pos.y, it.pos.z, it.data) }

  private fun computePreview(player: Player): List<PreviewEntry> {
    if (!player.isOnline || player.isDead) return emptyList()
    val settings = playerSettings.get(player.uniqueId)
    if (settings.itemlessModesDisabled) return emptyList()
    val airPlacePossible =
        airPlace != null &&
            settings.airPlaceEnabled &&
            Permissions.has(player, Permissions.AIR_PLACE)
    if (!settings.replacePreview && !settings.itemStatePreview && !airPlacePossible)
        return emptyList()

    val eye = player.eyeLocation
    val ray = rayTraceBlock(player, eye, eye.direction, blockReach(player))
    val hitBlock = ray?.hitBlock

    // ブロックへフォーカスしていないときは空中設置(AirPlace)のプレビューを表示する
    if (hitBlock == null) {
      val plan = airPlace?.resolvePlan(player) ?: return emptyList()
      return plan.parts.map { part ->
        val targetPos = BlockPos(part.block.x, part.block.y, part.block.z)
        val scale = if (part.block.type.isAir) 1.0f else REPLACE_SCALE
        PreviewEntry(
            targetPos,
            targetPos,
            previewKey(part.data, plan.item),
            scale,
            part.data,
            plan.item,
        )
      }
    }

    if (!settings.replacePreview && !settings.itemStatePreview) return emptyList()

    val item = player.inventory.itemInMainHand
    if (item.type.isAir || tools.isTool(item)) return emptyList()

    val dsrActive =
        settings.replacementEnabled &&
            !(settings.replacePlaceOnShift && player.isSneaking) &&
            Permissions.has(player, Permissions.REPLACE)

    if (!item.type.isBlock && !(dsrActive && TypeReplacement.isCushion(item.type.name)))
        return emptyList()

    if (dsrActive && !settings.replacePreview) return emptyList()
    if (!dsrActive && !settings.itemStatePreview) return emptyList()

    val hitFace = ray.hitBlockFace ?: BlockFace.UP

    if (dsrActive) {
      val placement = BlockReplacement.PlacementContext(player, hitFace, ray.hitPosition, item)
      val plan =
          blockReplacement.plan(hitBlock, item.type, settings.typeReplacementMode, placement)
              ?: return emptyList()
      return plan.changes.map { edit ->
        val targetPos = BlockPos(edit.block.x, edit.block.y, edit.block.z)
        val anchorPos = findLightAnchor(edit.block, hitFace) ?: targetPos
        PreviewEntry(
            targetPos,
            anchorPos,
            previewKey(edit.data, item),
            REPLACE_SCALE,
            edit.data,
            item,
        )
      }
    }

    val stateData =
        pickBlockCopy.resolveCopiedData(item, player)
            ?: if (PlacementStateAccess.hasItemBlockState(item)) {
              PlacementStateAccess.applyItemBlockState(item.type.createBlockData(), item)
            } else {
              null
            }
            ?: return emptyList()

    val targetBlock = if (hitBlock.isReplaceable) hitBlock else hitBlock.getRelative(hitFace)
    val world = targetBlock.world
    if (targetBlock.y !in world.minHeight until world.maxHeight) return emptyList()
    if (!targetBlock.type.isAir && !targetBlock.isReplaceable) return emptyList()

    val scale = if (targetBlock.type.isAir) 1.0f else REPLACE_SCALE
    val targetPos = BlockPos(targetBlock.x, targetBlock.y, targetBlock.z)
    return listOf(
        PreviewEntry(
            targetPos,
            targetPos,
            previewKey(stateData, item),
            scale,
            stateData,
            item,
        )
    )
  }

  private fun previewKey(data: BlockData, item: ItemStack): String =
      if (item.type == Material.PLAYER_HEAD && (data is Skull || data is WallSkull)) {
        "${data.asString}|${item.itemMeta?.asString ?: ""}"
      } else {
        data.asString
      }

  /** 固体ブロック内部で明るさ0にならないよう、隣接する透過ブロック座標をアンカーとして選ぶ。 */
  private fun findLightAnchor(block: org.bukkit.block.Block, preferredFace: BlockFace): BlockPos? {
    val world = block.world
    val candidates =
        sequenceOf(
                preferredFace,
                BlockFace.UP,
                BlockFace.NORTH,
                BlockFace.SOUTH,
                BlockFace.EAST,
                BlockFace.WEST,
                BlockFace.DOWN,
            )
            .distinct()
    for (face in candidates) {
      val adj = block.getRelative(face)
      if (adj.y in world.minHeight until world.maxHeight && adj.isPassable) {
        return BlockPos(adj.x, adj.y, adj.z)
      }
    }
    return null
  }

  private fun spawnDisplay(player: Player, entry: PreviewEntry): Int? {
    val craftPlayer = player as? CraftPlayer ?: return null
    val level = (player.world as? CraftWorld)?.handle ?: return null

    val x = entry.anchorPos.x.toDouble()
    val y = entry.anchorPos.y.toDouble()
    val z = entry.anchorPos.z.toDouble()
    val headItem =
        entry.item?.takeIf {
          it.type == Material.PLAYER_HEAD && (entry.data is Skull || entry.data is WallSkull)
        }

    val display: Display
    if (headItem != null) {
      val itemDisplay = Display.ItemDisplay(EntityTypes.ITEM_DISPLAY, level)
      itemDisplay.setPos(x, y, z)
      itemDisplay.setItemStack(CraftItemStack.asNMSCopy(headItem.clone().apply { amount = 1 }))
      itemDisplay.setItemTransform(ItemDisplayContext.FIXED)
      val (tx, ty, tz, yawRad) = playerHeadTransform(entry)
      itemDisplay.setTransformation(
          Transformation(
              Vector3f(tx, ty, tz),
              Quaternionf().rotateY(yawRad),
              Vector3f(entry.scale, entry.scale, entry.scale),
              Quaternionf(),
          )
      )
      display = itemDisplay
    } else {
      val nmsState = (entry.data as? CraftBlockData)?.state ?: return null
      val offset = (1.0f - entry.scale) * 0.5f
      val dx = (entry.pos.x - entry.anchorPos.x) + offset
      val dy = (entry.pos.y - entry.anchorPos.y) + offset
      val dz = (entry.pos.z - entry.anchorPos.z) + offset

      val blockDisplay = Display.BlockDisplay(EntityTypes.BLOCK_DISPLAY, level)
      blockDisplay.setPos(x, y, z)
      blockDisplay.setBlockState(nmsState)
      if (dx != 0.0f || dy != 0.0f || dz != 0.0f || entry.scale != 1.0f) {
        blockDisplay.setTransformation(
            Transformation(
                Vector3f(dx, dy, dz),
                Quaternionf(),
                Vector3f(entry.scale, entry.scale, entry.scale),
                Quaternionf(),
            )
        )
      }
      display = blockDisplay
    }

    if (entry.anchorPos == entry.pos && entry.scale != 1.0f) {
      display.setBrightnessOverride(Brightness.FULL_BRIGHT)
    }

    val addPacket =
        ClientboundAddEntityPacket(
            display.id,
            display.uuid,
            x,
            y,
            z,
            0.0f,
            0.0f,
            display.type,
            0,
            Vec3.ZERO,
            0.0,
        )
    val data = display.entityData.nonDefaultValues
    val dataPacket = ClientboundSetEntityDataPacket(display.id, data ?: emptyList())

    val connection = craftPlayer.handle.connection
    connection.send(addPacket)
    connection.send(dataPacket)
    return display.id
  }

  private data class HeadTransform(val tx: Float, val ty: Float, val tz: Float, val yawRad: Float)

  private fun playerHeadTransform(entry: PreviewEntry): HeadTransform {
    val baseX = (entry.pos.x - entry.anchorPos.x).toFloat()
    val baseY = (entry.pos.y - entry.anchorPos.y).toFloat()
    val baseZ = (entry.pos.z - entry.anchorPos.z).toFloat()
    return when (val data = entry.data) {
      is Skull -> {
        val dir = data.rotation.direction
        val yaw = atan2(dir.x, dir.z).toFloat()
        HeadTransform(baseX + 0.5f, baseY + 0.25f, baseZ + 0.5f, yaw)
      }
      is WallSkull -> {
        val facing = data.facing
        val yaw = atan2(facing.modX.toDouble(), facing.modZ.toDouble()).toFloat()
        HeadTransform(
            baseX + 0.5f - facing.modX * 0.25f,
            baseY + 0.5f,
            baseZ + 0.5f - facing.modZ * 0.25f,
            yaw,
        )
      }
      else -> HeadTransform(baseX + 0.5f, baseY + 0.25f, baseZ + 0.5f, 0.0f)
    }
  }

  private fun sendRemove(player: Player, entityIds: List<Int>) {
    if (entityIds.isEmpty() || !player.isOnline) return
    val craftPlayer = player as? CraftPlayer ?: return
    craftPlayer.handle.connection.send(ClientboundRemoveEntitiesPacket(*entityIds.toIntArray()))
  }

  private fun blockReach(player: Player): Double =
      (player.getAttribute(Attribute.BLOCK_INTERACTION_RANGE)?.value ?: 4.5) +
          if (player.gameMode == GameMode.CREATIVE) 0.5 else 0.0

  private companion object {
    const val REPLACE_SCALE = 1.002f
  }
}
