package io.oyasai.directstate.edit.replace

import io.oyasai.directstate.Permissions
import io.oyasai.directstate.edit.ToolItems
import io.oyasai.directstate.settings.PlayerSettingsStore
import java.util.UUID
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import net.minecraft.core.BlockPos
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.entity.decoration.ArmorStand
import net.minecraft.world.phys.Vec3
import org.bukkit.FluidCollisionMode
import org.bukkit.Server
import org.bukkit.attribute.Attribute
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.craftbukkit.CraftWorld
import org.bukkit.craftbukkit.entity.CraftPlayer
import org.bukkit.entity.Player
import org.bukkit.util.Vector

/**
 * ds replace 有効時、視線先（および視点移動の予測線）ブロックのこちら側に見えている非遮蔽な隣接座標へ
 * 最小サイズの透明な子供 ArmorStand をクライアント側だけに配置し、仮置きチラつきを抑制する。
 */
internal class ReplacePlacementGuard(
    private val server: Server,
    private val playerSettings: PlayerSettingsStore,
    private val tools: ToolItems,
    private val config: Config = Config(),
) {
    data class Config(
        val fastLookThreshold: Double = 2.0,
        val lookaheadTicks: Double = 1.5,
        val lineSteps: Int = 3,
        val lineThickness: Int = 1,
        val maxEntities: Int = 48,
    ) {
        companion object {
            fun fromSection(section: ConfigurationSection?): Config {
                if (section == null) return Config()
                return Config(
                    fastLookThreshold = section.getDouble("fast-look-threshold", 2.0).coerceAtLeast(0.0),
                    lookaheadTicks = section.getDouble("lookahead-ticks", 1.5).coerceIn(0.0, 5.0),
                    lineSteps = section.getInt("line-steps", 3).coerceIn(1, 6),
                    lineThickness = section.getInt("line-thickness", 1).coerceIn(0, 2),
                    maxEntities = section.getInt("max-entities", 48).coerceIn(1, 128),
                )
            }
        }
    }

    private data class PlayerGuardState(
        var worldId: UUID,
        val entities: MutableMap<BlockPos, Int> = HashMap(),
        var lastYaw: Float,
        var lastPitch: Float,
    )

    private val guards = HashMap<UUID, PlayerGuardState>()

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
                server.getPlayer(playerId)?.let { sendRemove(it, state.entities.values) }
                iterator.remove()
            }
        }
    }

    fun remove(player: Player) {
        val state = guards.remove(player.uniqueId) ?: return
        sendRemove(player, state.entities.values)
    }

    fun clear() {
        for ((playerId, state) in guards) {
            server.getPlayer(playerId)?.let { sendRemove(it, state.entities.values) }
        }
        guards.clear()
    }

    private fun updatePlayer(player: Player): Boolean {
        if (!shouldGuard(player)) {
            remove(player)
            return false
        }

        val eye = player.eyeLocation
        val world = player.world
        val yaw = eye.yaw
        val pitch = eye.pitch
        val existing = guards[player.uniqueId]

        var deltaYaw = 0f
        var deltaPitch = 0f
        var angularSpeed = 0.0
        if (existing != null && existing.worldId == world.uid) {
            deltaYaw = wrapDegrees(yaw - existing.lastYaw)
            deltaPitch = pitch - existing.lastPitch
            angularSpeed = hypot(deltaYaw.toDouble(), deltaPitch.toDouble())
        }

        val range =
            (player as? CraftPlayer)?.handle?.blockInteractionRange()
                ?: (player.getAttribute(Attribute.BLOCK_INTERACTION_RANGE)?.value ?: 4.5)

        val sourceBlocks = LinkedHashSet<Block>()
        val primary = world.rayTraceBlocks(eye, eye.direction, range, FluidCollisionMode.NEVER, false)
        val isMovingFast = angularSpeed >= config.fastLookThreshold
        if (primary?.hitBlock != null) {
            val hitBlock = primary.hitBlock!!
            sourceBlocks += hitBlock
            if (config.lineThickness > 0) {
                expandAlongSurface(hitBlock, primary.hitBlockFace, config.lineThickness, sourceBlocks)
            }
        }

        if (isMovingFast && config.lookaheadTicks > 0.0) {
            val steps = config.lineSteps
            for (i in 1..steps) {
                val t = (config.lookaheadTicks * i / steps).toFloat()
                val predictedYaw = yaw + deltaYaw * t
                val predictedPitch = (pitch + deltaPitch * t).coerceIn(-90f, 90f)
                val dir = directionFromAngles(predictedYaw, predictedPitch)
                val hit = world.rayTraceBlocks(eye, dir, range, FluidCollisionMode.NEVER, false) ?: continue
                val hitBlock = hit.hitBlock ?: continue
                sourceBlocks += hitBlock
                if (config.lineThickness > 0) {
                    expandAlongSurface(hitBlock, hit.hitBlockFace, config.lineThickness, sourceBlocks)
                }
            }
        }

        val desired = LinkedHashSet<BlockPos>()
        for (block in sourceBlocks) {
            if (desired.size >= config.maxEntities) break
            collectVisibleAdjacentPositions(block, eye.x, eye.y, eye.z, desired, config.maxEntities)
        }

        val state =
            if (existing != null && existing.worldId == world.uid) {
                existing.lastYaw = yaw
                existing.lastPitch = pitch
                existing
            } else {
                if (existing != null) sendRemove(player, existing.entities.values)
                PlayerGuardState(world.uid, HashMap(), yaw, pitch).also { guards[player.uniqueId] = it }
            }

        val toRemove = ArrayList<Int>()
        val entityIterator = state.entities.entries.iterator()
        while (entityIterator.hasNext()) {
            val (pos, entityId) = entityIterator.next()
            if (pos !in desired) {
                toRemove += entityId
                entityIterator.remove()
            }
        }
        if (toRemove.isNotEmpty()) {
            sendRemove(player, toRemove)
        }

        for (pos in desired) {
            if (pos !in state.entities) {
                val entityId = spawnGuard(player, pos) ?: continue
                state.entities[pos] = entityId
            }
        }
        return true
    }

    private fun expandAlongSurface(
        center: Block,
        face: BlockFace?,
        radius: Int,
        out: MutableSet<Block>,
    ) {
        val world = center.world
        val cx = center.x
        val cy = center.y
        val cz = center.z
        for (u in -radius..radius) {
            for (v in -radius..radius) {
                if (u == 0 && v == 0) continue
                val (ox, oy, oz) =
                    when (face) {
                        BlockFace.UP, BlockFace.DOWN -> Triple(u, 0, v)
                        BlockFace.NORTH, BlockFace.SOUTH -> Triple(u, v, 0)
                        BlockFace.EAST, BlockFace.WEST -> Triple(0, u, v)
                        else -> Triple(u, 0, v)
                    }
                val y = cy + oy
                if (y !in world.minHeight until world.maxHeight) continue
                val neighbor = world.getBlockAt(cx + ox, y, cz + oz)
                if (!neighbor.isPassable) {
                    out += neighbor
                }
            }
        }
    }

    private fun collectVisibleAdjacentPositions(
        block: Block,
        eyeX: Double,
        eyeY: Double,
        eyeZ: Double,
        out: MutableSet<BlockPos>,
        maxEntities: Int,
    ) {
        val world = block.world
        val bx = block.x
        val by = block.y
        val bz = block.z

        fun tryAdd(face: BlockFace) {
            if (out.size >= maxEntities) return
            val adj = block.getRelative(face)
            if (adj.y in world.minHeight until world.maxHeight && adj.isPassable) {
                out += BlockPos(adj.x, adj.y, adj.z)
            }
        }

        if (eyeX < bx) tryAdd(BlockFace.WEST)
        else if (eyeX > bx + 1.0) tryAdd(BlockFace.EAST)

        if (eyeY < by) tryAdd(BlockFace.DOWN)
        else if (eyeY > by + 1.0) tryAdd(BlockFace.UP)

        if (eyeZ < bz) tryAdd(BlockFace.NORTH)
        else if (eyeZ > bz + 1.0) tryAdd(BlockFace.SOUTH)
    }

    private fun shouldGuard(player: Player): Boolean {
        if (!player.isOnline || player.isDead || player.isSneaking) return false
        val settings = playerSettings.get(player.uniqueId)
        if (!settings.replacementEnabled || settings.itemlessModesDisabled || !settings.replacePlacementGuard) {
            return false
        }
        if (!Permissions.has(player, Permissions.REPLACE)) return false
        val item = player.inventory.itemInMainHand
        return item.type.isBlock && !item.type.isAir && !tools.isTool(item)
    }

    private fun spawnGuard(player: Player, pos: BlockPos): Int? {
        val craftPlayer = player as? CraftPlayer ?: return null
        val level = (player.world as? CraftWorld)?.handle ?: return null
        val x = pos.x + 0.5
        val y = pos.y + 0.46
        val z = pos.z + 0.5

        val entity = ArmorStand(EntityTypes.ARMOR_STAND, level)
        entity.setPos(x, y, z)
        entity.isInvisible = true
        entity.isSmall = true
        entity.isNoGravity = true
        entity.isSilent = true
        val scaleAttr = entity.getAttribute(Attributes.SCALE)
        scaleAttr?.baseValue = MIN_SCALE

        val addPacket = ClientboundAddEntityPacket(
            entity.id,
            entity.uuid,
            x,
            y,
            z,
            0.0f,
            0.0f,
            EntityTypes.ARMOR_STAND,
            0,
            Vec3.ZERO,
            0.0,
        )
        val data = entity.entityData.nonDefaultValues
        val dataPacket = ClientboundSetEntityDataPacket(entity.id, data ?: emptyList())

        val connection = craftPlayer.handle.connection
        connection.send(addPacket)
        connection.send(dataPacket)
        if (scaleAttr != null) {
            connection.send(ClientboundUpdateAttributesPacket(entity.id, listOf(scaleAttr)))
        }
        return entity.id
    }

    private fun sendRemove(player: Player, entityIds: Collection<Int>) {
        if (entityIds.isEmpty() || !player.isOnline) return
        val craftPlayer = player as? CraftPlayer ?: return
        craftPlayer.handle.connection.send(ClientboundRemoveEntitiesPacket(*entityIds.toIntArray()))
    }

    private fun wrapDegrees(degrees: Float): Float {
        var wrapped = degrees % 360f
        if (wrapped >= 180f) wrapped -= 360f
        if (wrapped < -180f) wrapped += 360f
        return wrapped
    }

    private fun directionFromAngles(yaw: Float, pitch: Float): Vector {
        val yawRad = Math.toRadians(yaw.toDouble())
        val pitchRad = Math.toRadians(pitch.toDouble())
        val cosPitch = cos(pitchRad)
        return Vector(-cosPitch * sin(yawRad), -sin(pitchRad), cosPitch * cos(yawRad))
    }

    private companion object {
        const val MIN_SCALE = 0.0625
    }
}
