package icu.oyasai.games.bar.effect

import icu.oyasai.games.bar.config.BarSettings
import icu.oyasai.games.bar.model.DrunkPlayer
import icu.oyasai.games.bar.service.BlackoutService
import icu.oyasai.games.bar.service.DrunkManager
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.scheduler.BukkitRunnable

/** 2 ticks ごとに全プレイヤーの状態を見て、演出を振り分ける */
class DrunkEffectTask(
    private val drunkManager: DrunkManager,
    settings: BarSettings,
    blackout: BlackoutService,
) : BukkitRunnable() {

  companion object {
    /** ボスバーの更新周期（実行10回 = 1秒） */
    private const val STATUS_BAR_UPDATE_RUNS = 10L
  }

  private val statusBars = StatusBars()
  private val levelVisuals = LevelVisuals()
  private val blackoutVisuals = BlackoutVisuals(settings, blackout, statusBars)
  private var runCount = 0L

  override fun run() {
    runCount++
    statusBars.forgetOffline()
    levelVisuals.forgetOffline()
    Bukkit.getOnlinePlayers().forEach { tick(it) }
  }

  fun hideAllStatusBars() = statusBars.hideAll()

  private fun tick(player: Player) {
    val drunk = drunkManager.getDrunkPlayer(player.uniqueId)
    when {
      // 昏倒中は魔力濃度が（コマンドなどで）変わっても、起きるまでの流れを必ず進める
      drunk.isBlackout -> blackoutVisuals.tickBlackout(player, drunk, runCount)
      drunk.bac <= 0.0 -> statusBars.hide(player)
      drunk.isWhiteWarning -> blackoutVisuals.tickWarning(player, drunk, runCount)
      else -> {
        if (runCount % STATUS_BAR_UPDATE_RUNS == 0L) showLevelBar(player, drunk)
        levelVisuals.tick(player, drunk.level, runCount)
      }
    }
  }

  private fun showLevelBar(player: Player, drunk: DrunkPlayer) {
    val level = drunk.level
    val color = level.colorTag
    statusBars.show(
        player,
        "<gray>🍹 魔力濃度: $color<bold>${drunk.bac.toInt()}%</bold></color> <dark_gray>[</dark_gray>$color${level.displayName}</color><dark_gray>]</dark_gray> <aqua>↓マナ浄化中…</aqua></gray>",
        drunk.bac / 100.0,
        level.barColor,
    )
  }
}
