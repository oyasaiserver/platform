package com.github.sahyuya.socialvotes.listeners

import com.github.sahyuya.socialvotes.SocialVotes
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.Sign
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.type.*
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockBurnEvent
import org.bukkit.event.block.BlockExplodeEvent
import org.bukkit.event.block.BlockFadeEvent
import org.bukkit.event.block.BlockPistonExtendEvent
import org.bukkit.event.block.BlockPistonRetractEvent
import org.bukkit.event.block.LeavesDecayEvent
import org.bukkit.event.entity.EntityChangeBlockEvent
import org.bukkit.event.entity.EntityExplodeEvent

class ProtectListener : Listener {

  @EventHandler(ignoreCancelled = true)
  fun onBlockBreak(e: BlockBreakEvent) {
    if (isProtectedBlock(e.block)) {
      e.isCancelled = true
    }
  }

  @EventHandler(ignoreCancelled = true)
  fun onBlockBurn(e: BlockBurnEvent) {
    if (isProtectedBlock(e.block)) {
      e.isCancelled = true
    }
  }

  @EventHandler(ignoreCancelled = true)
  fun onLeavesDecay(e: LeavesDecayEvent) {
    if (isProtectedBlock(e.block)) {
      e.isCancelled = true
    }
  }

  @EventHandler(ignoreCancelled = true)
  fun onBlockFade(e: BlockFadeEvent) {
    if (isProtectedBlock(e.block)) {
      e.isCancelled = true
    }
  }

  @EventHandler(ignoreCancelled = true)
  fun onEntityChangeBlock(e: EntityChangeBlockEvent) {
    if (isProtectedBlock(e.block)) {
      e.isCancelled = true
    }
  }

  @EventHandler(ignoreCancelled = true)
  fun onEntityExplode(e: EntityExplodeEvent) {
    e.blockList().removeIf { isProtectedBlock(it) }
  }

  @EventHandler(ignoreCancelled = true)
  fun onBlockExplode(e: BlockExplodeEvent) {
    e.blockList().removeIf { isProtectedBlock(it) }
  }

  @EventHandler(ignoreCancelled = true)
  fun onPistonExtend(e: BlockPistonExtendEvent) {
    if (e.blocks.any { isProtectedBlock(it) || isProtectedBlock(it.getRelative(e.direction)) }) {
      e.isCancelled = true
    }
  }

  @EventHandler(ignoreCancelled = true)
  fun onPistonRetract(e: BlockPistonRetractEvent) {
    if (e.blocks.any { isProtectedBlock(it) || isProtectedBlock(it.getRelative(e.direction)) }) {
      e.isCancelled = true
    }
  }

  private val neighbors =
      arrayOf(
          BlockFace.NORTH,
          BlockFace.SOUTH,
          BlockFace.WEST,
          BlockFace.EAST,
          BlockFace.UP,
          BlockFace.DOWN,
      )

  private fun isProtectedBlock(block: Block): Boolean {
    val dm = SocialVotes.dataManager

    val world = block.world
    val name = world.name
    val x = block.x
    val y = block.y
    val z = block.z
    if (dm.registered(name, x, y, z)) return true
    // A moved sign can still carry a registered ID, even far from its old position.
    when (block.blockData) {
      is org.bukkit.block.data.type.Sign,
      is WallSign,
      is HangingSign,
      is WallHangingSign -> {
        val state = block.state as? Sign
        if (state != null && dm.readSignIdFromBlock(state)?.let(dm.signById::containsKey) == true)
            return true
      }
    }
    for (face in neighbors) {
      val nx = x + face.modX
      val ny = y + face.modY
      val nz = z + face.modZ
      if (!dm.registered(name, nx, ny, nz)) continue
      val signBlock = world.getBlockAt(nx, ny, nz)
      if (isAttachedBlock(signBlock, signBlock.blockData, block)) return true
    }
    return false
  }

  /** 看板の依存ブロックかどうかを判定 */
  private fun isAttachedBlock(
      signBlock: Block,
      data: BlockData,
      target: Block,
  ): Boolean {
    return when (data) {
      // 床置き看板
      is org.bukkit.block.data.type.Sign ->
          signBlock.getRelative(0, -1, 0).location == target.location

      // 壁看板
      is WallSign -> signBlock.getRelative(data.facing.oppositeFace).location == target.location

      // 吊り看板（天井）
      is HangingSign -> signBlock.getRelative(0, 1, 0).location == target.location

      // 壁吊り看板（横方向の支持ブロック）
      is WallHangingSign -> {
        val sideFaces =
            when (data.facing) {
              BlockFace.NORTH,
              BlockFace.SOUTH -> listOf(BlockFace.EAST, BlockFace.WEST)
              BlockFace.EAST,
              BlockFace.WEST -> listOf(BlockFace.NORTH, BlockFace.SOUTH)
              else -> listOf(BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST)
            }
        sideFaces.any { face -> signBlock.getRelative(face).location == target.location }
      }

      else -> false
    }
  }
}
