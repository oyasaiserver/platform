package io.oyasai.directstate.phase

import io.oyasai.directstate.settings.PlayerSettings
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.minecraft.core.BlockPos
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.Display
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.attribute.Attribute
import org.bukkit.craftbukkit.entity.CraftPlayer
import org.bukkit.entity.Player
import java.util.UUID
import kotlin.math.floor

/** クリエイティブ建築向けの疑似スペクテイター(PhaseBuild)セッション管理とクライアント側透視バブル制御。 */
internal class PhaseManager(
    private val settings: (UUID) -> PlayerSettings,
) {
    private val sessions = HashMap<UUID, PhaseSession>()

    fun getOrCreateSession(player: Player): PhaseSession =
        sessions.computeIfAbsent(player.uniqueId, ::PhaseSession)

    fun isPhaseActive(player: Player): Boolean =
        sessions[player.uniqueId]?.enabled == true

    fun phasedBlockCount(player: Player): Int =
        sessions[player.uniqueId]?.phasedBlocks?.size ?: 0

    fun toggle(player: Player): Boolean {
        val session = getOrCreateSession(player)
        return if (session.enabled) {
            disable(player, notify = true)
            false
        } else {
            enable(player)
        }
    }

    fun enable(player: Player): Boolean {
        if (player.gameMode != GameMode.CREATIVE) {
            player.sendMessage(Component.text("[PhaseBuild] クリエイティブモードでのみ有効化できます。", NamedTextColor.RED))
            return false
        }

        val session = getOrCreateSession(player)
        if (session.enabled) {
            return true
        }

        val configured = settings(player.uniqueId)
        val scaleAttr = player.getAttribute(Attribute.SCALE)
        if (scaleAttr != null) {
            session.savedBaseScale = scaleAttr.baseValue
            scaleAttr.baseValue = configured.phaseScale
        }

        session.enabled = true
        val sp = (player as CraftPlayer).handle
        session.lastPosition = sp.position()
        sp.noPhysics = true

        // Enable flight automatically so the player doesn't immediately fall through the floor
        player.allowFlight = true
        player.isFlying = true
        sp.onUpdateAbilities()
        updatePhaseBubble(sp, session, configured)

        player.sendMessage(Component.text("PB ON", NamedTextColor.AQUA))
        return true
    }

    fun disable(player: Player, notify: Boolean) {
        val session = sessions[player.uniqueId]
        if (session == null || !session.enabled) {
            return
        }

        session.enabled = false
        restoreAllBlocks(player, session)

        val scaleAttr = player.getAttribute(Attribute.SCALE)
        if (scaleAttr != null) {
            scaleAttr.baseValue = session.savedBaseScale
        }

        val sp = (player as CraftPlayer).handle
        sp.noPhysics = sp.isSpectator

        if (notify) {
            player.sendMessage(Component.text("PB OFF", NamedTextColor.GRAY))
        }
    }

    fun isInsideSolidBlock(player: Player): Boolean {
        val sp = (player as CraftPlayer).handle
        val level = sp.level()
        val box = sp.boundingBox
        val minX = floor(box.minX).toInt()
        val minY = maxOf(level.minY, floor(box.minY).toInt())
        val maxY = minOf(level.maxY - 1, floor(box.maxY).toInt())
        val minZ = floor(box.minZ).toInt()
        val maxX = floor(box.maxX).toInt()
        val maxZ = floor(box.maxZ).toInt()

        val cursor = BlockPos.MutableBlockPos()
        for (x in minX..maxX) {
            for (y in minY..maxY) {
                for (z in minZ..maxZ) {
                    cursor.set(x, y, z)
                    if (!level.isLoaded(cursor)) {
                        continue
                    }
                    val state = level.getBlockState(cursor)
                    if (!state.isAir && !state.getCollisionShape(level, cursor).isEmpty) {
                        return true
                    }
                }
            }
        }
        return false
    }

    fun onFlightStateChanged(player: Player, flying: Boolean) {
        val session = sessions[player.uniqueId]
        if (session == null || !session.enabled) {
            return
        }
        val sp = (player as CraftPlayer).handle
        if (flying) {
            sp.noPhysics = true
            session.lastPosition = sp.position()
            updatePhaseBubble(sp, session, settings(player.uniqueId))
        } else {
            sp.noPhysics = false
            restoreAllBlocks(player, session)
        }
    }

    fun disableAll() {
        for (uuid in ArrayList(sessions.keys)) {
            val player = Bukkit.getPlayer(uuid)
            if (player != null && player.isOnline) {
                disable(player, notify = false)
            }
        }
        sessions.clear()
    }

    fun applyScale(player: Player, scale: Double) {
        val session = sessions[player.uniqueId] ?: return
        if (session.enabled) {
            val scaleAttr = player.getAttribute(Attribute.SCALE)
            if (scaleAttr != null) {
                scaleAttr.baseValue = scale
            }
        }
    }

    fun onGhostSettingChanged(player: Player, ghostEnabled: Boolean) {
        val session = sessions[player.uniqueId] ?: return
        if (session.enabled && !ghostEnabled) {
            // Immediately despawn existing ghost displays
            val sp = (player as CraftPlayer).handle
            val toRemove = ArrayList<Int>()
            for (entry in session.phasedBlocks.values) {
                if (entry.hasDisplay) {
                    toRemove.add(entry.displayEntityId)
                    entry.displayEntityId = -1
                }
            }
            if (toRemove.isNotEmpty()) {
                sp.connection.send(ClientboundRemoveEntitiesPacket(*toRemove.toIntArray()))
            }
        }
    }

    /**
     * Called on ServerTickStartEvent: keep noPhysics=true before movement packets & entity ticks,
     * and update each active player's client-side phase bubble.
     */
    fun onTickStart() {
        for (session in ArrayList(sessions.values)) {
            if (!session.enabled) {
                continue
            }
            val player = Bukkit.getPlayer(session.playerId)
            if (player == null || !player.isOnline) {
                session.enabled = false
                session.phasedBlocks.clear()
                continue
            }
            if (player.gameMode != GameMode.CREATIVE) {
                disable(player, notify = true)
                continue
            }

            val sp = (player as CraftPlayer).handle
            if (player.isFlying) {
                sp.noPhysics = true
                updatePhaseBubble(sp, session, settings(player.uniqueId))
            } else {
                sp.noPhysics = false
                if (session.phasedBlocks.isNotEmpty()) {
                    restoreAllBlocks(player, session)
                }
                session.lastPosition = sp.position()
            }
        }
    }

    /**
     * Called on ServerTickEndEvent: Player#tick() resets noPhysics = isSpectator() every tick,
     * so we re-apply noPhysics = true at tick end to ensure incoming move packets next tick
     * skip server-side solid-block collision checks.
     */
    fun onTickEnd() {
        for (session in sessions.values) {
            if (!session.enabled) {
                continue
            }
            val player = Bukkit.getPlayer(session.playerId)
            if (player == null || !player.isOnline) {
                continue
            }
            val sp = (player as CraftPlayer).handle
            sp.noPhysics = player.isFlying
        }
    }

    fun onBlockModified(location: Location) {
        val world = location.world ?: return
        val changedPos = BlockPos(location.blockX, location.blockY, location.blockZ)
        for (session in sessions.values) {
            if (!session.enabled) {
                continue
            }
            val entry = session.phasedBlocks[changedPos] ?: continue
            val player = Bukkit.getPlayer(session.playerId)
            if (player == null || !player.isOnline || player.world != world) {
                continue
            }
            // Drop from map so next tick cleanly re-evaluates the new block state
            val sp = (player as CraftPlayer).handle
            if (entry.hasDisplay) {
                sp.connection.send(ClientboundRemoveEntitiesPacket(entry.displayEntityId))
            }
            session.phasedBlocks.remove(changedPos)
        }
    }

    fun clearPlayerOnWorldChange(player: Player) {
        val session = sessions[player.uniqueId]
        if (session == null || !session.enabled) {
            return
        }
        // Old world blocks no longer exist on the client after dimension/world switch
        session.phasedBlocks.clear()
        val sp = (player as CraftPlayer).handle
        session.lastPosition = sp.position()
    }

    private fun updatePhaseBubble(sp: ServerPlayer, session: PhaseSession, configured: PlayerSettings) {
        val level = sp.level()
        val currentPos = sp.position()
        val lastPos = session.lastPosition
        val delta = if (lastPos != null) currentPos.subtract(lastPos) else Vec3.ZERO
        session.lastPosition = currentPos

        // Compute expanded bounding box around player + extra downward buffer + velocity lookahead
        val margin = configured.phaseMargin
        val base = sp.boundingBox
        val downPad = maxOf(margin, 0.55)
        val box = AABB(
            base.minX - margin,
            base.minY - downPad,
            base.minZ - margin,
            base.maxX + margin,
            base.maxY + margin,
            base.maxZ + margin,
        )

        val lookDx = (delta.x * session.lookahead).coerceIn(-MAX_LOOKAHEAD_OFFSET, MAX_LOOKAHEAD_OFFSET)
        val lookDy = (delta.y * session.lookahead).coerceIn(-MAX_LOOKAHEAD_OFFSET, MAX_LOOKAHEAD_OFFSET)
        val lookDz = (delta.z * session.lookahead).coerceIn(-MAX_LOOKAHEAD_OFFSET, MAX_LOOKAHEAD_OFFSET)
        val sweptBox = box.expandTowards(lookDx, lookDy, lookDz)

        val minX = floor(sweptBox.minX).toInt()
        val minY = maxOf(level.minY, floor(sweptBox.minY).toInt())
        val maxY = minOf(level.maxY - 1, floor(sweptBox.maxY).toInt())
        val minZ = floor(sweptBox.minZ).toInt()
        val maxX = floor(sweptBox.maxX).toInt()
        val maxZ = floor(sweptBox.maxZ).toInt()

        // Eye block position 
        val eyePos = sp.eyePosition
        val eyeBlockPos = BlockPos.containing(eyePos.x, eyePos.y, eyePos.z)

        val desired = HashSet<BlockPos>()
        val cursor = BlockPos.MutableBlockPos()
        for (x in minX..maxX) {
            for (y in minY..maxY) {
                for (z in minZ..maxZ) {
                    cursor.set(x, y, z)
                    if (!level.isLoaded(cursor)) {
                        continue
                    }
                    val state = level.getBlockState(cursor)
                    if (state.isAir || state.getCollisionShape(level, cursor).isEmpty) {
                        continue
                    }
                    desired.add(cursor.immutable())
                }
            }
        }

        val current = session.phasedBlocks
        val entitiesToRemove = ArrayList<Int>()

        // 1. Restore blocks that left the phase bubble
        val it = current.entries.iterator()
        while (it.hasNext()) {
            val (pos, ghost) = it.next()
            if (pos !in desired) {
                if (ghost.hasDisplay) {
                    entitiesToRemove.add(ghost.displayEntityId)
                }
                restoreSingleBlock(sp, level, pos)
                it.remove()
            }
        }

        // 2. Phase newly entered blocks & update eye-block ghost visibility
        for (pos in desired) {
            val isEyeBlock = pos == eyeBlockPos
            val shouldShowGhost = configured.phaseGhost && !isEyeBlock

            val existing = current[pos]
            if (existing == null) {
                // Turn real block into client-side AIR
                sp.connection.send(ClientboundBlockUpdatePacket(pos, Blocks.AIR.defaultBlockState()))

                val displayId = if (shouldShowGhost) {
                    spawnGhostDisplay(sp, level, pos, level.getBlockState(pos))
                } else {
                    -1
                }
                current[pos] = PhaseSession.GhostEntry(displayId)
            } else {
                // Toggle ghost display when camera enters/exits this exact block
                if (shouldShowGhost && !existing.hasDisplay) {
                    existing.displayEntityId = spawnGhostDisplay(sp, level, pos, level.getBlockState(pos))
                } else if (!shouldShowGhost && existing.hasDisplay) {
                    entitiesToRemove.add(existing.displayEntityId)
                    existing.displayEntityId = -1
                }
            }
        }

        if (entitiesToRemove.isNotEmpty()) {
            sp.connection.send(ClientboundRemoveEntitiesPacket(*entitiesToRemove.toIntArray()))
        }
    }

    private fun spawnGhostDisplay(sp: ServerPlayer, level: ServerLevel, pos: BlockPos, realState: BlockState): Int {
        val display = Display.BlockDisplay(EntityTypes.BLOCK_DISPLAY, level)
        display.setPos(pos.x.toDouble(), pos.y.toDouble(), pos.z.toDouble())
        display.setBlockState(realState)

        val addPacket = ClientboundAddEntityPacket(
            display.id,
            display.uuid,
            pos.x.toDouble(),
            pos.y.toDouble(),
            pos.z.toDouble(),
            0.0f,
            0.0f,
            EntityTypes.BLOCK_DISPLAY,
            0,
            Vec3.ZERO,
            0.0,
        )
        val data = display.entityData.nonDefaultValues
        val dataPacket = ClientboundSetEntityDataPacket(
            display.id,
            data ?: emptyList(),
        )

        sp.connection.send(addPacket)
        sp.connection.send(dataPacket)
        return display.id
    }

    private fun restoreSingleBlock(sp: ServerPlayer, level: ServerLevel, pos: BlockPos) {
        if (!level.isLoaded(pos)) {
            return
        }
        sp.connection.send(ClientboundBlockUpdatePacket(level, pos))
        val blockEntity = level.getBlockEntity(pos)
        if (blockEntity != null) {
            val updatePacket = blockEntity.updatePacket
            if (updatePacket != null) {
                sp.connection.send(updatePacket)
            }
        }
    }

    private fun restoreAllBlocks(player: Player, session: PhaseSession) {
        if (session.phasedBlocks.isEmpty()) {
            return
        }
        val sp = (player as CraftPlayer).handle
        val level = sp.level()
        val entitiesToRemove = ArrayList<Int>()

        for ((pos, ghost) in session.phasedBlocks) {
            if (ghost.hasDisplay) {
                entitiesToRemove.add(ghost.displayEntityId)
            }
            restoreSingleBlock(sp, level, pos)
        }
        if (entitiesToRemove.isNotEmpty()) {
            sp.connection.send(ClientboundRemoveEntitiesPacket(*entitiesToRemove.toIntArray()))
        }
        session.phasedBlocks.clear()
    }

    companion object {
        private const val MAX_LOOKAHEAD_OFFSET = 2.0
    }
}
