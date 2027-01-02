package io.oyasai.directstate.fastbuild

import io.oyasai.directstate.api.event.DirectStateAction
import io.oyasai.directstate.fireDirectStateAction
import java.util.UUID
import net.minecraft.core.component.DataComponents
import net.minecraft.world.level.block.CommandBlock
import net.minecraft.world.level.block.GameMasterBlock
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.SoundCategory
import org.bukkit.block.Block
import org.bukkit.craftbukkit.block.data.CraftBlockData
import org.bukkit.craftbukkit.entity.CraftPlayer
import org.bukkit.craftbukkit.inventory.CraftItemStack
import org.bukkit.entity.Player
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.util.RayTraceResult
import org.bukkit.util.Vector

/** 採掘中断パケット方式の高速破壊 (Bulldozer) エンジン。 */
internal class FastBreakEngine(
    private val reentrancyGuard: MutableSet<UUID>,
    private val sendFakeGameMode: (Player, Boolean) -> Unit,
    private val sendFakeBreakSpeed: (Player, Double) -> Unit,
    private val getRealBreakSpeed: (Player) -> Double,
    private val isExcludedTool: (ItemStack?) -> Boolean,
    private val rayTraceBlock: (Player, Location, Vector, Double) -> RayTraceResult?,
    private val restoreBreakSpeed: ((Player) -> Unit)? = null,
    private val onSessionExited: ((Player) -> Unit)? = null,
    private val clock: () -> Long = System::currentTimeMillis,
) {
  fun onCreativeBlockBreak(
      player: Player,
      state: PlayerFastBuildState,
      cfg: FastBuildConfig,
      tick: Long,
      brokenBlock: Block? = null,
  ) {
    if (!cfg.fastBreakEnabled || !state.fastBreakEnabled || player.gameMode != GameMode.CREATIVE)
        return
    if (isNonBreakingCreativeTool(player.inventory.itemInMainHand)) return
    state.lastBreakTick = tick
    if (brokenBlock != null) state.recordBrokenBlock(BlockPos.of(brokenBlock), tick)
    if (!state.bulldozerMiningSessionActive) {
      state.markBulldozerSessionStarted(tick)
      sendFakeGameMode(player, true)
      sendFakeBreakSpeed(player, 0.0)
    }
  }

  fun exitMiningSession(
      player: Player,
      state: PlayerFastBuildState,
      cfg: FastBuildConfig,
      rampUpTicks: Int = cfg.fastBreakRampUpTicks,
      restoreFakeGameMode: Boolean = true,
      syncHeld: Boolean = false,
  ) {
    state.resetBulldozerHold(rampUpTicks)
    if (!state.bulldozerMiningSessionActive) return
    state.markBulldozerSessionEnded()
    if (player.isOnline) {
      val restorer = restoreBreakSpeed
      if (restorer != null) restorer(player)
      else sendFakeBreakSpeed(player, getRealBreakSpeed(player))
      if (restoreFakeGameMode && player.gameMode == GameMode.CREATIVE) {
        sendFakeGameMode(player, false)
        if (syncHeld) onSessionExited?.invoke(player)
      }
    }
  }

  fun onFakeSurvivalStartDestroy(
      player: Player,
      state: PlayerFastBuildState,
      cfg: FastBuildConfig,
      tick: Long,
      x: Int,
      y: Int,
      z: Int,
      rampUpTicks: Int = cfg.fastBreakRampUpTicks,
      cooldownTicks: Int = 1,
      holdAllowed: Boolean = true,
  ) {
    if (
        !cfg.fastBreakEnabled ||
            !state.fastBreakEnabled ||
            (cfg.fastBreakCreativeOnly && player.gameMode != GameMode.CREATIVE) ||
            isNonBreakingCreativeTool(player.inventory.itemInMainHand)
    ) {
      exitMiningSession(player, state, cfg, rampUpTicks, syncHeld = true)
      return
    }

    val world = player.world
    if (y !in world.minHeight until world.maxHeight) return
    if (!world.isChunkLoaded(x shr 4, z shr 4)) return
    val maxReach = FastPlaceEngine.getBlockReach(player) + REACH_TOLERANCE
    if (
        player.eyeLocation.distanceSquared(Location(world, x + 0.5, y + 0.5, z + 0.5)) >
            maxReach * maxReach
    ) {
      return
    }

    val block = world.getBlockAt(x, y, z)
    if (!canBreakProtected(player, block)) return

    val wasHolding = state.leftClickHolding
    if (holdAllowed) {
      state.leftClickHolding = true
      state.lastMiningActivityTick = tick
    }

    if (!wasHolding) {
      val minWait = maxOf(0, cooldownTicks - 1)
      if (holdAllowed) {
        // 離してる間は毎tickちょっとずつ回復してるので、初回だけ経過分を引いて再開時はそのまま引き継ぐ
        if (state.lastAbortTick < 0) {
          val elapsed = maxOf(0L, tick - state.miningSessionStartTick)
          state.instabreakCountdown = maxOf(0L, rampUpTicks - elapsed).toInt()
        } else {
          state.instabreakCountdown = state.instabreakCountdown.coerceIn(0, rampUpTicks)
        }
        state.rampUpDelayCounter =
            if (state.instabreakCountdown > 0) maxOf(minWait, VANILLA_DESTROY_DELAY) else 0
      }
      val cooldownReady =
          state.lastBreakTick < 0 ||
              (state.lastBreakTick != tick &&
                  (cooldownTicks <= 1 || tick - state.lastBreakTick >= cooldownTicks))
      if (cooldownReady && tryBreakBlock(player, block, cfg, true)) {
        state.lastBreakTick = tick
        state.recordBrokenBlock(BlockPos(x, y, z), tick)
        val eyeLoc = player.eyeLocation
        state.lastBreakSweepEye = eyeLoc.toVector()
        state.lastBreakSweepLook = eyeLoc.direction.normalize()
        player.swingMainHand()
      }
    }
  }

  fun onBlockDamageAbort(state: PlayerFastBuildState, tick: Long) {
    state.leftClickHolding = false
    state.lastAbortTick = tick
    state.lastMiningActivityTick = tick
  }

  fun tickPlayer(
      player: Player,
      state: PlayerFastBuildState,
      cfg: FastBuildConfig,
      tick: Long,
      curEye: Vector,
      curLook: Vector,
      rampUpTicks: Int = cfg.fastBreakRampUpTicks,
      cooldownTicks: Int = 1,
  ) {
    if (
        !cfg.fastBreakEnabled ||
            !state.fastBreakEnabled ||
            (cfg.fastBreakCreativeOnly && player.gameMode != GameMode.CREATIVE)
    ) {
      if (state.bulldozerMiningSessionActive)
          exitMiningSession(player, state, cfg, rampUpTicks, syncHeld = true)
      return
    }
    if (state.bulldozerMiningSessionActive && !state.leftClickHolding) {
      // 離してる間は毎tick +1 ずつゆっくり戻す
      if (state.instabreakCountdown < rampUpTicks) {
        state.instabreakCountdown++
      }
      if (tick - state.lastMiningActivityTick >= DELAYED_EXIT_IDLE_TICKS) {
        exitMiningSession(player, state, cfg, rampUpTicks, syncHeld = true)
      }
      return
    }
    if (!state.leftClickHolding) return
    if (isNonBreakingCreativeTool(player.inventory.itemInMainHand)) {
      exitMiningSession(player, state, cfg, rampUpTicks, syncHeld = true)
      return
    }

    state.lastMiningActivityTick = tick
    val lastEye = state.lastEyePos ?: return
    val lastLook = state.lastLookDir ?: return
    if (lastEye.distanceSquared(curEye) > 576.0) {
      state.resetBulldozerHold(rampUpTicks)
      return
    }

    val world = player.world
    val reach = FastPlaceEngine.getBlockReach(player)
    val minWait = maxOf(0, cooldownTicks - 1)

    // Phase 1: 壊しながらじわじわ加速していく
    if (rampUpTicks > 0 && state.instabreakCountdown > 0) {
      val scaled =
          (state.instabreakCountdown * REFERENCE_RAMP_UP_TICKS + rampUpTicks - 1) / rampUpTicks
      state.rampUpDelayCounter =
          maxOf(minWait, state.rampUpDelayCounter - VANILLA_DESTROY_DELAY + scaled / 2)
      state.instabreakCountdown--
      state.lastBreakSweepEye = curEye.clone()
      state.lastBreakSweepLook = curLook.clone()
      if (state.rampUpDelayCounter > 0) {
        state.rampUpDelayCounter--
        return
      }
      state.rampUpDelayCounter = maxOf(minWait, VANILLA_DESTROY_DELAY)
      val hit = rayTraceBlock(player, curEye.toLocation(world), curLook, reach)
      val hitBlock = hit?.hitBlock
      if (hitBlock != null && tryBreakBlock(player, hitBlock, cfg, true)) {
        state.lastBreakTick = tick
        state.recordBrokenBlock(BlockPos.of(hitBlock), tick)
        player.swingMainHand()
      }
      return
    }

    // Phase 2: フルスピードのスイープ破壊（スキップしたtickは前回視点を残して歯抜けを防ぐ）
    if (
        cooldownTicks > 1 && state.lastBreakTick >= 0 && tick - state.lastBreakTick < cooldownTicks
    ) {
      return
    }
    val sweepStartEye = state.lastBreakSweepEye ?: lastEye
    val sweepStartLook = state.lastBreakSweepLook ?: lastLook
    if (sweepStartEye.distanceSquared(curEye) > 576.0) {
      state.resetBulldozerHold(rampUpTicks)
      return
    }

    val steps = cfg.fastBreakInterpolationSteps
    val maxBlocks = cfg.fastBreakMaxBlocksPerTick
    var broken = 0
    var lastBroken: BlockPos? = null
    var lastStepPos: BlockPos? = null
    val failedThisTick = HashSet<BlockPos>()

    // 1ステップごとにその場で壊すと、手前の裏にあるブロックまでまとめて掘れる
    for (i in 0..steps) {
      if (broken >= maxBlocks) break
      val t = i.toDouble() / steps
      val eye = FastPlaceEngine.lerp(sweepStartEye, curEye, t)
      val dir = FastPlaceEngine.lerp(sweepStartLook, curLook, t)
      if (dir.lengthSquared() < 1e-8) continue
      val hit = rayTraceBlock(player, eye.toLocation(world), dir.normalize(), reach) ?: continue
      val hitBlock = hit.hitBlock ?: continue
      val hitPos = BlockPos.of(hitBlock)
      if (hitPos == lastStepPos || hitPos in failedThisTick) continue
      lastStepPos = hitPos
      if (tryBreakBlock(player, hitBlock, cfg, broken == 0)) {
        broken++
        lastBroken = hitPos
      } else {
        failedThisTick.add(hitPos)
      }
    }
    state.lastBreakSweepEye = curEye.clone()
    state.lastBreakSweepLook = curLook.clone()

    if (broken > 0) {
      state.lastBreakTick = tick
      if (lastBroken != null) state.recordBrokenBlock(lastBroken, tick)
      player.swingMainHand()
    }
  }

  private fun canBreakProtected(player: Player, block: Block): Boolean {
    if (!player.javaClass.name.contains("CraftPlayer")) return true
    return CraftBreakBridge.canBreakProtected(player, block)
  }

  private object CraftBreakBridge {
    fun canBreakProtected(player: Player, block: Block): Boolean {
      val craftPlayer = player as CraftPlayer
      val nmsBlock = (block.blockData as? CraftBlockData)?.state?.block ?: return true
      if (nmsBlock is GameMasterBlock && !craftPlayer.handle.canUseGameMasterBlocks()) {
        if (
            nmsBlock is CommandBlock &&
                craftPlayer.handle.isCreative &&
                player.hasPermission("minecraft.commandblock")
        ) {
          return true
        }
        return false
      }
      return true
    }
  }

  private fun tryBreakBlock(
      player: Player,
      block: Block,
      cfg: FastBuildConfig,
      playSound: Boolean,
  ): Boolean {
    val type = block.type
    if (type.isAir || type == Material.WATER || type == Material.LAVA) return false
    if (!canBreakProtected(player, block)) return false

    val oldData = block.blockData
    val creative = player.gameMode == GameMode.CREATIVE
    val uuid = player.uniqueId
    reentrancyGuard.add(uuid)
    val event: BlockBreakEvent
    try {
      event = BlockBreakEvent(block, player).apply { isDropItems = !creative }
      player.server.pluginManager.callEvent(event)
    } finally {
      reentrancyGuard.remove(uuid)
    }
    if (event.isCancelled) return false

    val world = block.world
    val center = block.location.add(0.5, 0.5, 0.5)
    if (creative || !event.isDropItems) block.setType(Material.AIR, true)
    else block.breakNaturally(player.inventory.itemInMainHand)

    if (cfg.fastBreakPlayParticles) {
      world.spawnParticle(Particle.BLOCK, center, 8, 0.28, 0.28, 0.28, oldData)
    }
    if (playSound && cfg.fastBreakPlaySound) {
      val sg = oldData.soundGroup
      world.playSound(
          center,
          sg.breakSound,
          SoundCategory.BLOCKS,
          (sg.volume + 1.0f) / 2.0f,
          sg.pitch * 0.8f,
      )
    }
    fireDirectStateAction(
        player = player,
        action = DirectStateAction.FAST_BREAK,
        location = block.location,
        blocksAffected = 1,
        primaryMaterial = oldData.material,
    )
    return true
  }

  fun isNonBreakingCreativeTool(item: ItemStack?): Boolean {
    if (item == null || item.isEmpty) return false
    if (isExcludedTool(item)) return true
    val name = item.type.name
    if (name.endsWith("_SWORD") || name == "TRIDENT" || name == "MACE" || name == "DEBUG_STICK")
        return true
    if (item.javaClass.name.contains("CraftItemStack")) {
      val tool = runCatching { CraftItemStack.asNMSCopy(item).get(DataComponents.TOOL) }.getOrNull()
      if (tool != null && !tool.canDestroyBlocksInCreative()) return true
    }
    return false
  }

  companion object {
    private const val DELAYED_EXIT_IDLE_TICKS = 12L
    private const val VANILLA_DESTROY_DELAY = 5
    private const val REFERENCE_RAMP_UP_TICKS = 10
    private const val REACH_TOLERANCE = 1.5
  }
}
