package io.oyasai.directstate.fastbuild

import java.util.UUID
import org.bukkit.Axis
import org.bukkit.Material
import org.bukkit.SoundCategory
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.data.Bisected
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.Directional
import org.bukkit.block.data.FaceAttachable
import org.bukkit.block.data.Levelled
import org.bukkit.block.data.Orientable
import org.bukkit.block.data.Rotatable
import org.bukkit.block.data.Waterlogged
import org.bukkit.block.data.type.Slab
import org.bukkit.block.data.type.Stairs
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.util.BoundingBox
import org.bukkit.util.Vector

/**
 * FastPlace用のブロック設置ヘルパー。 DirectStateの Ctrl+Pick状態コピー / アイテム状態適用 / 自分と被っても設置 / PhaseBuild とも併用できる。
 */
internal object BlockPlacementHelper {

  private val rotationFaces =
      arrayOf(
          BlockFace.SOUTH,
          BlockFace.SOUTH_SOUTH_WEST,
          BlockFace.SOUTH_WEST,
          BlockFace.WEST_SOUTH_WEST,
          BlockFace.WEST,
          BlockFace.WEST_NORTH_WEST,
          BlockFace.NORTH_WEST,
          BlockFace.NORTH_NORTH_WEST,
          BlockFace.NORTH,
          BlockFace.NORTH_NORTH_EAST,
          BlockFace.NORTH_EAST,
          BlockFace.EAST_NORTH_EAST,
          BlockFace.EAST,
          BlockFace.EAST_SOUTH_EAST,
          BlockFace.SOUTH_EAST,
          BlockFace.SOUTH_SOUTH_EAST,
      )

  fun tryPlaceBlock(
      player: Player,
      hand: EquipmentSlot,
      material: Material,
      consumeItem: Boolean,
      against: Block,
      hitFace: BlockFace,
      hitPos: Vector?,
      playSound: Boolean,
      guard: MutableSet<UUID>,
      itemStateApplier: (BlockData, ItemStack, Player) -> BlockData = { data, _, _ -> data },
      canIgnoreSelf: (Player, Block, BlockData) -> Boolean = { _, _, _ -> false },
      applyItem: (Player, Block, ItemStack) -> Unit = { _, _, _ -> },
  ): BlockPos? {
    if (!material.isBlock || material.isAir) return null
    val held = player.inventory.getItem(hand)
    if (held.isEmpty) return null
    if (!player.isSneaking && against.type.isInteractable) return null

    // Double-slab merge on clicked block
    val againstData = against.blockData
    if (againstData is Slab && against.type == material && againstData.type != Slab.Type.DOUBLE) {
      if (
          (againstData.type == Slab.Type.BOTTOM && hitFace == BlockFace.UP) ||
              (againstData.type == Slab.Type.TOP && hitFace == BlockFace.DOWN)
      ) {
        return commit(
            player,
            hand,
            held,
            consumeItem,
            against,
            against,
            mergeSlab(againstData),
            playSound,
            guard,
            applyItem,
        )
      }
    }

    val target = if (against.isReplaceable) against else against.getRelative(hitFace)
    val world = target.world
    if (target.y < world.minHeight || target.y >= world.maxHeight) return null

    // Double-slab merge on target block
    val targetData = target.blockData
    if (targetData is Slab && target.type == material && targetData.type != Slab.Type.DOUBLE) {
      return commit(
          player,
          hand,
          held,
          consumeItem,
          target,
          against,
          mergeSlab(targetData),
          playSound,
          guard,
          applyItem,
      )
    }

    if (!target.isReplaceable) return null

    val rawData = buildBlockData(player, material, target, hitFace, hitPos) ?: return null
    val newData = itemStateApplier(rawData, held, player)
    if (
        material.isSolid &&
            isBlockedByEntity(world, target, player, canIgnoreSelf(player, target, newData))
    ) {
      return null
    }

    return commit(
        player,
        hand,
        held,
        consumeItem,
        target,
        against,
        newData,
        playSound,
        guard,
        applyItem,
    )
  }

  private fun mergeSlab(slab: Slab): Slab =
      (slab.clone() as Slab).apply {
        type = Slab.Type.DOUBLE
        isWaterlogged = false
      }

  private fun commit(
      player: Player,
      hand: EquipmentSlot,
      held: ItemStack,
      consumeItem: Boolean,
      target: Block,
      against: Block,
      newData: BlockData,
      playSound: Boolean,
      guard: MutableSet<UUID>,
      applyItem: (Player, Block, ItemStack) -> Unit,
  ): BlockPos? {
    val replaced = target.state
    target.setBlockData(newData, false)
    applyItem(player, target, held)

    val uuid = player.uniqueId
    guard.add(uuid)
    val event: BlockPlaceEvent
    try {
      event = BlockPlaceEvent(target, replaced, against, held.clone(), player, true, hand)
      player.server.pluginManager.callEvent(event)
    } finally {
      guard.remove(uuid)
    }

    if (event.isCancelled || !event.canBuild()) {
      replaced.update(true, false)
      return null
    }

    val finalData = target.blockData
    target.setBlockData(finalData, true)

    if (consumeItem) {
      val rem = held.amount - 1
      if (rem <= 0) player.inventory.setItem(hand, null) else held.amount = rem
    }

    if (playSound) {
      val sg = finalData.soundGroup
      target.world.playSound(
          target.location.add(0.5, 0.5, 0.5),
          sg.placeSound,
          SoundCategory.BLOCKS,
          (sg.volume + 1.0f) / 2.0f,
          sg.pitch * 0.8f,
      )
    }
    return BlockPos.of(target)
  }

