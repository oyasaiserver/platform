package io.oyasai.directstate.fastbuild

import java.util.UUID
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.SoundCategory
import org.bukkit.block.Block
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
    private val clock: () -> Long = System::currentTimeMillis,
) {
  fun onCreativeBlockBreak(
      player: Player,
      state: PlayerFastBuildState,
      cfg: FastBuildConfig,
      tick: Long,
  ) {
    if (!cfg.fastBreakEnabled || !state.fastBreakEnabled || player.gameMode != GameMode.CREATIVE)
        return
    if (isNonBreakingCreativeTool(player.inventory.itemInMainHand)) return
    state.lastBreakTick = tick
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
  ) {
    state.resetBulldozerHold(rampUpTicks)
    if (!state.bulldozerMiningSessionActive) return
    state.markBulldozerSessionEnded()
    if (player.isOnline) {
      sendFakeBreakSpeed(player, getRealBreakSpeed(player))
      if (restoreFakeGameMode && player.gameMode == GameMode.CREATIVE)
          sendFakeGameMode(player, false)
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
  ) {
    if (
        !cfg.fastBreakEnabled ||
            !state.fastBreakEnabled ||
            (cfg.fastBreakCreativeOnly && player.gameMode != GameMode.CREATIVE) ||
            isNonBreakingCreativeTool(player.inventory.itemInMainHand)
    ) {
      exitMiningSession(player, state, cfg, rampUpTicks)
      return
    }

    val wasHolding = state.leftClickHolding
    val warm = state.lastAbortTick >= 0 && (tick - state.lastAbortTick) <= RAMP_WARM_GAP_TICKS
    state.leftClickHolding = true
    state.lastMiningActivityTick = tick

    if (!wasHolding) {
      if (!warm) {
        val elapsed =
            if (state.lastAbortTick < 0) maxOf(0L, tick - state.miningSessionStartTick) else 0L
        val rem = maxOf(0L, rampUpTicks - elapsed).toInt()
        state.instabreakCountdown = rem
        state.rampUpDelayCounter = if (rem > 0) 4 else 0
      }
      if (
          state.lastBreakTick != tick &&
              tryBreakBlock(player, player.world.getBlockAt(x, y, z), cfg, true)
      ) {
        state.lastBreakTick = tick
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
      if (state.bulldozerMiningSessionActive) exitMiningSession(player, state, cfg, rampUpTicks)
      return
    }
    if (state.bulldozerMiningSessionActive && !state.leftClickHolding) {
      if (tick - state.lastMiningActivityTick >= DELAYED_EXIT_IDLE_TICKS) {
        exitMiningSession(player, state, cfg, rampUpTicks)
      }
      return
    }
    if (!state.leftClickHolding) return
    if (isNonBreakingCreativeTool(player.inventory.itemInMainHand)) {
      exitMiningSession(player, state, cfg, rampUpTicks)
      return
    }

    state.lastMiningActivityTick = tick
    val lastEye = state.lastEyePos ?: return
    val lastLook = state.lastLookDir ?: return

    val world = player.world
    val reach = FastPlaceEngine.getBlockReach(player)

    // Phase 1: Progressive ramp-up (starts at vanilla ~5-tick cadence and speeds up to 20Hz)
    if (rampUpTicks > 0 && state.instabreakCountdown > 0) {
      state.instabreakCountdown--
      if (state.rampUpDelayCounter > 0) {
        state.rampUpDelayCounter--
        return
      }
      state.rampUpDelayCounter =
          kotlin.math.round(4.0 * state.instabreakCountdown / rampUpTicks).toInt()
      val hit = rayTraceBlock(player, curEye.toLocation(world), curLook, reach)
      val hitBlock = hit?.hitBlock
      if (hitBlock != null && tryBreakBlock(player, hitBlock, cfg, true)) {
        state.lastBreakTick = tick
        player.swingMainHand()
      }
      return
    }

    // Phase 2: Full 20Hz surface sweep (with optional rate limit)
    if (
        cooldownTicks > 1 && state.lastBreakTick >= 0 && tick - state.lastBreakTick < cooldownTicks
    ) {
      return
    }
    val steps = cfg.fastBreakInterpolationSteps
    val maxBlocks = cfg.fastBreakMaxBlocksPerTick
    val targets = LinkedHashSet<BlockPos>()
    for (i in 0..steps) {
      val t = i.toDouble() / steps
      val eye = FastPlaceEngine.lerp(lastEye, curEye, t)
      val dir = FastPlaceEngine.lerp(lastLook, curLook, t)
      if (dir.lengthSquared() < 1e-8) continue
      val hit = rayTraceBlock(player, eye.toLocation(world), dir.normalize(), reach)
      val hitBlock = hit?.hitBlock
      if (hitBlock != null) targets.add(BlockPos.of(hitBlock))
    }

    var broken = 0
    for (pos in targets) {
      if (broken >= maxBlocks) break
      if (tryBreakBlock(player, pos.toBlock(world), cfg, broken == 0)) broken++
    }
    if (broken > 0) {
      state.lastBreakTick = tick
      player.swingMainHand()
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
    return true
  }

  fun isNonBreakingCreativeTool(item: ItemStack?): Boolean {
    if (item == null || item.isEmpty) return false
    if (isExcludedTool(item)) return true
    val name = item.type.name
    return name.endsWith("_SWORD") || name == "TRIDENT" || name == "MACE" || name == "DEBUG_STICK"
  }

  companion object {
    private const val DELAYED_EXIT_IDLE_TICKS = 12L
    private const val RAMP_WARM_GAP_TICKS = 4L
  }
}
