package io.oyasai.directstate.edit.replace

import io.oyasai.directstate.Permissions
import io.oyasai.directstate.edit.ToolItems
import io.oyasai.directstate.settings.PlayerSettingsStore
import java.util.UUID
import net.minecraft.core.BlockPos
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.entity.item.FallingBlockEntity
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.phys.Vec3
import org.bukkit.FluidCollisionMode
import org.bukkit.Server
import org.bukkit.attribute.Attribute
import org.bukkit.craftbukkit.CraftWorld
import org.bukkit.craftbukkit.entity.CraftPlayer
import org.bukkit.entity.Player

/**
 * ds replace 有効時、視線先の隣接ブロック座標にクライアント側だけの不可視 FallingBlockEntity を配置し、
 * クライアント予測による「一瞬ブロックが置かれる」チラつきを抑止する。
 */
internal class ReplacePlacementGuard(
    private val server: Server,
    private val playerSettings: PlayerSettingsStore,
    private val tools: ToolItems,
) {
  private data class GuardState(
      val entityId: Int,
      val worldId: UUID,
      val pos: BlockPos,
  )

  private val guards = HashMap<UUID, GuardState>()

  fun tick() {
    val activeIds = HashSet<UUID>()
    for (player in server.onlinePlayers) {
      if (updatePlayer(player)) {
        activeIds += player.uniqueId
      }
    }
    val iterator = guards.entries.iterator()
    while (iterator.hasNext()) {
      val (playerId, state) = iterator.next()
      if (playerId !in activeIds) {
        server.getPlayer(playerId)?.let { sendRemove(it, state.entityId) }
        iterator.remove()
      }
    }
  }

  fun remove(player: Player) {
    val state = guards.remove(player.uniqueId) ?: return
    sendRemove(player, state.entityId)
  }

  fun clear() {
    for ((playerId, state) in guards) {
      server.getPlayer(playerId)?.let { sendRemove(it, state.entityId) }
    }
    guards.clear()
  }

  private fun updatePlayer(player: Player): Boolean {
    if (!shouldGuard(player)) {
      remove(player)
      return false
    }

    val range =
        (player as? CraftPlayer)?.handle?.blockInteractionRange()
            ?: (player.getAttribute(Attribute.BLOCK_INTERACTION_RANGE)?.value ?: 4.5)
    val ray = player.rayTraceBlocks(range, FluidCollisionMode.NEVER)
    val hitBlock = ray?.hitBlock
    val hitFace = ray?.hitBlockFace
    if (hitBlock == null || hitFace == null) {
      remove(player)
      return false
    }

    val adjacent = hitBlock.getRelative(hitFace)
    val targetPos = BlockPos(adjacent.x, adjacent.y, adjacent.z)
    val worldId = adjacent.world.uid
    val current = guards[player.uniqueId]
    if (current != null && current.worldId == worldId && current.pos == targetPos) {
      return true
    }

    if (current != null) {
      sendRemove(player, current.entityId)
    }
    val entityId = spawnGuard(player, targetPos)
    if (entityId != null) {
      guards[player.uniqueId] = GuardState(entityId, worldId, targetPos)
      return true
    }
    guards.remove(player.uniqueId)
    return false
  }

  private fun shouldGuard(player: Player): Boolean {
    if (!player.isOnline || player.isDead || player.isSneaking) return false
    val settings = playerSettings.get(player.uniqueId)
    if (
        !settings.replacementEnabled ||
            settings.itemlessModesDisabled ||
            !settings.replacePlacementGuard
    )
        return false
    if (!Permissions.has(player, Permissions.REPLACE)) return false
    val item = player.inventory.itemInMainHand
    return item.type.isBlock && !item.type.isAir && !tools.isTool(item)
  }

  private fun spawnGuard(player: Player, pos: BlockPos): Int? {
    val craftPlayer = player as? CraftPlayer ?: return null
    val level = (player.world as? CraftWorld)?.handle ?: return null
    val x = pos.x + 0.5
    val y = pos.y + 0.01
    val z = pos.z + 0.5

    val entity = FallingBlockEntity(EntityTypes.FALLING_BLOCK, level)
    entity.setPos(x, y, z)
    entity.isNoGravity = true
    entity.isSilent = true

    val addPacket =
        ClientboundAddEntityPacket(
            entity.id,
            entity.uuid,
            x,
            y,
            z,
            0.0f,
            0.0f,
            EntityTypes.FALLING_BLOCK,
            Block.getId(Blocks.LIGHT.defaultBlockState()),
            Vec3.ZERO,
            0.0,
        )
    val data = entity.entityData.nonDefaultValues
    val dataPacket = ClientboundSetEntityDataPacket(entity.id, data ?: emptyList())

    val connection = craftPlayer.handle.connection
    connection.send(addPacket)
    connection.send(dataPacket)
    return entity.id
  }

  private fun sendRemove(player: Player, entityId: Int) {
    val craftPlayer = player as? CraftPlayer ?: return
    if (!player.isOnline) return
    craftPlayer.handle.connection.send(ClientboundRemoveEntitiesPacket(entityId))
  }
}
