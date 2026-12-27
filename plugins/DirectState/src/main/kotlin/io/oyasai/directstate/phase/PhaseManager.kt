package io.oyasai.directstate.phase

import com.mojang.math.Transformation
import io.oyasai.directstate.Permissions
import io.oyasai.directstate.settings.PlayerSettings
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.network.protocol.Packet
import net.minecraft.network.protocol.game.ClientGamePacketListener
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket
import net.minecraft.network.protocol.game.ClientboundBundlePacket
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket
import net.minecraft.network.protocol.game.ServerboundUseItemPacket
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.util.Brightness
import net.minecraft.world.entity.Display
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.entity.Pose as NmsPose
import net.minecraft.world.item.BlockItem
import net.minecraft.world.level.BlockGetter
import net.minecraft.world.level.ClipContext
import net.minecraft.world.level.EmptyBlockGetter
import net.minecraft.world.level.LightLayer
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.HitResult
import net.minecraft.world.phys.Vec3
import net.minecraft.world.phys.shapes.BooleanOp
import net.minecraft.world.phys.shapes.CollisionContext
import net.minecraft.world.phys.shapes.Shapes
import org.bukkit.Bukkit
import org.bukkit.FluidCollisionMode
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.attribute.Attribute
import org.bukkit.block.Block
import org.bukkit.block.data.BlockData
import org.bukkit.craftbukkit.block.data.CraftBlockData
import org.bukkit.craftbukkit.entity.CraftPlayer
import org.bukkit.entity.Player
import org.bukkit.entity.Pose as BukkitPose
import org.bukkit.util.RayTraceResult
import org.bukkit.util.Vector
import org.joml.Quaternionf
import org.joml.Vector3f

