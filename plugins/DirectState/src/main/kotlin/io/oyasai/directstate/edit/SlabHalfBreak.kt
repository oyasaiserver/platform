package io.oyasai.directstate.edit

import io.oyasai.directstate.settings.PlayerSettingsStore
import org.bukkit.FluidCollisionMode
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.Particle
import org.bukkit.SoundCategory
import org.bukkit.attribute.Attribute
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.type.Slab
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.util.RayTraceResult
import org.bukkit.util.Vector

/** 2段ハーフブロック破壊時に、叩いた半分だけを壊してもう半分を残す。 */
internal class SlabHalfBreak(
    private val playerSettings: PlayerSettingsStore,
    private val tools: ToolItems,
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
    private val applyEdit: (Player, Block, BlockData) -> Boolean = { _, block, data ->
      block.setBlockData(data, false)
      true
    },
) : Listener {
  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun onBlockBreak(event: BlockBreakEvent) {
    val player = event.player
    if (player.gameMode != GameMode.SURVIVAL && player.gameMode != GameMode.CREATIVE) return
    val settings = playerSettings.get(player.uniqueId)
    if (!settings.slabHalfBreak || settings.itemlessModesDisabled) return
    if (tools.isTool(player.inventory.itemInMainHand)) return

    val block = event.block
    val data = block.blockData as? Slab ?: return
    if (data.type != Slab.Type.DOUBLE) return

    val eye = player.eyeLocation
    val rawDir = eye.direction
    if (rawDir.lengthSquared() < 1e-8) return
    val dir = rawDir.clone().normalize()
    val reach = blockReach(player) + REACH_TOLERANCE

    val blockHit = rayTraceBlock(player, eye, dir, reach)?.takeIf { it.hitBlock == block }
    val hit = blockHit ?: block.boundingBox.rayTrace(eye.toVector(), dir, reach) ?: return
    val remaining = remainingType(hit.hitBlockFace, hit.hitPosition.y - block.y)
    val updated = (data.clone() as Slab).apply { type = remaining }

    if (!applyEdit(player, block, updated)) return
    event.isCancelled = true

    val center = block.location.add(0.5, 0.5, 0.5)
    val world = block.world
    if (player.gameMode == GameMode.SURVIVAL && event.isDropItems) {
      world.dropItemNaturally(center, ItemStack(data.material, 1))
    }
    world.spawnParticle(Particle.BLOCK, center, 8, 0.28, 0.28, 0.28, data)
    val sg = data.soundGroup
    world.playSound(
        center,
        sg.breakSound,
        SoundCategory.BLOCKS,
        (sg.volume + 1.0f) / 2.0f,
        sg.pitch * 0.8f,
    )
  }

  private fun blockReach(player: Player): Double =
      (player.getAttribute(Attribute.BLOCK_INTERACTION_RANGE)?.value ?: 4.5) +
          if (player.gameMode == GameMode.CREATIVE) 0.5 else 0.0

  internal companion object {
    private const val REACH_TOLERANCE = 1.5

    /** ヒット面とブロック内Y座標 (0.0..1.0) から、残すハーフブロックの半分を返す。 */
    fun remainingType(hitFace: BlockFace?, localY: Double): Slab.Type =
        when (hitFace) {
          BlockFace.UP -> Slab.Type.BOTTOM
          BlockFace.DOWN -> Slab.Type.TOP
          else -> if (localY >= 0.5) Slab.Type.BOTTOM else Slab.Type.TOP
        }
  }
}