  private fun isBlockedByEntity(
      world: World,
      target: Block,
      player: Player,
      ignoreSelf: Boolean,
  ): Boolean {
    val box = BoundingBox.of(target)
    for (entity in world.getNearbyEntities(box)) {
      if (ignoreSelf && entity == player) continue
      if (entity is LivingEntity && entity.boundingBox.overlaps(box)) return true
    }
    return false
  }

  private fun buildBlockData(
      player: Player,
      mat: Material,
      target: Block,
      face: BlockFace,
      hitPos: Vector?,
  ): BlockData? {
    val data = runCatching { mat.createBlockData() }.getOrNull() ?: return null
    val localY = hitPos?.let { it.y - kotlin.math.floor(it.y) } ?: 0.5
    val upper = face == BlockFace.DOWN || (face != BlockFace.UP && localY > 0.5)
    val horiz = yawToHorizontalFace(player.location.yaw)

    if (data is Waterlogged) {
      val existing = target.blockData
      data.isWaterlogged =
          target.type == Material.WATER && existing is Levelled && existing.level == 0
    }
    if (data is Slab) {
      data.type = if (upper) Slab.Type.TOP else Slab.Type.BOTTOM
      return data
    }
    if (data is Orientable) {
      val axis =
          when (face) {
            BlockFace.EAST,
            BlockFace.WEST -> Axis.X
            BlockFace.NORTH,
            BlockFace.SOUTH -> Axis.Z
            else -> Axis.Y
          }
      if (axis in data.axes) data.axis = axis
      return data
    }
    if (data is FaceAttachable) {
      data.attachedFace =
          when (face) {
            BlockFace.UP -> FaceAttachable.AttachedFace.FLOOR
            BlockFace.DOWN -> FaceAttachable.AttachedFace.CEILING
            else -> FaceAttachable.AttachedFace.WALL
          }
      if (data is Directional) {
        val chosen = if (face == BlockFace.UP || face == BlockFace.DOWN) horiz else face
        if (chosen in data.faces) data.facing = chosen
      }
      return data
    }
    if (data is Stairs) {
      if (horiz in data.faces) data.facing = horiz
      data.half = if (upper) Bisected.Half.TOP else Bisected.Half.BOTTOM
      return data
    }
    if (data is Directional) {
      val allowed = data.faces
      val name = mat.name
      val chosen =
          when {
            BlockFace.UP in allowed || BlockFace.DOWN in allowed ->
                when {
                  "OBSERVER" in name -> getLookFace3D(player)
                  "END_ROD" in name ||
                      "LIGHTNING_ROD" in name ||
                      "SHULKER_BOX" in name ||
                      "AMETHYST" in name -> face
                  else -> getLookFace3D(player).oppositeFace
                }
            "LADDER" in name || "WALL_" in name || "TRIPWIRE_HOOK" in name || "COCOA" in name ->
                face
            "FENCE_GATE" in name || "REPEATER" in name || "COMPARATOR" in name -> horiz
            else -> horiz.oppositeFace
          }
      when {
        chosen in allowed -> data.facing = chosen
        face in allowed -> data.facing = face
        horiz.oppositeFace in allowed -> data.facing = horiz.oppositeFace
      }
    }
    if (data is Bisected && "TRAPDOOR" in mat.name) {
      data.half = if (upper) Bisected.Half.TOP else Bisected.Half.BOTTOM
    }
    if (data is Rotatable) {
      val index = Math.round((((player.location.yaw % 360f) + 360f) % 360f) / 22.5f) and 15
      data.rotation = rotationFaces[index]
    }
    return data
  }

  private fun yawToHorizontalFace(yaw: Float): BlockFace {
    val n = ((yaw % 360f) + 360f) % 360f
    return when {
      n >= 45f && n < 135f -> BlockFace.WEST
      n >= 135f && n < 225f -> BlockFace.NORTH
      n >= 225f && n < 315f -> BlockFace.EAST
      else -> BlockFace.SOUTH
    }
  }

  private fun getLookFace3D(player: Player): BlockFace {
    val p = player.location.pitch
    if (p < -45f) return BlockFace.UP
    if (p > 45f) return BlockFace.DOWN
    return yawToHorizontalFace(player.location.yaw)
  }
}