/** クリエイティブ建築向けの疑似スペクテイター(PhaseBuild)セッション管理とクライアント側透視バブル制御。 */
internal class PhaseManager(
    private val settings: (UUID) -> PlayerSettings,
    private val writePhaseEnabled: (Player, Boolean) -> Unit,
    private val hasPermission: (Player) -> Boolean = { Permissions.has(it, Permissions.PHASE) },
) {
  constructor(settings: (UUID) -> PlayerSettings) : this(settings, { _, _ -> })

  private val sessions = ConcurrentHashMap<UUID, PhaseSession>()
  private val activePlayers: MutableSet<UUID> = ConcurrentHashMap.newKeySet()
  private val dirtyBubblePlayers: MutableSet<UUID> = ConcurrentHashMap.newKeySet()
  private val pendingGhostRefresh = ConcurrentHashMap<UUID, MutableSet<BlockPos>>()
  private val pendingRePhase = ConcurrentHashMap<UUID, MutableSet<BlockPos>>()

  internal class RetargetedUse(
      val packet: ServerboundUseItemOnPacket,
      val targetBlock: Block,
      val syncOriginalGhost: () -> Unit,
  )

  fun getOrCreateSession(player: Player): PhaseSession =
      sessions.computeIfAbsent(player.uniqueId, ::PhaseSession)

  fun isPhaseActive(player: Player): Boolean = sessions[player.uniqueId]?.enabled == true

  /** Netty IOスレッドからも安全に参照できるPhaseBuild有効判定。 */
  fun isPhaseActiveAsync(playerId: UUID): Boolean = playerId in activePlayers

  fun phasedBlockCount(player: Player): Int = sessions[player.uniqueId]?.phasedBlocks?.size ?: 0

  fun toggle(player: Player): Boolean {
    val session = getOrCreateSession(player)
    return if (session.enabled) {
      disable(player, notify = true, persist = true)
      false
    } else {
      enable(player, notify = true, persist = true, forceFlight = true)
    }
  }

  /** 保存済み設定・権限・ゲームモード・一括停止に応じて実行時セッションを同期する。 */
  fun syncPlayer(player: Player, targetGameMode: GameMode = player.gameMode) {
    val configured = settings(player.uniqueId)
    val wantActive =
        configured.phaseEnabled &&
            !configured.itemlessModesDisabled &&
            hasPermission(player) &&
            targetGameMode == GameMode.CREATIVE
    if (wantActive) {
      if (!isPhaseActive(player)) {
        enable(
            player,
            notify = false,
            persist = false,
            forceFlight = false,
            targetGameMode = targetGameMode,
        )
      }
    } else if (isPhaseActive(player)) {
      disable(player, notify = false, persist = false)
    }
  }

  fun enable(
      player: Player,
      notify: Boolean = true,
      persist: Boolean = true,
      forceFlight: Boolean = true,
      targetGameMode: GameMode = player.gameMode,
  ): Boolean {
    if (targetGameMode != GameMode.CREATIVE) {
      if (notify) {
        player.sendMessage(Component.text("[PhaseBuild] クリエイティブモードでのみ有効化できます。", NamedTextColor.RED))
      }
      return false
    }

    val session = getOrCreateSession(player)
    if (session.enabled) {
      if (persist) writePhaseEnabled(player, true)
      return true
    }

    val configured = settings(player.uniqueId)
    if (configured.itemlessModesDisabled) {
      if (notify) {
        player.sendMessage(
            Component.text("[PhaseBuild] DSが一括停止中です。/ds toggle で有効化してください。", NamedTextColor.RED)
        )
      }
      return false
    }
    val scaleAttr = player.getAttribute(Attribute.SCALE)
    if (scaleAttr != null) {
      session.savedBaseScale = scaleAttr.baseValue
      val effectiveScale = resolveEffectiveScale(session.savedBaseScale, configured.phaseScale)
      if (abs(scaleAttr.baseValue - effectiveScale) > 1e-6) {
        scaleAttr.baseValue = effectiveScale
      }
    }

    session.enabled = true
    session.stationaryTicks = 0
    activePlayers.add(player.uniqueId)
    if (persist) {
      writePhaseEnabled(player, true)
    }

    if (player.javaClass.name.contains("CraftPlayer")) {
      enableCraftRuntime(player, session, configured, forceFlight)
    }

    if (notify) {
      player.sendMessage(Component.text("PB ON", NamedTextColor.AQUA))
    }
    return true
  }

  private fun enableCraftRuntime(
      player: Player,
      session: PhaseSession,
      configured: PlayerSettings,
      forceFlight: Boolean,
  ) {
    val sp = (player as CraftPlayer).handle
    session.lastPosition = sp.position()
    val shouldFly = forceFlight || player.isFlying || isInsideSolidBlock(player)
    player.allowFlight = true
    if (shouldFly) {
      player.isFlying = true
      sp.noPhysics = true
      sp.isSwimming = false
      sp.onUpdateAbilities()
      lockStandingPose(player, sp)
      updatePhaseBubble(sp, session, configured)
    } else {
      sp.noPhysics = false
      sp.onUpdateAbilities()
    }
  }

  fun disable(player: Player, notify: Boolean, persist: Boolean = true) {
    if (persist) {
      writePhaseEnabled(player, false)
    }
    val session = sessions[player.uniqueId]
    if (session == null || !session.enabled) {
      return
    }

    session.enabled = false
    session.stationaryTicks = 0
    activePlayers.remove(player.uniqueId)
    dirtyBubblePlayers.remove(player.uniqueId)
    pendingGhostRefresh.remove(player.uniqueId)
    pendingRePhase.remove(player.uniqueId)
    restoreAllBlocks(player, session)

    val scaleAttr = player.getAttribute(Attribute.SCALE)
    if (scaleAttr != null && abs(scaleAttr.baseValue - session.savedBaseScale) > 1e-6) {
      scaleAttr.baseValue = session.savedBaseScale
    }

    if (player.javaClass.name.contains("CraftPlayer")) {
      disableCraftRuntime(player)
    }

    if (notify) {
      player.sendMessage(Component.text("PB OFF", NamedTextColor.GRAY))
    }
  }

  private fun disableCraftRuntime(player: Player) {
    val sp = (player as CraftPlayer).handle
    unlockPose(sp)
    sp.noPhysics = sp.isSpectator
  }

  fun isInsideSolidBlock(player: Player): Boolean {
    val sp = (player as CraftPlayer).handle
    val level = sp.level()
    val box = standingBoundingBox(sp, sp.position())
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
    session.stationaryTicks = 0
    if (flying) {
      sp.noPhysics = true
      sp.isSwimming = false
      lockStandingPose(player, sp)
      session.lastPosition = sp.position()
      updatePhaseBubble(sp, session, settings(player.uniqueId))
    } else {
      sp.noPhysics = false
      unlockPose(sp)
      restoreAllBlocks(player, session)
    }
  }

  fun disableAll() {
    for (uuid in ArrayList(sessions.keys)) {
      val player = Bukkit.getPlayer(uuid)
      if (player != null && player.isOnline) {
        disable(player, notify = false, persist = false)
      }
    }
    sessions.clear()
    activePlayers.clear()
    dirtyBubblePlayers.clear()
    pendingGhostRefresh.clear()
    pendingRePhase.clear()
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
    if (!session.enabled) return
    if (!ghostEnabled) {
      // Immediately despawn existing ghost displays
      val craft = player as? CraftPlayer ?: return
      val sp = craft.handle
      val toRemove = ArrayList<Int>()
      for (entry in session.phasedBlocks.values) {
        if (entry.hasDisplay) {
          toRemove.add(entry.displayEntityId)
          entry.displayEntityId = -1
          entry.stateHash = 0
        }
      }
      if (toRemove.isNotEmpty()) {
        sp.connection.send(ClientboundRemoveEntitiesPacket(*toRemove.toIntArray()))
      }
    } else if (player.isFlying) {
      dirtyBubblePlayers.add(player.uniqueId)
    }
  }

  /**
   * Called on ServerTickStartEvent: keep noPhysics=true before movement packets & entity ticks, and
   * update each active player's client-side phase bubble.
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
        session.phasedPositions.clear()
        activePlayers.remove(session.playerId)
        dirtyBubblePlayers.remove(session.playerId)
        pendingGhostRefresh.remove(session.playerId)
        pendingRePhase.remove(session.playerId)
        continue
      }
      if (
          player.gameMode != GameMode.CREATIVE ||
              settings(player.uniqueId).itemlessModesDisabled ||
              !hasPermission(player)
      ) {
        disable(player, notify = player.gameMode != GameMode.CREATIVE, persist = false)
        continue
      }

      val sp = (player as CraftPlayer).handle
      if (player.isFlying) {
        sp.noPhysics = true
        sp.isSwimming = false
        lockStandingPose(player, sp)
        flushPendingPackets(sp, session, settings(player.uniqueId))
        updatePhaseBubble(sp, session, settings(player.uniqueId))
      } else {
        sp.noPhysics = false
        unlockPose(sp)
        session.stationaryTicks = 0
        pendingGhostRefresh.remove(session.playerId)
        pendingRePhase.remove(session.playerId)
        if (session.phasedBlocks.isNotEmpty()) {
          restoreAllBlocks(player, session)
        }
        session.lastPosition = sp.position()
      }
    }
  }

  /**
   * Called on ServerTickEndEvent: Player#tick() resets noPhysics = isSpectator() every tick, so we
   * re-apply noPhysics = true at tick end to ensure incoming move packets next tick skip
   * server-side solid-block collision checks.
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
      val flying = player.isFlying
      sp.noPhysics = flying
      if (flying) {
        sp.isSwimming = false
        val configured = settings(player.uniqueId)
        flushPendingPackets(sp, session, configured)
        if (dirtyBubblePlayers.remove(session.playerId)) {
          updatePhaseBubble(sp, session, configured)
        }
      }
    }
    dirtyBubblePlayers.clear()
  }

  fun onBlockPlaced(player: Player, location: Location) {
    onBlockModified(location)
    if (isPhaseActive(player) && player.isFlying) {
      dirtyBubblePlayers.add(player.uniqueId)
    }
  }

  /** PhaseBuild飛行中はプレイヤー自身の体との重なりによる設置拒否を解除する。 */
  fun canBuildThroughSelf(player: Player, block: Block, blockData: BlockData): Boolean {
    if (!isPhaseActive(player) || !player.isFlying) {
      return false
    }
    return canPlaceIgnoringSelf(player, block, blockData)
  }

  /** PhaseBuild飛行中は目線付近の非表示透視ブロック（Ghost OFF時は全透視ブロック）を除外してレイキャストする。 */
  fun rayTraceBlock(
      player: Player,
      origin: Location,
      direction: Vector,
      maxDistance: Double,
  ): RayTraceResult? {
    val world = origin.world ?: return null
    val session = sessions[player.uniqueId]
    if (session == null || !session.enabled || !player.isFlying) {
      return world.rayTraceBlocks(origin, direction, maxDistance, FluidCollisionMode.NEVER, false)
    }
    val eye = player.eyeLocation
    val eyeX = floor(eye.x).toInt()
    val eyeY = floor(eye.y).toInt()
    val eyeZ = floor(eye.z).toInt()
    val ghostEnabled = settings(player.uniqueId).phaseGhost
    return world.rayTraceBlocks(origin, direction, maxDistance, FluidCollisionMode.NEVER, false) {
        block ->
      if (block.x == eyeX && block.y == eyeY && block.z == eyeZ) {
        false
      } else {
        val entry = session.phasedBlocks[BlockPos(block.x, block.y, block.z)]
        if (entry == null) true else ghostEnabled && entry.hasDisplay
      }
    }
  }

  /** Netty IOスレッドから呼ばれる送信パケット処理。 透視中ブロックに対する通常のブロック更新でクライアント側が固体へ戻り、押し戻しやズレが起きるのを防ぐ。 */
  fun handleOutboundPacket(player: Player, msg: Any): Any {
    val session = sessions[player.uniqueId] ?: return msg
    if (!session.enabled || session.phasedPositions.isEmpty()) return msg
    return rewriteOutboundPacket(player.uniqueId, session, msg)
  }

  private fun rewriteOutboundPacket(playerId: UUID, session: PhaseSession, msg: Any): Any {
    if (msg is ClientboundBundlePacket) {
      var changed = false
      val rewritten = ArrayList<Packet<in ClientGamePacketListener>>()
      for (sub in msg.subPackets()) {
        val next = rewriteOutboundPacket(playerId, session, sub)
        if (next !== sub) changed = true
        @Suppress("UNCHECKED_CAST") rewritten.add(next as Packet<in ClientGamePacketListener>)
      }
      return if (changed) ClientboundBundlePacket(rewritten) else msg
    }
    if (msg is ClientboundBlockUpdatePacket) {
      val pos = msg.pos
      if (pos in session.phasedPositions) {
        val state = msg.blockState
        if (state.isAir) {
          return msg
        }
        if (isPhaseableState(state)) {
          pendingGhostRefresh
              .computeIfAbsent(playerId) { ConcurrentHashMap.newKeySet() }
              .add(pos.immutable())
          return ClientboundBlockUpdatePacket(pos, Blocks.AIR.defaultBlockState())
        } else {
          pendingGhostRefresh
              .computeIfAbsent(playerId) { ConcurrentHashMap.newKeySet() }
              .add(pos.immutable())
          return msg
        }
      }
    }
    if (msg is ClientboundSectionBlocksUpdatePacket) {
      val hits = ArrayList<BlockPos>()
      msg.runUpdates { pos, _ ->
        if (pos in session.phasedPositions) {
          hits.add(pos.immutable())
        }
      }
      if (hits.isNotEmpty()) {
        pendingRePhase.computeIfAbsent(playerId) { ConcurrentHashMap.newKeySet() }.addAll(hits)
      }
    }
    return msg
  }

  private fun flushPendingPackets(
      sp: ServerPlayer,
      session: PhaseSession,
      configured: PlayerSettings,
  ) {
    val level = sp.level()
    val rePhase = pendingRePhase.remove(session.playerId)
    val refresh = pendingGhostRefresh.remove(session.playerId)
    if (rePhase.isNullOrEmpty() && refresh.isNullOrEmpty()) return

    val eyePos = sp.eyePosition
    val toRemove = ArrayList<Int>()

    if (rePhase != null) {
      for (pos in rePhase) {
        val entry = session.phasedBlocks[pos] ?: continue
        if (!level.isLoaded(pos)) continue
        val state = level.getBlockState(pos)
        if (!shouldPhaseBlock(level, pos, state)) {
          if (entry.hasDisplay) toRemove.add(entry.displayEntityId)
          session.phasedPositions.remove(pos)
          session.phasedBlocks.remove(pos)
          continue
        }
        sp.connection.send(ClientboundBlockUpdatePacket(pos, Blocks.AIR.defaultBlockState()))
        updateGhostDisplayForState(sp, level, pos, state, entry, configured, eyePos, toRemove)
      }
    }
    if (refresh != null) {
      for (pos in refresh) {
        val entry = session.phasedBlocks[pos] ?: continue
        if (!level.isLoaded(pos)) continue
        val state = level.getBlockState(pos)
        if (!shouldPhaseBlock(level, pos, state)) {
          if (entry.hasDisplay) toRemove.add(entry.displayEntityId)
          session.phasedPositions.remove(pos)
          session.phasedBlocks.remove(pos)
          continue
        }
        updateGhostDisplayForState(sp, level, pos, state, entry, configured, eyePos, toRemove)
      }
    }
    if (toRemove.isNotEmpty()) {
      sp.connection.send(ClientboundRemoveEntitiesPacket(*toRemove.toIntArray()))
    }
  }

  private fun updateGhostDisplayForState(
      sp: ServerPlayer,
      level: ServerLevel,
      pos: BlockPos,
      realState: BlockState,
      entry: PhaseSession.GhostEntry,
      configured: PlayerSettings,
      eyePos: Vec3,
      toRemove: MutableList<Int>,
  ) {
    val shouldShow =
        configured.phaseGhost && !isNearEye(eyePos.x, eyePos.y, eyePos.z, pos.x, pos.y, pos.z)
    val stateHash = realState.hashCode()
    if (!shouldShow) {
      if (entry.hasDisplay) {
        toRemove.add(entry.displayEntityId)
        entry.displayEntityId = -1
        entry.stateHash = 0
      }
    } else if (!entry.hasDisplay || entry.stateHash != stateHash) {
      if (entry.hasDisplay) {
        toRemove.add(entry.displayEntityId)
      }
      entry.displayEntityId = spawnGhostDisplay(sp, level, pos, realState)
      entry.stateHash = stateHash
    }
  }

  /** クライアント側でAIR化されているphasedBlock（下半身が埋まっているブロック等）が 視線上の元ターゲットより手前にある場合、そのブロックへのクリックに差し替える。 */
  fun retargetUseItemOn(player: Player, packet: ServerboundUseItemOnPacket): RetargetedUse? {
    val session = sessions[player.uniqueId] ?: return null
    if (!session.enabled || !player.isFlying || session.phasedBlocks.isEmpty()) {
      return null
    }
    if (!settings(player.uniqueId).phaseGhost) {
      return null
    }
    val sp = (player as CraftPlayer).handle
    val eyePos = sp.eyePosition
    val lookVec = sp.getViewVector(1.0f)
    val hit = raycastPhasedTarget(sp, session, eyePos, lookVec) ?: return null

    val origHit = packet.hitResult
    if (hit.blockPos == origHit.blockPos) {
      return null
    }
    val hitDistSq = hit.location.distanceToSqr(eyePos)
    val origDistSq = origHit.location.distanceToSqr(eyePos)
    if (hitDistSq >= origDistSq - 1e-4) {
      return null
    }

    val replaced = ServerboundUseItemOnPacket(packet.hand, hit, packet.sequence, packet.timestamp)
    val targetBlock = player.world.getBlockAt(hit.blockPos.x, hit.blockPos.y, hit.blockPos.z)
    val origPos = origHit.blockPos
    val origPlacedPos = origPos.relative(origHit.direction)
    return RetargetedUse(replaced, targetBlock) {
      val level = sp.level()
      if (origPos !in session.phasedBlocks) {
        restoreSingleBlock(sp, level, origPos)
      }
      if (origPlacedPos !in session.phasedBlocks) {
        restoreSingleBlock(sp, level, origPlacedPos)
      }
    }
  }

  /**
   * 空中右クリック（ServerboundUseItemPacket）時に視線上にphasedBlockがあれば
   * ブロック設置クリック（ServerboundUseItemOnPacket）へ差し替える。
   */
  fun retargetUseItem(player: Player, packet: ServerboundUseItemPacket): RetargetedUse? {
    val session = sessions[player.uniqueId] ?: return null
    if (!session.enabled || !player.isFlying || session.phasedBlocks.isEmpty()) {
      return null
    }
    if (!settings(player.uniqueId).phaseGhost) {
      return null
    }
    val sp = (player as CraftPlayer).handle
    val held = sp.getItemInHand(packet.hand)
    if (held.isEmpty || held.item !is BlockItem) {
      return null
    }
    val eyePos = sp.eyePosition
    val lookVec = Vec3.directionFromRotation(packet.xRot, packet.yRot)
    val hit = raycastPhasedTarget(sp, session, eyePos, lookVec) ?: return null

    val replaced = ServerboundUseItemOnPacket(packet.hand, hit, packet.sequence, packet.timestamp)
    val targetBlock = player.world.getBlockAt(hit.blockPos.x, hit.blockPos.y, hit.blockPos.z)
    return RetargetedUse(replaced, targetBlock) {}
  }

  /**
   * サーバー側ワールドに対して視線レイキャストを行い、目線ブロック(eyeBlockPos)を除いて
   * 最初にヒットしたブロックがphasedBlocksに含まれていればそのBlockHitResultを返す。
   */
  private fun raycastPhasedTarget(
      sp: ServerPlayer,
      session: PhaseSession,
      eyePos: Vec3,
      lookVec: Vec3,
  ): BlockHitResult? {
    val level = sp.level()
    val reach = sp.blockInteractionRange()
    val endPos = eyePos.add(lookVec.scale(reach))
    val eyeBlockPos = BlockPos.containing(eyePos.x, eyePos.y, eyePos.z)
    val clipContext =
        ClipContext(eyePos, endPos, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, sp)

    val firstHit =
        BlockGetter.traverseBlocks<BlockHitResult, ClipContext>(
            eyePos,
            endPos,
            clipContext,
            { ctx, pos ->
              val phasedEntry = session.phasedBlocks[pos]
              if (
                  pos == eyeBlockPos ||
                      !level.isLoaded(pos) ||
                      (phasedEntry != null && !phasedEntry.hasDisplay)
              ) {
                null
              } else {
                val state = level.getBlockState(pos)
                if (state.isAir) {
                  null
                } else {
                  val shape = ctx.getBlockShape(state, level, pos)
                  level.clipWithInteractionOverride(eyePos, endPos, pos, shape, state)
                }
              }
            },
            {
              val diff = eyePos.subtract(endPos)
              BlockHitResult.miss(
                  endPos,
                  Direction.getApproximateNearest(diff.x, diff.y, diff.z),
                  BlockPos.containing(endPos),
              )
            },
        )

    if (firstHit.type != HitResult.Type.BLOCK) {
      return null
    }
    return if (firstHit.blockPos in session.phasedBlocks) firstHit else null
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
      session.phasedPositions.remove(changedPos)
      session.phasedBlocks.remove(changedPos)
      if (player.isFlying) {
        dirtyBubblePlayers.add(session.playerId)
      }
    }
  }

  fun clearPlayerOnWorldChange(player: Player) {
    val session = sessions[player.uniqueId]
    if (session == null || !session.enabled) {
      return
    }
    // Old world blocks no longer exist on the client after dimension/world switch
    session.phasedBlocks.clear()
    session.phasedPositions.clear()
    pendingGhostRefresh.remove(player.uniqueId)
    pendingRePhase.remove(player.uniqueId)
    session.stationaryTicks = 0
    val sp = (player as CraftPlayer).handle
    session.lastPosition = sp.position()
  }

  private fun lockStandingPose(player: Player, sp: ServerPlayer) {
    if (!sp.fixedPose || sp.pose != NmsPose.STANDING) {
      player.setPose(BukkitPose.STANDING, true)
    }
  }

  private fun unlockPose(sp: ServerPlayer) {
    if (sp.fixedPose) {
      sp.fixedPose = false
    }
  }

  private fun standingBoundingBox(sp: ServerPlayer, pos: Vec3): AABB =
      sp.getDimensions(NmsPose.STANDING).makeBoundingBox(pos)

  private fun updatePhaseBubble(
      sp: ServerPlayer,
      session: PhaseSession,
      configured: PlayerSettings,
  ) {
    val level = sp.level()
    val currentPos = sp.position()
    val lastPos = session.lastPosition
    val delta = if (lastPos != null) currentPos.subtract(lastPos) else Vec3.ZERO
    session.lastPosition = currentPos

    val input = sp.lastClientInput
    val moveInput =
        MoveInput(
            forward = input.forward(),
            backward = input.backward(),
            left = input.left(),
            right = input.right(),
            jump = input.jump(),
            shift = input.shift(),
            sprint = input.sprint(),
        )
    val moving = isMoving(delta.x, delta.y, delta.z, moveInput)
    session.stationaryTicks =
        if (moving) 0 else minOf(session.stationaryTicks + 1, STATIONARY_DELAY_TICKS)
    val stationary = session.stationaryTicks >= STATIONARY_DELAY_TICKS

    val base = standingBoundingBox(sp, currentPos)
    val speedScale = (sp.abilities.flyingSpeed / DEFAULT_FLY_SPEED).toDouble().coerceIn(0.5, 5.0)
    val sweptBox =
        computePhaseBubble(
            base = BubbleBox(base.minX, base.minY, base.minZ, base.maxX, base.maxY, base.maxZ),
            dx = delta.x,
            dy = delta.y,
            dz = delta.z,
            input = moveInput,
            yawDegrees = sp.yRot,
            margin = configured.phaseMargin,
            lookahead = session.lookahead,
            stationary = stationary,
            speedScale = speedScale,
        )

    val minX = floor(sweptBox.minX).toInt()
    val minY = maxOf(level.minY, floor(sweptBox.minY).toInt())
    val maxY = minOf(level.maxY - 1, floor(sweptBox.maxY).toInt())
    val minZ = floor(sweptBox.minZ).toInt()
    val maxX = floor(sweptBox.maxX).toInt()
    val maxZ = floor(sweptBox.maxZ).toInt()

    // Eye position for camera near-clip clearance
    val eyePos = sp.eyePosition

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
          if (!shouldPhaseBlock(level, cursor, state)) {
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
        session.phasedPositions.remove(pos)
        restoreSingleBlock(sp, level, pos)
        it.remove()
      }
    }

    // 2. Phase newly entered blocks & update camera-clearance ghost visibility
    for (pos in desired) {
      val realState = level.getBlockState(pos)
      val nearEye = isNearEye(eyePos.x, eyePos.y, eyePos.z, pos.x, pos.y, pos.z)
      val shouldShowGhost = configured.phaseGhost && !nearEye

      val existing = current[pos]
      if (existing == null) {
        // Register before sending AIR so outbound block-update interception stays consistent
        session.phasedPositions.add(pos)
        sp.connection.send(ClientboundBlockUpdatePacket(pos, Blocks.AIR.defaultBlockState()))

        val displayId =
            if (shouldShowGhost) {
              spawnGhostDisplay(sp, level, pos, realState)
            } else {
              -1
            }
        current[pos] =
            PhaseSession.GhostEntry(displayId, if (displayId != -1) realState.hashCode() else 0)
      } else {
        updateGhostDisplayForState(
            sp,
            level,
            pos,
            realState,
            existing,
            configured,
            eyePos,
            entitiesToRemove,
        )
      }
    }

    if (entitiesToRemove.isNotEmpty()) {
      sp.connection.send(ClientboundRemoveEntitiesPacket(*entitiesToRemove.toIntArray()))
    }
  }

  private fun shouldPhaseBlock(level: ServerLevel, pos: BlockPos, state: BlockState): Boolean {
    if (state.isAir) return false
    if (!state.getCollisionShape(level, pos).isEmpty) return true
    val block = state.block
    return block == Blocks.COBWEB || block == Blocks.POWDER_SNOW || block == Blocks.SWEET_BERRY_BUSH
  }

  private fun isPhaseableState(state: BlockState): Boolean {
    if (state.isAir) return false
    val hasCollision =
        runCatching {
              !state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty
            }
            .getOrDefault(true)
    if (hasCollision) return true
    val block = state.block
    return block == Blocks.COBWEB || block == Blocks.POWDER_SNOW || block == Blocks.SWEET_BERRY_BUSH
  }

  private fun spawnGhostDisplay(
      sp: ServerPlayer,
      level: ServerLevel,
      pos: BlockPos,
      realState: BlockState,
  ): Int {
    val display = Display.BlockDisplay(EntityTypes.BLOCK_DISPLAY, level)
    display.setPos(pos.x.toDouble(), pos.y.toDouble(), pos.z.toDouble())
    display.setBlockState(realState)
    // 微小縮小で隣接する実ブロックとのZ-fightingを解消する
    display.setTransformation(
        Transformation(
            Vector3f(GHOST_OFFSET, GHOST_OFFSET, GHOST_OFFSET),
            Quaternionf(),
            Vector3f(GHOST_SCALE, GHOST_SCALE, GHOST_SCALE),
            Quaternionf(),
        )
    )
    // 壁内部で真っ黒にならないよう周囲の最大明るさを参照する
    val brightness = sampleGhostBrightness(level, pos)
    display.setBrightnessOverride(brightness)

    val addPacket =
        ClientboundAddEntityPacket(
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
    val dataPacket =
        ClientboundSetEntityDataPacket(
            display.id,
            data ?: emptyList(),
        )

    sp.connection.send(addPacket)
    sp.connection.send(dataPacket)
    return display.id
  }

  private fun sampleGhostBrightness(level: ServerLevel, pos: BlockPos): Brightness {
    var maxBlock = level.getBrightness(LightLayer.BLOCK, pos)
    var maxSky = level.getBrightness(LightLayer.SKY, pos)
    val cursor = BlockPos.MutableBlockPos()
    for (dir in Direction.entries) {
      cursor.setWithOffset(pos, dir)
      if (!level.isLoaded(cursor)) continue
      maxBlock = maxOf(maxBlock, level.getBrightness(LightLayer.BLOCK, cursor))
      maxSky = maxOf(maxSky, level.getBrightness(LightLayer.SKY, cursor))
    }
    val blockLight = if (maxBlock == 0 && maxSky == 0) MIN_GHOST_LIGHT else maxBlock.coerceIn(0, 15)
    return Brightness(blockLight, maxSky.coerceIn(0, 15))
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
    session.phasedPositions.clear()
    if (session.phasedBlocks.isEmpty()) {
      return
    }
    if (!player.javaClass.name.contains("CraftPlayer")) {
      session.phasedBlocks.clear()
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

  internal data class BubbleBox(
      val minX: Double,
      val minY: Double,
      val minZ: Double,
      val maxX: Double,
      val maxY: Double,
      val maxZ: Double,
  ) {
    fun expandTowards(dx: Double, dy: Double, dz: Double): BubbleBox =
        BubbleBox(
            minX = if (dx < 0.0) minX + dx else minX,
            minY = if (dy < 0.0) minY + dy else minY,
            minZ = if (dz < 0.0) minZ + dz else minZ,
            maxX = if (dx > 0.0) maxX + dx else maxX,
            maxY = if (dy > 0.0) maxY + dy else maxY,
            maxZ = if (dz > 0.0) maxZ + dz else maxZ,
        )
  }

  internal data class MoveInput(
      val forward: Boolean = false,
      val backward: Boolean = false,
      val left: Boolean = false,
      val right: Boolean = false,
      val jump: Boolean = false,
      val shift: Boolean = false,
      val sprint: Boolean = false,
  ) {
    val hasAnyMovement: Boolean
      get() = forward || backward || left || right || jump || shift
  }

  companion object {
    private const val MAX_LOOKAHEAD_OFFSET = 3.0
    private const val GHOST_SCALE = 0.998f
    private const val GHOST_OFFSET = (1.0f - GHOST_SCALE) * 0.5f
    private const val EYE_CLEARANCE = 0.18
    private const val MIN_GHOST_LIGHT = 6

    /** PhaseBuild有効化時に適用するスケールを決定する。 ON前のスケールが既定値1.0と異なる場合はON前のスケールをそのまま維持・適用する。 */
    internal fun resolveEffectiveScale(savedBaseScale: Double, configuredScale: Double): Double =
        if (abs(savedBaseScale - 1.0) > 1e-6) savedBaseScale else configuredScale

    /** カメラ(eye)がブロック内部またはニアクリップ距離以内にあるか判定する。 */
    internal fun isNearEye(
        eyeX: Double,
        eyeY: Double,
        eyeZ: Double,
        bx: Int,
        by: Int,
        bz: Int,
    ): Boolean {
      val dx =
          when {
            eyeX < bx -> bx - eyeX
            eyeX > bx + 1.0 -> eyeX - (bx + 1.0)
            else -> 0.0
          }
      val dy =
          when {
            eyeY < by -> by - eyeY
            eyeY > by + 1.0 -> eyeY - (by + 1.0)
            else -> 0.0
          }
      val dz =
          when {
            eyeZ < bz -> bz - eyeZ
            eyeZ > bz + 1.0 -> eyeZ - (bz + 1.0)
            else -> 0.0
          }
      return dx * dx + dy * dy + dz * dz < EYE_CLEARANCE * EYE_CLEARANCE
    }

    /** プレイヤー自身の体との重なりだけを除外した上で、その位置にブロックを設置可能か判定する。 他エンティティとの衝突や canSurvive 条件は維持する。 */
    internal fun canPlaceIgnoringSelf(player: Player, block: Block, blockData: BlockData): Boolean {
      val sp = (player as? CraftPlayer)?.handle ?: return false
      val level = sp.level()
      val pos = BlockPos(block.x, block.y, block.z)
      val state = (blockData as? CraftBlockData)?.state ?: return false
      if (!state.canSurvive(level, pos)) {
        return false
      }
      val shape = state.getCollisionShape(level, pos, CollisionContext.placementContext(sp))
      if (shape.isEmpty) {
        return true
      }
      val moved = shape.move(pos.x.toDouble(), pos.y.toDouble(), pos.z.toDouble())
      if (moved.isEmpty) {
        return true
      }
      val others = level.getEntities(sp, moved.bounds())
      for (entity in others) {
        if (entity.isRemoved || !entity.blocksBuilding) {
          continue
        }
        if (entity is ServerPlayer && !player.canSee(entity.bukkitEntity)) {
          continue
        }
        if (Shapes.joinIsNotEmpty(moved, Shapes.create(entity.boundingBox), BooleanOp.AND)) {
          return false
        }
      }
      return true
    }

    private const val DEFAULT_FLY_SPEED = 0.05f
    private const val STATIONARY_DELAY_TICKS = 3
    private const val STATIONARY_PAD = 0.02
    private const val DOWN_DESCENT_PAD = 0.55
    private const val UP_ASCENT_PAD = 0.35
    private const val INPUT_WALK_LOOKAHEAD = 0.6
    private const val INPUT_SPRINT_LOOKAHEAD = 1.1
    private const val INPUT_VERTICAL_LOOKAHEAD = 0.6
    private const val HORIZONTAL_VELOCITY_SQ_THRESHOLD = 1e-4
    private const val VERTICAL_VELOCITY_THRESHOLD = 0.01

    internal fun isMoving(dx: Double, dy: Double, dz: Double, input: MoveInput): Boolean {
      if (input.hasAnyMovement) {
        return true
      }
      val horizSq = dx * dx + dz * dz
      return horizSq > HORIZONTAL_VELOCITY_SQ_THRESHOLD ||
          kotlin.math.abs(dy) > VERTICAL_VELOCITY_THRESHOLD
    }

    internal fun computePhaseBubble(
        base: BubbleBox,
        dx: Double,
        dy: Double,
        dz: Double,
        input: MoveInput,
        yawDegrees: Float,
        margin: Double,
        lookahead: Double,
        stationary: Boolean,
        speedScale: Double = 1.0,
    ): BubbleBox {
      val descending = input.shift || dy < -VERTICAL_VELOCITY_THRESHOLD
      val ascending = input.jump || dy > VERTICAL_VELOCITY_THRESHOLD

      val tightPad = minOf(margin, STATIONARY_PAD)
      val horizPad = if (stationary) tightPad else margin
      val upPad =
          when {
            ascending -> maxOf(margin, UP_ASCENT_PAD)
            stationary -> tightPad
            else -> margin
          }
      val downPad = if (descending) maxOf(margin, DOWN_DESCENT_PAD) else tightPad

      val box =
          BubbleBox(
              base.minX - horizPad,
              base.minY - downPad,
              base.minZ - horizPad,
              base.maxX + horizPad,
              base.maxY + upPad,
              base.maxZ + horizPad,
          )

      val velDx = (dx * lookahead).coerceIn(-MAX_LOOKAHEAD_OFFSET, MAX_LOOKAHEAD_OFFSET)
      val velDy =
          if (descending || ascending) {
            (dy * lookahead).coerceIn(-MAX_LOOKAHEAD_OFFSET, MAX_LOOKAHEAD_OFFSET)
          } else {
            0.0
          }
      val velDz = (dz * lookahead).coerceIn(-MAX_LOOKAHEAD_OFFSET, MAX_LOOKAHEAD_OFFSET)

      val forwardAxis = (if (input.forward) 1.0 else 0.0) - (if (input.backward) 1.0 else 0.0)
      val strafeAxis = (if (input.left) 1.0 else 0.0) - (if (input.right) 1.0 else 0.0)
      val (inputDx, inputDz) =
          if (forwardAxis != 0.0 || strafeAxis != 0.0) {
            val yawRad = Math.toRadians(yawDegrees.toDouble())
            val rawX = strafeAxis * cos(yawRad) - forwardAxis * sin(yawRad)
            val rawZ = forwardAxis * cos(yawRad) + strafeAxis * sin(yawRad)
            val len = hypot(rawX, rawZ)
            val reach =
                (if (input.sprint) INPUT_SPRINT_LOOKAHEAD else INPUT_WALK_LOOKAHEAD) * speedScale
            val scale = if (len > 0.0) reach / len else 0.0
            Pair(
                (rawX * scale).coerceIn(-MAX_LOOKAHEAD_OFFSET, MAX_LOOKAHEAD_OFFSET),
                (rawZ * scale).coerceIn(-MAX_LOOKAHEAD_OFFSET, MAX_LOOKAHEAD_OFFSET),
            )
          } else {
            Pair(0.0, 0.0)
          }

      val verticalAxis = (if (input.jump) 1.0 else 0.0) - (if (input.shift) 1.0 else 0.0)
      val inputDy =
          (verticalAxis * INPUT_VERTICAL_LOOKAHEAD * speedScale).coerceIn(
              -MAX_LOOKAHEAD_OFFSET,
              MAX_LOOKAHEAD_OFFSET,
          )

      return box.expandTowards(velDx, velDy, velDz).expandTowards(inputDx, inputDy, inputDz)
    }
  }
}
