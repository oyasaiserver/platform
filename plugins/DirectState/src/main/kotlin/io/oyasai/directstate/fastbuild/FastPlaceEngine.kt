package io.oyasai.directstate.fastbuild

import io.oyasai.directstate.api.event.DirectStateAction
import io.oyasai.directstate.fireDirectStateAction
import java.util.UUID
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.attribute.Attribute
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.data.BlockData
import org.bukkit.entity.Player
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.util.RayTraceResult
import org.bukkit.util.Vector

/** 1tickリアルタイム検知方式の高速設置エンジン。 */
internal class FastPlaceEngine(
    private val proxyManager: ProxyItemManager,
    private val reentrancyGuard: MutableSet<UUID>,
    private val rayTraceBlock: (Player, Location, Vector, Double) -> RayTraceResult?,
    private val itemStateApplier: (BlockData, ItemStack, Player) -> BlockData,
    private val canIgnoreSelf: (Player, Block, BlockData) -> Boolean,
    private val isDirectReplacementActive: (Player, ItemStack?) -> Boolean,
    private val canReplaceBlock: (Player, Block) -> Boolean = { _, _ -> true },
    private val replaceBlock: (Player, Block, BlockFace, Vector, ItemStack, Boolean) -> Boolean =
        { _, _, _, _, _, _ ->
          false
        },
    private val applyItem: (Player, Block, ItemStack) -> Unit = { _, _, _ -> },
    private val tryAirPlace: (Player, EquipmentSlot, Boolean) -> BlockPos? = { _, _, _ -> null },
    private val clock: () -> Long = System::currentTimeMillis,
) {
  private data class TriedHit(val pos: BlockPos, val face: BlockFace)

  fun onRightClickBlockPress(
      player: Player,
      state: PlayerFastBuildState,
      cfg: FastBuildConfig,
      tick: Long,
      hand: EquipmentSlot,
      mat: Material,
      cooldownTicks: Int = cfg.fastPlacePlacedCooldownTicks,
      rampUpTicks: Int = cfg.fastPlaceRampUpTicks,
      forcePlaceMode: Boolean = false,
  ) {
    if (!cfg.fastPlaceEnabled || !state.fastPlaceEnabled) return
    if (!isAllowedGameMode(player, cfg)) return
    if (state.lastRightPressTick == tick) return
    val recentBreak =
        state.lastBrokenPos != null && tick - state.lastBrokenTick <= SIMULTANEOUS_SWAP_TICKS
    if (!recentBreak && clock() - state.rightReleaseAtMs < CHATTER_GUARD_MS) return

    val eyeLoc = player.eyeLocation
    val eye = eyeLoc.toVector()
    val look = eyeLoc.direction.normalize()
    val world = player.world
    val minWait = maxOf(0, cooldownTicks - 1)

    state.lastRightPressTick = tick
    state.holdingMaterial = mat
    state.activeHand = hand
    state.fastPlaceDisabledTimer = 0
    state.fastPlaceCountdown = rampUpTicks
    state.fastPlaceDelayCounter = if (rampUpTicks > 0) maxOf(minWait, 3) else 0
    state.updateView(world.uid, eye, look)

    val hit = rayTraceBlock(player, eyeLoc, look, getBlockReach(player))
    val hitBlock = hit?.hitBlock ?: return
    val hitFace = hit.hitBlockFace ?: return
    val hitPos = BlockPos.of(hitBlock)
    if (hitPos in state.placedPositions) return
    val held = player.inventory.getItem(hand)
    val replaceMode = !forcePlaceMode && isDirectReplacementActive(player, held)
    val consume = player.gameMode != GameMode.CREATIVE
    val placedPos =
        placeOrReplace(
            player,
            hitBlock,
            hitFace,
            hit.hitPosition,
            hand,
            held,
            mat,
            consume,
            replaceMode,
            cfg.fastPlacePlaySound,
        )
    state.lastResetRightClickDelayPos = hitPos
    if (placedPos != null) {
      state.addPlacedPosition(placedPos, eye, cooldownTicks)
      state.forceResetRightClickAfterSuccess = true
      player.swingMainHand()
    }
  }

  fun onUseItemConfirmed(
      player: Player,
      state: PlayerFastBuildState,
      cfg: FastBuildConfig,
      tick: Long,
      mat: Material,
      rampUpTicks: Int = cfg.fastPlaceRampUpTicks,
      cooldownTicks: Int = cfg.fastPlacePlacedCooldownTicks,
      placeImmediately: Boolean = false,
  ) {
    if (!cfg.fastPlaceEnabled || !state.fastPlaceEnabled || !isAllowedGameMode(player, cfg)) {
      state.resetFastPlace()
      return
    }
    if (!state.rightClickHolding) return
    val recentBreak =
        state.lastBrokenPos != null && tick - state.lastBrokenTick <= SIMULTANEOUS_SWAP_TICKS
    if (
        !placeImmediately &&
            !recentBreak &&
            state.lastRightPressTick != tick &&
            clock() - state.rightReleaseAtMs < CHATTER_GUARD_MS
    ) {
      state.resetFastPlace()
      return
    }
    state.activeHand = EquipmentSlot.HAND
    state.holdingMaterial = mat
    if (state.lastRightPressTick != tick) {
      val eye = player.eyeLocation
      val minWait = maxOf(0, cooldownTicks - 1)
      state.lastRightPressTick = tick
      state.fastPlaceDisabledTimer = 0
      state.fastPlaceCountdown = rampUpTicks
      state.fastPlaceDelayCounter = if (rampUpTicks > 0) maxOf(minWait, 3) else 0
      state.updateView(player.world.uid, eye.toVector(), eye.direction.normalize())
      if (placeImmediately) {
        val hit = rayTraceBlock(player, eye, eye.direction.normalize(), getBlockReach(player))
        if (hit == null) {
          val airPlaced = tryAirPlace(player, EquipmentSlot.HAND, cfg.fastPlacePlaySound)
          if (airPlaced != null) {
            state.addPlacedPosition(airPlaced, eye.toVector(), cooldownTicks)
            state.forceResetRightClickAfterSuccess = true
            player.swingMainHand()
          }
          return
        }
        val hitBlock = hit.hitBlock ?: return
        val hitFace = hit.hitBlockFace ?: return
        val hitPos = BlockPos.of(hitBlock)
        if (hitPos in state.placedPositions) return
        val held = player.inventory.getItem(EquipmentSlot.HAND)
        val replaceMode = isDirectReplacementActive(player, held)
        val consume = player.gameMode != GameMode.CREATIVE
        val placedPos =
            placeOrReplace(
                player,
                hitBlock,
                hitFace,
                hit.hitPosition,
                EquipmentSlot.HAND,
                held,
                mat,
                consume,
                replaceMode,
                cfg.fastPlacePlaySound,
            )
        state.lastResetRightClickDelayPos = hitPos
        if (placedPos != null) {
          state.addPlacedPosition(placedPos, eye.toVector(), cooldownTicks)
          state.forceResetRightClickAfterSuccess = true
          player.swingMainHand()
        }
      }
    }
  }

  fun onRightClickRelease(state: PlayerFastBuildState) {
    state.resetFastPlace()
  }

  fun tickPlayer(
      player: Player,
      state: PlayerFastBuildState,
      cfg: FastBuildConfig,
      tick: Long,
      curEye: Vector,
      curLook: Vector,
      cooldownTicks: Int = cfg.fastPlacePlacedCooldownTicks,
      rampUpTicks: Int = cfg.fastPlaceRampUpTicks,
  ) {
    state.tickPlacedCooldowns()
    if (state.fastPlaceDisabledTimer > 0) {
      state.fastPlaceDisabledTimer--
      state.forceResetRightClickAfterSuccess = false
      state.lastResetRightClickDelayPos = null
      return
    }
    if (
        !cfg.fastPlaceEnabled ||
            !state.fastPlaceEnabled ||
            !state.rightClickHolding ||
            state.lastRightPressTick == tick
    )
        return
    if (!isAllowedGameMode(player, cfg)) {
      state.resetFastPlace()
      return
    }

    val hand = state.activeHand
    val held = player.inventory.getItem(hand)
    if (!proxyManager.isPlaceableBlock(held)) {
      state.resetFastPlace()
      return
    }
    val mat = held.type
    if (state.holdingMaterial != null && state.holdingMaterial != mat) {
      state.resetFastPlace()
      return
    }
    val replaceMode = isDirectReplacementActive(player, held)

    val lastEye = state.lastEyePos ?: return
    val lastLook = state.lastLookDir ?: return
    if (lastEye.distanceSquared(curEye) > 576.0) {
      state.resetFastPlace()
      return
    }

    val world = player.world
    val reach = getBlockReach(player)
    val consume = player.gameMode != GameMode.CREATIVE
    val minWait = maxOf(0, cooldownTicks - 1)

    // 待ってる途中でも別のブロックに視線が動いたら、その場で待機を切ってすぐスイープに入る
    if (state.fastPlaceDelayCounter > 0 || state.fastPlaceCountdown > 0) {
      val curHitBlock = rayTraceBlock(player, curEye.toLocation(world), curLook, reach)?.hitBlock
      if (curHitBlock != null) {
        val curHitPos = BlockPos.of(curHitBlock)
        val movedToNewBlock = state.lastResetRightClickDelayPos != curHitPos
        if (curHitPos !in state.placedPositions && movedToNewBlock) {
          state.fastPlaceDelayCounter = 0
          state.fastPlaceCountdown = 0
          state.lastResetRightClickDelayPos = curHitPos
          state.forceResetRightClickAfterSuccess = false
        }
      }
    }

    // Phase 0: 同じ場所を見てるときの立ち上がり（視線が動いたら上で解除済み）
    if (rampUpTicks > 0 && state.fastPlaceCountdown > 0) {
      state.fastPlaceCountdown--
      if (state.fastPlaceDelayCounter > 0) {
        state.fastPlaceDelayCounter--
        return
      }
      state.fastPlaceDelayCounter =
          maxOf(minWait, kotlin.math.round(3.0 * state.fastPlaceCountdown / rampUpTicks).toInt())
      val hit = rayTraceBlock(player, curEye.toLocation(world), curLook, reach)
      if (hit == null) {
        if (!replaceMode) {
          val airPlaced = tryAirPlace(player, hand, cfg.fastPlacePlaySound)
          if (airPlaced != null) {
            state.addPlacedPosition(airPlaced, curEye, cooldownTicks)
            state.forceResetRightClickAfterSuccess = true
            player.swingMainHand()
            if (player.inventory.getItem(hand).isEmpty) {
              state.resetFastPlace()
            }
          }
        }
        return
      }
      val hitBlock = hit.hitBlock ?: return
      val hitFace = hit.hitBlockFace ?: return
      val hitPos = BlockPos.of(hitBlock)
      if (hitPos in state.placedPositions) return
      val placedPos =
          placeOrReplace(
              player,
              hitBlock,
              hitFace,
              hit.hitPosition,
              hand,
              held,
              mat,
              consume,
              replaceMode,
              cfg.fastPlacePlaySound,
          )
      state.lastResetRightClickDelayPos = hitPos
      if (placedPos != null) {
        state.addPlacedPosition(placedPos, curEye, cooldownTicks)
        state.forceResetRightClickAfterSuccess = true
        player.swingMainHand()
        if (!replaceMode && player.inventory.getItem(hand).isEmpty) {
          state.resetFastPlace()
        }
      }
      return
    }

    val steps = cfg.fastPlaceInterpolationSteps
    val maxBlocks = cfg.fastPlaceMaxBlocksPerTick
    var placed = 0
    val tried = HashSet<TriedHit>()

    // Phase 1: Sub-tick interpolated raycast sweep
    for (i in 0..steps) {
      if (placed >= maxBlocks) break
      val currentHeld = player.inventory.getItem(hand)
      if (currentHeld.isEmpty || currentHeld.type != mat) {
        state.resetFastPlace()
        break
      }
      val t = i.toDouble() / steps
      val eye = lerp(lastEye, curEye, t)
      val dir = lerp(lastLook, curLook, t)
      if (dir.lengthSquared() < 1e-8) continue
      dir.normalize()

      val hit = rayTraceBlock(player, eye.toLocation(world), dir, reach) ?: continue
      val hitBlock = hit.hitBlock ?: continue
      val hitFace = hit.hitBlockFace ?: continue
      val hitPos = BlockPos.of(hitBlock)
      if (!tried.add(TriedHit(hitPos, hitFace)) || hitPos in state.placedPositions) continue

      val placedPos =
          placeOrReplace(
              player,
              hitBlock,
              hitFace,
              hit.hitPosition,
              hand,
              currentHeld,
              mat,
              consume,
              replaceMode,
              cfg.fastPlacePlaySound && placed == 0,
          )
      if (placedPos != null) {
        state.addPlacedPosition(placedPos, eye, cooldownTicks)
        state.forceResetRightClickAfterSuccess = true
        placed++
        if (!replaceMode) {
          val after = player.inventory.getItem(hand)
          if (after.isEmpty || after.type != mat) {
            state.resetFastPlace()
            break
          }
        }
      }
    }

    // Phase 2: Movement-based extrusion (設置モード時のみ)
    if (placed == 0 && !replaceMode && state.rightClickHolding && cfg.fastPlaceMovementExtrusion) {
      placed +=
          tryMovementExtrusion(
              player,
              state,
              cfg,
              world,
              hand,
              mat,
              consume,
              curEye,
              curLook,
              reach,
              maxBlocks,
              cooldownTicks,
          )
      if (placed > 0) state.forceResetRightClickAfterSuccess = true
    }
    // Phase 3: AirPlace（ブロック未フォーカスかつ空中設置有効時）
    if (
        placed == 0 &&
            !replaceMode &&
            state.rightClickHolding &&
            rayTraceBlock(player, curEye.toLocation(world), curLook, reach) == null
    ) {
      val airPlaced = tryAirPlace(player, hand, cfg.fastPlacePlaySound)
      if (airPlaced != null) {
        state.addPlacedPosition(airPlaced, curEye, cooldownTicks)
        state.forceResetRightClickAfterSuccess = true
        placed++
        if (player.inventory.getItem(hand).isEmpty) {
          state.resetFastPlace()
        }
      }
    }
    if (placed > 0) player.swingMainHand()
  }

  private fun tryMovementExtrusion(
      player: Player,
      state: PlayerFastBuildState,
      cfg: FastBuildConfig,
      world: World,
      hand: EquipmentSlot,
      mat: Material,
      consume: Boolean,
      curEye: Vector,
      curLook: Vector,
      reach: Double,
      maxBlocks: Int,
      cooldownTicks: Int,
  ): Int {
    val initialAnchor = state.lastPlacedPos ?: return 0
    val initialLastEye = state.lastPlacedEyePos ?: return 0
    val delta = curEye.clone().subtract(initialLastEye)
    val distSq = delta.lengthSquared()
    if (distSq <= 0.25 || distSq >= 64.0) return 0

    val reachSq = (reach + 1.0) * (reach + 1.0)
    var bestDistSq = distSq
    val dist = kotlin.math.sqrt(distSq)
    // origin はループの外で固定しておいて、置いたばかりのブロックに続けて当たるようにする
    val origin = initialAnchor.center().add(delta).toLocation(world)
    val backDir = delta.clone().multiply(-1.0 / dist)
    val rayMaxDist = minOf(16.0, dist + 2.0)
    val planeNormal =
        if (kotlin.math.abs(backDir.dot(curLook)) > 0.99) null
        else backDir.clone().crossProduct(curLook)
    val planeOffset = planeNormal?.dot(curEye) ?: 0.0

    val tried = HashSet<TriedHit>()
    var placed = 0
    while (placed < maxBlocks) {
      val anchor = state.lastPlacedPos ?: break
      val anchorEye = state.lastPlacedEyePos ?: break
      val hit = rayTraceBlock(player, origin, backDir, rayMaxDist) ?: break
      val hitBlock = hit.hitBlock ?: break
      val hitFace = hit.hitBlockFace ?: break
      val hitPos = BlockPos.of(hitBlock)
      if (hitPos != anchor || !tried.add(TriedHit(hitPos, hitFace))) break

      val nextPos = hitPos.relative(hitFace)
      if (nextPos.center().distanceSquared(curEye) > reachSq) break
      val inView =
          if (planeNormal != null) {
            kotlin.math.abs(planeNormal.dot(nextPos.center()) - planeOffset) <=
                0.5 *
                    (kotlin.math.abs(planeNormal.x) +
                        kotlin.math.abs(planeNormal.y) +
                        kotlin.math.abs(planeNormal.z))
          } else {
            intersectRayAab(
                curEye,
                curLook,
                nextPos.x.toDouble(),
                nextPos.y.toDouble(),
                nextPos.z.toDouble(),
                nextPos.x + 1.0,
                nextPos.y + 1.0,
                nextPos.z + 1.0,
            )
          }
      if (!inView) break

      if (
          anchorEye
              .clone()
              .add(Vector(hitFace.modX, hitFace.modY, hitFace.modZ))
              .distanceSquared(curEye) > bestDistSq
      )
          break

      val p =
          tryPlaceAndNotify(
              player = player,
              hand = hand,
              material = mat,
              consumeItem = consume,
              against = hitBlock,
              hitFace = hitFace,
              hitPos = hit.hitPosition,
              playSound = cfg.fastPlacePlaySound && placed == 0,
          )
      if (p == null || p == anchor) break

      state.addPlacedPosition(p, curEye, cooldownTicks)
      val nextAnchorEye = anchorEye.clone()
      when {
        hitFace.modX != 0 -> nextAnchorEye.x = anchorEye.x + (p.x - anchor.x)
        hitFace.modY != 0 -> nextAnchorEye.y = anchorEye.y + (p.y - anchor.y)
        hitFace.modZ != 0 -> nextAnchorEye.z = anchorEye.z + (p.z - anchor.z)
      }
      state.lastPlacedEyePos = nextAnchorEye
      bestDistSq = nextAnchorEye.distanceSquared(curEye)
      placed++

      val after = player.inventory.getItem(hand)
      if (after.isEmpty || after.type != mat) {
        state.resetFastPlace()
        break
      }
    }
    return placed
  }

  private fun isAllowedGameMode(player: Player, cfg: FastBuildConfig): Boolean =
      if (cfg.fastPlaceCreativeOnly) player.gameMode == GameMode.CREATIVE
      else player.gameMode == GameMode.SURVIVAL || player.gameMode == GameMode.CREATIVE

  private fun placeOrReplace(
      player: Player,
      hitBlock: Block,
      hitFace: BlockFace,
      hitPos: Vector,
      hand: EquipmentSlot,
      held: ItemStack,
      mat: Material,
      consume: Boolean,
      replaceMode: Boolean,
      playSound: Boolean,
  ): BlockPos? {
    if (replaceMode) {
      if (!canReplaceBlock(player, hitBlock)) return null
      if (hitBlock.type == mat && !held.hasItemMeta()) return null
      return if (replaceBlock(player, hitBlock, hitFace, hitPos, held, playSound))
          BlockPos.of(hitBlock)
      else null
    }
    return tryPlaceAndNotify(
        player = player,
        hand = hand,
        material = mat,
        consumeItem = consume,
        against = hitBlock,
        hitFace = hitFace,
        hitPos = hitPos,
        playSound = playSound,
    )
  }

  private fun tryPlaceAndNotify(
      player: Player,
      hand: EquipmentSlot,
      material: Material,
      consumeItem: Boolean,
      against: Block,
      hitFace: BlockFace,
      hitPos: Vector,
      playSound: Boolean,
  ): BlockPos? {
    val placed =
        BlockPlacementHelper.tryPlaceBlock(
            player = player,
            hand = hand,
            material = material,
            consumeItem = consumeItem,
            against = against,
            hitFace = hitFace,
            hitPos = hitPos,
            playSound = playSound,
            guard = reentrancyGuard,
            itemStateApplier = itemStateApplier,
            canIgnoreSelf = canIgnoreSelf,
            applyItem = applyItem,
        )
    if (placed != null) {
      fireDirectStateAction(
          player = player,
          action = DirectStateAction.FAST_PLACE,
          location =
              Location(player.world, placed.x.toDouble(), placed.y.toDouble(), placed.z.toDouble()),
          blocksAffected = 1,
          primaryMaterial = material,
      )
    }
    return placed
  }

  companion object {
    private const val CHATTER_GUARD_MS = 80L
    private const val SIMULTANEOUS_SWAP_TICKS = 2L

    private fun intersectRayAab(
        o: Vector,
        d: Vector,
        x0: Double,
        y0: Double,
        z0: Double,
        x1: Double,
        y1: Double,
        z1: Double,
    ): Boolean {
      var tMin = Double.NEGATIVE_INFINITY
      var tMax = Double.POSITIVE_INFINITY
      val ov = doubleArrayOf(o.x, o.y, o.z)
      val dv = doubleArrayOf(d.x, d.y, d.z)
      val lo = doubleArrayOf(x0, y0, z0)
      val hi = doubleArrayOf(x1, y1, z1)
      for (i in 0..2) {
        if (kotlin.math.abs(dv[i]) < 1e-12) {
          if (ov[i] < lo[i] || ov[i] > hi[i]) return false
        } else {
          val inv = 1.0 / dv[i]
          val t1 = (lo[i] - ov[i]) * inv
          val t2 = (hi[i] - ov[i]) * inv
          tMin = maxOf(tMin, minOf(t1, t2))
          tMax = minOf(tMax, maxOf(t1, t2))
          if (tMin > tMax) return false
        }
      }
      return tMax >= 0.0
    }

    fun lerp(a: Vector, b: Vector, t: Double): Vector =
        Vector(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, a.z + (b.z - a.z) * t)

    fun getBlockReach(player: Player): Double {
      val attr = player.getAttribute(Attribute.BLOCK_INTERACTION_RANGE)
      return if (attr != null && attr.value > 0.0) attr.value
      else if (player.gameMode == GameMode.CREATIVE) 5.0 else 4.5
    }
  }
}
