package io.oyasai.directstate.fastbuild

import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReferenceArray
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.util.Vector

internal data class BlockPos(val x: Int, val y: Int, val z: Int) {
  fun relative(face: BlockFace): BlockPos = BlockPos(x + face.modX, y + face.modY, z + face.modZ)

  fun toBlock(world: World): Block = world.getBlockAt(x, y, z)

  fun center(): Vector = Vector(x + 0.5, y + 0.5, z + 0.5)

  companion object {
    fun of(block: Block): BlockPos = BlockPos(block.x, block.y, block.z)
  }
}

/** プレイヤーごとのFastPlace・FastBreakランタイム状態。 */
internal class PlayerFastBuildState(
    initialRampUpTicks: Int,
    initialHeldSlot: Int,
) {
  @Volatile var fastPlaceEnabled: Boolean = false
  @Volatile var fastBreakEnabled: Boolean = false
  @Volatile var trackedHeldSlot: Int = initialHeldSlot
  @Volatile var isCreative: Boolean = false
  @Volatile var allowedFastPlace: Boolean = false
  @Volatile var inventoryOpen: Boolean = false
  val bypassNextHeldDrop = AtomicBoolean(false)
  val bypassNextSpoof = AtomicBoolean(false)
  val hotbarPlaceableMaterial = AtomicReferenceArray<Material?>(9)

  var lastWorldUid: UUID? = null
  var lastEyePos: Vector? = null
  var lastLookDir: Vector? = null

  // FastPlace 1-tick real-time state
  @Volatile var clientHeldSlotSpoofed: Boolean = false
  @Volatile var rightClickHolding: Boolean = false
  @Volatile var rightHoldGeneration: Long = 0L
  @Volatile var rightReleaseAtMs: Long = 0L
  @Volatile var lastRightPressTick: Long = -100L
  @Volatile var lastInteractableClickTick: Long = -100L
  @Volatile var holdingMaterial: Material? = null
  var activeHand: EquipmentSlot = EquipmentSlot.HAND
  var lastPlacedPos: BlockPos? = null
  var lastPlacedEyePos: Vector? = null
  var lastPlacedPosTicks: Int = 0
  var lastResetRightClickDelayPos: BlockPos? = null
  var forceResetRightClickAfterSuccess: Boolean = false
  @Volatile var fastPlaceDisabledTimer: Int = 0
  var fastPlaceCountdown: Int = 0
  var fastPlaceDelayCounter: Int = 0
  val placedPositions: MutableMap<BlockPos, Int> = HashMap()

  // FastBreak (Bulldozer) client-only fake Survival mining session state
  @Volatile var bulldozerMiningSessionActive: Boolean = false
  var miningSessionStartTick: Long = -100L
  var lastMiningActivityTick: Long = -100L
  var lastAbortTick: Long = -100L
  @Volatile var leftClickHolding: Boolean = false
  @Volatile var leftHoldGeneration: Long = 0L
  @Volatile var leftReleaseAtMs: Long = 0L
  var lastBreakTick: Long = -100L
  @Volatile var lastBrokenPos: BlockPos? = null
  @Volatile var lastBrokenTick: Long = -100L
  var lastBreakSweepEye: Vector? = null
  var lastBreakSweepLook: Vector? = null
  var instabreakCountdown: Int = initialRampUpTicks
  var rampUpDelayCounter: Int = 0

  fun setFastPlace(enabled: Boolean) {
    fastPlaceEnabled = enabled
    if (!enabled) {
      allowedFastPlace = false
      clientHeldSlotSpoofed = false
      resetFastPlace()
    }
  }

  fun setFastBreak(enabled: Boolean, rampUpTicks: Int) {
    fastBreakEnabled = enabled
    if (!enabled) {
      resetBulldozerHold(rampUpTicks)
    }
  }

  fun updateTrackedHeldSlot(slot: Int) {
    if (trackedHeldSlot != slot) {
      trackedHeldSlot = slot
      clientHeldSlotSpoofed = false
    }
  }

  fun updateView(worldUid: UUID, eyePos: Vector, lookDir: Vector) {
    lastWorldUid = worldUid
    lastEyePos = eyePos.clone()
    lastLookDir = lookDir.clone()
  }

  fun clearView() {
    lastEyePos = null
    lastLookDir = null
    lastBreakSweepEye = null
    lastBreakSweepLook = null
  }

  fun isInRightPressGraceWindow(currentTick: Long): Boolean =
      lastRightPressTick >= 0L && currentTick - lastRightPressTick <= 2L

  /** Netty IOスレッドからも安全に呼べるホールド解除（非スレッドセーフなMapには触らない）。 */
  fun cancelFastPlaceHoldAsync() {
    rightClickHolding = false
    rightHoldGeneration++
    holdingMaterial = null
    lastRightPressTick = -100L
  }

  fun resetFastPlace() {
    cancelFastPlaceHoldAsync()
    lastPlacedPos = null
    lastPlacedEyePos = null
    lastPlacedPosTicks = 0
    lastResetRightClickDelayPos = null
    forceResetRightClickAfterSuccess = false
    fastPlaceCountdown = 0
    fastPlaceDelayCounter = 0
    placedPositions.clear()
  }

  fun addPlacedPosition(pos: BlockPos, eyePos: Vector?, cooldownTicks: Int) {
    placedPositions[pos] = cooldownTicks
    lastPlacedPos = pos
    lastPlacedEyePos = eyePos?.clone()
    lastPlacedPosTicks = 10
  }

  fun tickPlacedCooldowns() {
    val it = placedPositions.entries.iterator()
    while (it.hasNext()) {
      val entry = it.next()
      val rem = entry.value - 1
      if (rem <= 0) it.remove() else entry.setValue(rem)
    }
    if (lastPlacedPos != null && --lastPlacedPosTicks < 0) {
      lastPlacedPos = null
      lastPlacedEyePos = null
      lastPlacedPosTicks = 0
    }
  }

  fun markBulldozerSessionStarted(currentTick: Long) {
    bulldozerMiningSessionActive = true
    miningSessionStartTick = currentTick
    lastMiningActivityTick = currentTick
    lastAbortTick = -100L
  }

  fun markBulldozerSessionEnded() {
    bulldozerMiningSessionActive = false
    miningSessionStartTick = -100L
    lastMiningActivityTick = -100L
    lastAbortTick = -100L
  }

  fun recordBrokenBlock(pos: BlockPos, currentTick: Long) {
    lastBrokenPos = pos
    lastBrokenTick = currentTick
  }

  fun resetBulldozerHold(rampUpTicks: Int) {
    leftClickHolding = false
    leftHoldGeneration++
    lastBreakSweepEye = null
    lastBreakSweepLook = null
    instabreakCountdown = rampUpTicks
    rampUpDelayCounter = 0
  }
}
